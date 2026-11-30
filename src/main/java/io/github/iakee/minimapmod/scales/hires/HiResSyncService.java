package io.github.iakee.minimapmod.scales.hires;

import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.api.ModConfig;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.phys.AABB;

/**
 * H4/H6: sends high-resolution blocks to players that carry the map or see it in an item frame nearby, only the
 * blocks that changed since the last send, at most {@code scales.maxHiResBytesPerTick} per player per tick. Clients
 * without the mod never receive anything (they see the vanilla 128x128 overview).
 */
public final class HiResSyncService {
	private static final int FRAME_SCAN_INTERVAL = 20;
	private static final double FRAME_RANGE = 64.0;
	private static final Map<UUID, PlayerState> STATES = new HashMap<>();

	private static final class PlayerState {
		final Map<Integer, int[]> sentBlockVersions = new HashMap<>();
		Map<Integer, Integer> frameMaps = Map.of();
	}

	private HiResSyncService() {
	}

	public static void init() {
		PayloadTypeRegistry.clientboundPlay().register(HiResPatchPayload.TYPE, HiResPatchPayload.STREAM_CODEC);
		ServerTickEvents.END_SERVER_TICK.register(HiResSyncService::tick);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> STATES.remove(handler.getPlayer().getUUID()));
	}

	private static void tick(MinecraftServer server) {
		int budget = Math.max(1024, ModConfig.get().scales().maxHiResBytesPerTick());
		boolean scanFrames = server.getTickCount() % FRAME_SCAN_INTERVAL == 0;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!ServerPlayNetworking.canSend(player, HiResPatchPayload.TYPE)) {
				continue;
			}
			PlayerState state = STATES.computeIfAbsent(player.getUUID(), uuid -> new PlayerState());
			if (scanFrames) {
				state.frameMaps = framedMaps(player);
			}
			Map<Integer, Integer> maps = new LinkedHashMap<>(carriedMaps(player.getInventory()));
			state.frameMaps.forEach(maps::putIfAbsent);
			state.sentBlockVersions.keySet().retainAll(maps.keySet());
			int sent = 0;
			for (Map.Entry<Integer, Integer> entry : maps.entrySet()) {
				if (sent >= budget) {
					break;
				}
				HiResMapData data = HiResMapData.get(server, new MapId(entry.getKey()));
				if (data == null || data.resolution() != entry.getValue()) {
					continue;
				}
				sent += sendChanged(player, state, entry.getKey(), data, budget - sent);
			}
		}
	}

	private static int sendChanged(ServerPlayer player, PlayerState state, int mapId, HiResMapData data, int budget) {
		int blocks = data.blocksPerSide();
		int[] sent = state.sentBlockVersions.get(mapId);
		if (sent == null || sent.length != blocks * blocks) {
			sent = new int[blocks * blocks];
			state.sentBlockVersions.put(mapId, sent);
		}
		int bytes = 0;
		int blockBytes = HiResMapData.BLOCK * HiResMapData.BLOCK;
		for (int block = 0; block < sent.length && bytes + blockBytes <= budget; block++) {
			int version = data.blockVersion(block);
			if (sent[block] == version) {
				continue;
			}
			int bx = block % blocks;
			int bz = block / blocks;
			ServerPlayNetworking.send(player, new HiResPatchPayload(mapId, data.resolution(), bx, bz,
				HiResPatchPayload.extract(data.colors(), data.resolution(), bx, bz)));
			sent[block] = version;
			bytes += blockBytes;
		}
		return bytes;
	}

	/** Map id → resolution of the high-resolution maps in the inventory. */
	private static Map<Integer, Integer> carriedMaps(Inventory inventory) {
		Map<Integer, Integer> result = new LinkedHashMap<>();
		// Hands first: they are what the player looks at.
		addMap(result, inventory.getSelectedItem());
		addMap(result, inventory.getItem(Inventory.SLOT_OFFHAND));
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			addMap(result, inventory.getItem(slot));
		}
		return result;
	}

	private static Map<Integer, Integer> framedMaps(ServerPlayer player) {
		Map<Integer, Integer> result = new LinkedHashMap<>();
		List<ItemFrame> frames = player.level().getEntitiesOfClass(ItemFrame.class,
			new AABB(player.blockPosition()).inflate(FRAME_RANGE));
		for (ItemFrame frame : frames) {
			addMap(result, frame.getItem());
		}
		return result;
	}

	private static void addMap(Map<Integer, Integer> result, ItemStack stack) {
		ModComponents.HiResMap hiRes = stack.get(ModComponents.HIRES);
		MapId id = stack.get(DataComponents.MAP_ID);
		if (hiRes != null && id != null) {
			result.putIfAbsent(id.id(), hiRes.resolution());
		}
	}
}
