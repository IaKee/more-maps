package io.github.iakee.minimapmod.gametest;

import io.github.iakee.minimapmod.api.MapStateQuery;
import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.api.ModComponents.InkState;
import io.github.iakee.minimapmod.api.ModComponents.MapMode;
import io.github.iakee.minimapmod.api.ModComponents.NightMap;
import io.github.iakee.minimapmod.client.history.HistoricalMapScreen;
import io.github.iakee.minimapmod.client.scales.HiResClientStore;
import io.github.iakee.minimapmod.death.DeathPoint;
import io.github.iakee.minimapmod.death.DeathPointsSavedData;
import io.github.iakee.minimapmod.history.HistoryService;
import io.github.iakee.minimapmod.scales.hires.HiResMapData;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.CartographyTableScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.component.MapPostProcessing;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.AABB;

/**
 * In-game checks of the features decided on 2026-11-30: night map (T8, D30-D34, D45), death location (T11,
 * D35-D50), high resolution (E5.2, D52) and the "Back" button of the historical screen (D51).
 */
public final class NightDeathHiResClientGameTest implements FabricClientGameTest {
	private static final int[][] TORCHES = {{3, 2}, {-4, 5}, {6, -5}};

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			singleplayer.getConnection().waitForChunksRender();
			TestServerContext server = singleplayer.getServer();
			server.runCommand("time set 1000");
			server.runCommand("gamemode survival @a");
			server.runCommand("effect give @a minecraft:resistance infinite 255 true");
			server.runCommand("clear @a");

