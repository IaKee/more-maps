package io.github.iakee.minimapmod.history;

import io.github.iakee.minimapmod.MinimapMod;
import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.api.ModComponents.HistoricalMap;
import io.github.iakee.minimapmod.api.ModConfig;
import io.github.iakee.minimapmod.mixin.history.CartographyTableMenuAccessor;
import io.github.iakee.minimapmod.mixin.history.MapItemSavedDataHistoryAccessor;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * Server side of the historical map creation (E8.4–E8.9). Every request is checked here again: day allowed for the
 * player, template, items and ink. Snapshots are read on the history IO thread and the result is applied back on
 * the server thread, after checking that the menu and the template did not change in between.
 */
public final class HistoricalMapService {
	public static final String STATUS_NO_HISTORY = "minimapmod.history.error.no_history";
	public static final String STATUS_TEMPLATE_CHANGED = "minimapmod.history.error.template_changed";
	public static final String STATUS_RESULT_OCCUPIED = "minimapmod.history.error.result_occupied";

	/** Players with a snapshot request in flight: ignore spam clicks until it answers. */
	private static final Map<UUID, Boolean> PENDING_CREATE = new ConcurrentHashMap<>();
	/**
	 * At most one preview snapshot in flight per player; while it runs only the latest new request is kept, so a
	 * client clicking (or spamming packets) through the list never piles work on the history IO thread.
	 */
	private static final Map<UUID, Boolean> PREVIEW_IN_FLIGHT = new ConcurrentHashMap<>();
	private static final Map<UUID, HistoryPayloads.SelectDay> PREVIEW_QUEUED = new ConcurrentHashMap<>();

	private HistoricalMapService() {
	}