			nightMap(context, server);
			deathLocation(context, server);
			highResolution(context, server);
			backButton(context, server);
		}
	}

	private static void nightMap(ClientGameTestContext context, TestServerContext server) {
		// Three torches on the surface next to the player, then a drawing map of the area.
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			ServerLevel level = player.level();
			for (int[] offset : TORCHES) {
				int x = player.getBlockX() + offset[0];
				int z = player.getBlockZ() + offset[1];
				int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
				level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.TORCH.defaultBlockState());
			}
			ItemStack map = MapItem.create(level, player.getBlockX(), player.getBlockZ(), (byte) 0, true, false);
			map.set(ModComponents.INK_STATE, new InkState(true, 1_000_000, MapMode.DRAWING));
			player.setItemInHand(InteractionHand.MAIN_HAND, map);
		});
		context.waitTicks(40);

		// D9 + D45: finalizing records the day.
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			player.setShiftKeyDown(true);
			player.gameMode.useItem(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
			player.setShiftKeyDown(false);
			ItemStack map = player.getMainHandItem();
			check(MapStateQuery.finalizedDay(map) == HistoryService.currentDay(s),
				"finalizing did not record the day: " + MapStateQuery.finalizedDay(map));
		});

		// E9.1: finalized map + glow ink sac = night map with the 3 torches (criterion of E9).
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			ItemStack finalized = player.getMainHandItem().copy();
			MapId originalId = finalized.get(DataComponents.MAP_ID);
			ItemStack night = craft(s, player, finalized, new ItemStack(Items.GLOW_INK_SAC));
			check(!night.isEmpty(), "finalized map + glow ink sac has no recipe");
			night.getItem().onCraftedPostProcess(night, player.level());
			NightMap component = night.get(ModComponents.NIGHT);
			check(component != null && component.day() == MapStateQuery.finalizedDay(finalized),
				"night map with the wrong day: " + component);
			check(component.lights().size() == TORCHES.length,
				"night map should show the 3 torches: " + component.lights());
			check(!originalId.equals(night.get(DataComponents.MAP_ID)), "the night map must freeze its own pixels");
			check(craft(s, player, night, new ItemStack(Items.GLOW_INK_SAC)).isEmpty(),
				"a night map must not accept glow ink again");
			ItemStack drawing = finalized.copy();
			drawing.set(ModComponents.INK_STATE, new InkState(true, 100, MapMode.DRAWING));
			check(craft(s, player, drawing, new ItemStack(Items.GLOW_INK_SAC)).isEmpty(),
				"a drawing map must not accept glow ink (D34)");
			player.setItemInHand(InteractionHand.MAIN_HAND, night);
		});
		server.runCommand("time set 1000");
		context.waitTicks(20);
		context.takeScreenshot("minimapmod-night-01-hand");

		// Breaking a torch later does not change the night map.
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			ServerLevel level = player.level();
			int x = player.getBlockX() + TORCHES[0][0];
			int z = player.getBlockZ() + TORCHES[0][1];
			int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
			level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
			check(player.getMainHandItem().get(ModComponents.NIGHT).lights().size() == TORCHES.length,
				"the night map changed after breaking a torch");
		});
		server.runCommand("clear @a");
	}

	private static void deathLocation(ClientGameTestContext context, TestServerContext server) {
		int[] home = server.computeOnServer(s -> new int[] {player(s).getBlockX(), player(s).getBlockZ()});
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			player.getInventory().setItem(0, drawingMap(player.level(), home));
			player.getInventory().setItem(1, new ItemStack(Items.DIRT, 5));
		});
		server.runCommand("kill @a");
		context.waitTicks(5);

		// E10.1/E10.2: the point exists, tracks the dropped items, and the map on the ground is already marked.
		server.runOnServer(s -> {
			List<DeathPoint> active = DeathPointsSavedData.get(s).index().active();
			check(active.size() == 1, "expected one active death point, got " + active.size());
			check(active.getFirst().tracked().size() >= 2, "death items not tracked: " + active.getFirst().tracked());
			boolean markedOnGround = false;
			for (ItemEntity item : groundItems(s)) {
				if (item.getItem().is(Items.FILLED_MAP)) {
					markedOnGround = MapStateQuery.deathMarkers(item.getItem()).size() == 1;
				}
			}
			check(markedOnGround, "the dropped drawing map does not carry the death marker");
		});

		respawn(context);
		// D38/D48: another drawing map of the area gets the marker; a finalized copy keeps it later (D39).
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			player.teleportTo(home[0] + 0.5, player.getY(), home[1] + 30.5);
			player.getInventory().setItem(0, drawingMap(player.level(), home));
			player.setItemInHand(InteractionHand.MAIN_HAND, player.getInventory().getItem(0));
		});
		context.waitTicks(10);
		server.runOnServer(s -> {
			ItemStack second = player(s).getInventory().getItem(0);
			check(MapStateQuery.deathMarkers(second).size() == 1, "the second drawing map did not get the marker");
			ItemStack finalized = second.copy();
			finalized.set(ModComponents.INK_STATE, new InkState(false, 0, MapMode.FINALIZED));
			player(s).getInventory().setItem(1, finalized);
		});
		context.waitTicks(10);
		context.takeScreenshot("minimapmod-death-01-hand-and-hud");

		// E10.3: all items gone (any reason) ends the point; the drawing map clears the marker, the finalized keeps it.
		server.runCommand("kill @e[type=item]");
		context.waitTicks(10);
		server.runOnServer(s -> {
			check(DeathPointsSavedData.get(s).index().active().isEmpty(), "the death point did not end");
			check(MapStateQuery.deathMarkers(player(s).getInventory().getItem(0)).isEmpty(),
				"the drawing map kept the marker of an ended point");
			check(MapStateQuery.deathMarkers(player(s).getInventory().getItem(1)).size() == 1,
				"the finalized map lost its marker (D39)");
		});

		// D49: with keepInventory nothing is written.
		server.runCommand("clear @a");
		server.runOnServer(s -> {
			s.overworld().getGameRules().set(GameRules.KEEP_INVENTORY, true, s);
			player(s).getInventory().setItem(0, drawingMap(player(s).level(), home));
		});
		server.runCommand("kill @a");
		context.waitTicks(5);
		respawn(context);
		server.runOnServer(s -> {
			check(DeathPointsSavedData.get(s).index().active().isEmpty(), "keepInventory created a death point");
			check(MapStateQuery.deathMarkers(player(s).getInventory().getItem(0)).isEmpty(),
				"keepInventory wrote a marker");
			s.overworld().getGameRules().set(GameRules.KEEP_INVENTORY, false, s);
		});
		server.runCommand("clear @a");
		server.runCommand("effect give @a minecraft:resistance infinite 255 true");
	}

	private static void highResolution(ClientGameTestContext context, TestServerContext server) {
		// D52: zooming a scale 4 map out to 5 gives a 256x256 map that draws around the player.
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			ItemStack map = MapItem.create(player.level(), player.getBlockX(), player.getBlockZ(), (byte) 4, true,
				false);
			map.set(DataComponents.MAP_POST_PROCESSING, MapPostProcessing.SCALE);
			map.getItem().onCraftedPostProcess(map, player.level());
			MapItemSavedData data = MapItem.getSavedData(map, player.level());
			check(data != null && data.scale == 5, "zoom out did not make a scale 5 map");
			check(MapStateQuery.resolution(map) == 256, "scale 5 map is not 256x256: " + MapStateQuery.resolution(map));
			check(HiResMapData.get(s, map.get(DataComponents.MAP_ID)) != null, "no high-resolution data");
			map.set(ModComponents.INK_STATE, new InkState(true, 4096, MapMode.DRAWING));
			player.setItemInHand(InteractionHand.MAIN_HAND, map);
		});
		context.waitTicks(60);
		MapId id = server.computeOnServer(s -> player(s).getMainHandItem().get(DataComponents.MAP_ID));
		int painted = server.computeOnServer(s -> {
			HiResMapData data = HiResMapData.get(s, id);
			int count = 0;
			for (byte color : data.colors()) {
				count += color != 0 ? 1 : 0;
			}
			check(count > 0, "the high-resolution map did not draw");
			MapItemSavedData overview = MapItem.getSavedData(player(s).getMainHandItem(), player(s).level());
			int overviewPainted = 0;
			for (byte color : overview.colors) {
				overviewPainted += color != 0 ? 1 : 0;
			}
			check(overviewPainted > 0, "the vanilla overview was not updated");
			return count;
		});
		boolean received = context.computeOnClient(client -> {
			HiResClientStore.Entry entry = HiResClientStore.get(id);
			if (entry == null) {
				return false;
			}
			for (byte color : entry.colors()) {
				if (color != 0) {
					return true;
				}
			}
			return false;
		});
		check(received, "the client did not receive the high-resolution pixels");
		context.takeScreenshot("minimapmod-hires-01-hand");

		// H6: locking copies the high-resolution pixels to the new id.
		server.runOnServer(s -> {
			ItemStack locked = player(s).getMainHandItem().copy();
			locked.set(DataComponents.MAP_POST_PROCESSING, MapPostProcessing.LOCK);
			locked.getItem().onCraftedPostProcess(locked, player(s).level());
			MapId lockedId = locked.get(DataComponents.MAP_ID);
			HiResMapData copy = HiResMapData.get(s, lockedId);
			check(!id.equals(lockedId) && copy != null && copy.resolution() == 256,
				"locking did not copy the high-resolution data");
			int lockedPainted = 0;
			for (byte color : copy.colors()) {
				lockedPainted += color != 0 ? 1 : 0;
			}
			check(lockedPainted >= painted, "locked copy lost pixels: " + lockedPainted + " < " + painted);
		});
		server.runCommand("clear @a");
	}

	private static void backButton(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			ServerLevel level = player.level();
			BlockPos pos = player.blockPosition().east(2);
			level.setBlockAndUpdate(pos, Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
			player.openMenu(level.getBlockState(pos).getMenuProvider(level, pos));
		});
		context.waitForScreen(CartographyTableScreen.class);
		context.clickScreenButton("minimapmod.history.button.open");
		context.waitForScreen(HistoricalMapScreen.class);
		context.takeScreenshot("minimapmod-history-back-01");
		context.clickScreenButton("minimapmod.history.button.back");
		context.waitForScreen(CartographyTableScreen.class);
		context.setScreen(() -> null);
	}

	private static ItemStack drawingMap(ServerLevel level, int[] center) {
		ItemStack map = MapItem.create(level, center[0], center[1], (byte) 0, true, false);
		map.set(ModComponents.INK_STATE, new InkState(true, 1_000_000, MapMode.DRAWING));
		return map;
	}

	private static void respawn(ClientGameTestContext context) {
		context.runOnClient(client -> client.player.respawn());
		context.waitFor(client -> client.player != null && client.player.isAlive());
		context.setScreen(() -> null);
		context.waitTicks(5);
	}

	private static List<ItemEntity> groundItems(MinecraftServer server) {
		ServerPlayer player = player(server);
		return player.level().getEntitiesOfClass(ItemEntity.class, new AABB(player.blockPosition()).inflate(16));
	}

	private static ItemStack craft(MinecraftServer server, ServerPlayer player, ItemStack a, ItemStack b) {
		CraftingInput input = CraftingInput.of(2, 2, List.of(a, b, ItemStack.EMPTY, ItemStack.EMPTY));
		Optional<RecipeHolder<CraftingRecipe>> recipe = server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,
			input, player.level());
		return recipe.map(holder -> holder.value().assemble(input)).orElse(ItemStack.EMPTY);
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