	public static void init() {
		HistoricalMapMenu.init();
		PayloadTypeRegistry.serverboundPlay().register(HistoryPayloads.OpenHistoricalScreen.TYPE,
			HistoryPayloads.OpenHistoricalScreen.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(HistoryPayloads.BackToTable.TYPE,
			HistoryPayloads.BackToTable.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(HistoryPayloads.SelectDay.TYPE,
			HistoryPayloads.SelectDay.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(HistoryPayloads.CreateMap.TYPE,
			HistoryPayloads.CreateMap.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(HistoryPayloads.Days.TYPE, HistoryPayloads.Days.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(HistoryPayloads.Preview.TYPE,
			HistoryPayloads.Preview.STREAM_CODEC);
		PayloadTypeRegistry.clientboundPlay().register(HistoryPayloads.CreateResult.TYPE,
			HistoryPayloads.CreateResult.STREAM_CODEC);

		ServerPlayNetworking.registerGlobalReceiver(HistoryPayloads.OpenHistoricalScreen.TYPE,
			(payload, context) -> context.server().execute(() -> open(context.player())));
		ServerPlayNetworking.registerGlobalReceiver(HistoryPayloads.BackToTable.TYPE,
			(payload, context) -> context.server().execute(() -> backToTable(context.player(), payload)));
		ServerPlayNetworking.registerGlobalReceiver(HistoryPayloads.SelectDay.TYPE,
			(payload, context) -> context.server().execute(() -> preview(context.player(), payload)));
		ServerPlayNetworking.registerGlobalReceiver(HistoryPayloads.CreateMap.TYPE,
			(payload, context) -> context.server().execute(() -> create(context.player(), payload)));
	}

	// ------------------------------------------------------------------ open

	private static void open(ServerPlayer player) {
		if (!(player.containerMenu instanceof CartographyTableMenu table) || !table.stillValid(player)) {
			return;
		}
		var access = ((CartographyTableMenuAccessor) table).minimapmod$getHistoryAccess();
		// openMenu closes the cartography table first, which gives its items back to the player.
		player.openMenu(new SimpleMenuProvider(
			(containerId, inventory, p) -> new HistoricalMapMenu(containerId, inventory, access),
			Component.translatable("minimapmod.history.screen.title")
		)).ifPresent(containerId -> {
			List<Long> days = HistoryService.isRunning()
				? HistoricalMapLogic.daysForList(HistoryService.daysOnline(player.getUUID()))
				: List.of();
			send(player, new HistoryPayloads.Days(containerId, days));
		});
	}

	/** D51: reopens the cartography table; closing the historical menu gives its items back to the player. */
	private static void backToTable(ServerPlayer player, HistoryPayloads.BackToTable request) {
		HistoricalMapMenu menu = menu(player, request.containerId());
		if (menu == null) {
			return;
		}
		var access = menu.access();
		player.openMenu(new SimpleMenuProvider(
			(containerId, inventory, p) -> new CartographyTableMenu(containerId, inventory, access),
			Component.translatable("container.cartography_table")
		));
	}

	// ------------------------------------------------------------------ preview

	private static void preview(ServerPlayer player, HistoryPayloads.SelectDay request) {
		HistoricalMapMenu menu = menu(player, request.containerId());
		if (menu == null) {
			return;
		}
		if (PREVIEW_IN_FLIGHT.putIfAbsent(player.getUUID(), Boolean.TRUE) != null) {
			PREVIEW_QUEUED.put(player.getUUID(), request);
			return;
		}
		Template template = template(player, menu);
		String refusal = refusal(player, request.day(), template);
		if (refusal != null) {
			send(player, emptyPreview(request, refusal));
			finishPreview(player);
			return;
		}
		withSnapshot(player, template, request.day(), snapshot -> {
			if (menu(player, request.containerId()) != null && !PREVIEW_QUEUED.containsKey(player.getUUID())) {
				int cost = HistoricalMapLogic.inkCost(snapshot.paintedPixels(),
					ModConfig.get().ink().pixelsPerInkSac());
				send(player, new HistoryPayloads.Preview(request.containerId(), request.day(), snapshot.colors(),
					snapshot.paintedPixels(), snapshot.approximate(), snapshot.effectiveDay(), cost, ""));
			}
			finishPreview(player);
		}, () -> finishPreview(player));
	}

	/** Server thread: frees the player's preview slot and runs the request that arrived meanwhile, if any. */
	private static void finishPreview(ServerPlayer player) {
		PREVIEW_IN_FLIGHT.remove(player.getUUID());
		HistoryPayloads.SelectDay next = PREVIEW_QUEUED.remove(player.getUUID());
		if (next != null && !player.isRemoved()) {
			preview(player, next);
		}
	}

	private static HistoryPayloads.Preview emptyPreview(HistoryPayloads.SelectDay request, String status) {
		return new HistoryPayloads.Preview(request.containerId(), request.day(), new byte[0], 0, false, request.day(),
			0, status);
	}

	// ------------------------------------------------------------------ create

	private static void create(ServerPlayer player, HistoryPayloads.CreateMap request) {
		HistoricalMapMenu menu = menu(player, request.containerId());
		if (menu == null || PENDING_CREATE.putIfAbsent(player.getUUID(), Boolean.TRUE) != null) {
			return;
		}
		Template template = template(player, menu);
		String refusal = refusal(player, request.day(), template);
		if (refusal == null && menu.hasResult()) {
			refusal = STATUS_RESULT_OCCUPIED;
		}
		if (refusal != null) {
			PENDING_CREATE.remove(player.getUUID());
			send(player, new HistoryPayloads.CreateResult(request.containerId(), refusal));
			return;
		}
		withSnapshot(player, template, request.day(), snapshot -> {
			PENDING_CREATE.remove(player.getUUID());
			HistoricalMapMenu current = menu(player, request.containerId());
			if (current == null) {
				return;
			}
			String status = finishCreate(player, current, template, request.day(), snapshot);
			send(player, new HistoryPayloads.CreateResult(request.containerId(), status));
		}, () -> PENDING_CREATE.remove(player.getUUID()));
	}

	/** Runs on the server thread with fresh slots; returns "" on success or the refusal translation key. */
	private static String finishCreate(ServerPlayer player, HistoricalMapMenu menu, Template requested, long day,
		HistoricalSnapshot snapshot) {
		Template template = template(player, menu);
		if (template == null || !template.id().equals(requested.id())) {
			return STATUS_TEMPLATE_CHANGED;
		}
		if (menu.hasResult()) {
			return STATUS_RESULT_OCCUPIED;
		}
		HistoricalMapLogic.Result result = HistoricalMapLogic.validate(request(player, menu, template, day,
			snapshot.paintedPixels()));
		if (!result.ok()) {
			return result.translationKey();
		}
		ItemStack map = createMap(player.level().getServer(), template.data(), snapshot, day);
		if (map.isEmpty()) {
			return STATUS_NO_HISTORY;
		}
		int cost = HistoricalMapLogic.inkCost(snapshot.paintedPixels(), ModConfig.get().ink().pixelsPerInkSac());
		menu.finishCraft(map, cost);
		menu.access().execute((level, pos) -> level.playSound(null, pos,
			SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.BLOCKS, 1.0F, 1.0F));
		return "";
	}

	/**
	 * New locked map (new {@code MapId}) with the snapshot colors, same area, scale and dimension as the template,
	 * without banner markers (D21, D24, E8.7).
	 */
	static ItemStack createMap(MinecraftServer server, MapItemSavedData template, HistoricalSnapshot snapshot,
		long day) {
		ServerLevel overworld = server.overworld();
		MapItemSavedData data = template.locked();
		MapItemSavedDataHistoryAccessor accessor = (MapItemSavedDataHistoryAccessor) data;
		for (String bannerId : List.copyOf(accessor.minimapmod$getHistoryBannerMarkers().keySet())) {
			accessor.minimapmod$removeHistoryDecoration(bannerId);
		}
		accessor.minimapmod$getHistoryBannerMarkers().clear();
		System.arraycopy(snapshot.colors(), 0, data.colors, 0, HistoryGeometry.MAP_PIXELS);
		data.setDirty();
		MapId id = overworld.getFreeMapId();
		overworld.setMapData(id, data);

		ItemStack stack = new ItemStack(Items.FILLED_MAP);
		stack.set(DataComponents.MAP_ID, id);
		stack.set(ModComponents.HISTORICAL, new HistoricalMap(day));
		stack.set(DataComponents.ITEM_NAME, Component.translatable("minimapmod.history.map_name", day));
		return stack;
	}

	// ------------------------------------------------------------------ helpers

	private record Template(MapId id, MapItemSavedData data) {
	}

	private static HistoricalMapMenu menu(ServerPlayer player, int containerId) {
		return player.containerMenu instanceof HistoricalMapMenu menu && menu.containerId == containerId
			&& menu.stillValid(player) ? menu : null;
	}

	private static Template template(ServerPlayer player, HistoricalMapMenu menu) {
		ItemStack stack = menu.input(HistoricalMapMenu.TEMPLATE_SLOT);
		MapId id = stack.get(DataComponents.MAP_ID);
		if (!stack.is(Items.FILLED_MAP) || id == null) {
			return null;
		}
		MapItemSavedData data = MapItem.getSavedData(id, player.level());
		return data == null ? null : new Template(id, data);
	}

	/** Checks that need no snapshot; {@code null} when the request may go on. */
	private static String refusal(ServerPlayer player, long day, Template template) {
		if (!HistoryService.isRunning()) {
			return STATUS_NO_HISTORY;
		}
		if (!HistoryService.daysOnline(player.getUUID()).contains(day)) {
			return HistoricalMapLogic.Result.DAY_NOT_ALLOWED.translationKey();
		}
		if (template == null) {
			return HistoricalMapLogic.Result.MISSING_TEMPLATE.translationKey();
		}
		return null;
	}

	private static HistoricalMapLogic.Request request(ServerPlayer player, HistoricalMapMenu menu, Template template,
		long day, int paintedPixels) {
		return new HistoricalMapLogic.Request(
			day,
			HistoryService.daysOnline(player.getUUID()),
			true,
			template != null,
			count(menu, HistoricalMapMenu.EMPTY_MAP_SLOT, Items.MAP),
			count(menu, HistoricalMapMenu.CLOCK_SLOT, Items.CLOCK),
			count(menu, HistoricalMapMenu.INK_SLOT, Items.INK_SAC),
			paintedPixels,
			ModConfig.get().ink().pixelsPerInkSac()
		);
	}

	private static int count(HistoricalMapMenu menu, int slot, net.minecraft.world.item.Item item) {
		ItemStack stack = menu.input(slot);
		return stack.is(item) ? stack.getCount() : 0;
	}

	private static void withSnapshot(ServerPlayer player, Template template, long day,
		Consumer<HistoricalSnapshot> onServerThread) {
		withSnapshot(player, template, day, onServerThread, () -> {
		});
	}

	private static void withSnapshot(ServerPlayer player, Template template, long day,
		Consumer<HistoricalSnapshot> onServerThread, Runnable onFailure) {
		MinecraftServer server = player.level().getServer();
		MapItemSavedData data = template.data();
		HistoryService.snapshotAsync(data.dimension, data.centerX, data.centerZ, data.scale, day)
			.whenComplete((snapshot, error) -> server.execute(() -> {
				if (error != null || snapshot == null) {
					MinimapMod.LOGGER.warn("Historical map snapshot for day {} failed", day, error);
					onFailure.run();
					return;
				}
				if (player.isRemoved()) {
					onFailure.run();
					return;
				}
				onServerThread.accept(snapshot);
			}));
	}

	private static void send(ServerPlayer player, net.minecraft.network.protocol.common.custom.CustomPacketPayload payload) {
		if (ServerPlayNetworking.canSend(player, payload.type())) {
			ServerPlayNetworking.send(player, payload);
		}
	}
}
