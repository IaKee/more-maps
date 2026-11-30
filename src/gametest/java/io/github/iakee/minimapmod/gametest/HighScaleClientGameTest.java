package io.github.iakee.minimapmod.gametest;

import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.api.ModComponents.InkState;
import io.github.iakee.minimapmod.api.ModComponents.MapMode;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * In-game checks of maps above the vanilla scale 4 (E5.1, E5.5, E6.3): a scale-6 map draws with ink, can be cloned
 * and locked on the cartography table, shows in an item frame and keeps its scale after the world is reopened.
 */
public final class HighScaleClientGameTest implements FabricClientGameTest {
	private static final int SCALE = 6;
	private static final BlockPos TABLE = new BlockPos(0, -60, 3);

	@Override
	public void runTest(ClientGameTestContext context) {
		TestWorldSave save;
		int[] ids = new int[2];
		int[] paintedBefore = new int[1];
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			save = singleplayer.getWorldSave();
			singleplayer.getConnection().waitForChunksRender();
			TestServerContext server = singleplayer.getServer();
			server.runCommand("time set 1000");
			server.runCommand("gamemode creative @a");
			server.runCommand("clear @a");

			// A drawing scale-6 map paints around the player (8192 blocks wide, 64 blocks per pixel).
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				ItemStack map = MapItem.create(player.level(), player.getBlockX(), player.getBlockZ(), (byte) SCALE,
					true, false);
				map.set(ModComponents.INK_STATE, new InkState(true, 4096, MapMode.DRAWING));
				player.getInventory().setItem(9, map);
			});
			context.waitTicks(100);
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				ItemStack map = player.getInventory().getItem(9);
				MapItemSavedData data = MapItem.getSavedData(map, player.level());
				check(data != null && data.scale == SCALE, "map is not scale " + SCALE);
				paintedBefore[0] = painted(data);
				check(paintedBefore[0] > 0, "scale-" + SCALE + " drawing map painted nothing");
				ids[0] = map.get(DataComponents.MAP_ID).id();
			});
			context.takeScreenshot("minimapmod-highscale-01-hud");

			// Clone (same MapId, 2 copies) and lock (new MapId, locked, same scale) on the cartography table.
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				ServerLevel level = player.level();
				level.setBlockAndUpdate(TABLE, Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
				player.openMenu(level.getBlockState(TABLE).getMenuProvider(level, TABLE));
				CartographyTableMenu menu = (CartographyTableMenu) player.containerMenu;
				ItemStack original = player.getInventory().getItem(9);

				menu.getSlot(CartographyTableMenu.MAP_SLOT).set(original.copy());
				menu.getSlot(CartographyTableMenu.ADDITIONAL_SLOT).set(new ItemStack(Items.MAP));
				menu.broadcastChanges();
				ItemStack clone = menu.getSlot(CartographyTableMenu.RESULT_SLOT).getItem();
				check(clone.getCount() == 2 && clone.get(DataComponents.MAP_ID).equals(original.get(
					DataComponents.MAP_ID)), "scale-" + SCALE + " clone should be 2 copies of the same MapId");

				menu.getSlot(CartographyTableMenu.ADDITIONAL_SLOT).set(new ItemStack(Items.GLASS_PANE));
				menu.broadcastChanges();
				menu.clicked(CartographyTableMenu.RESULT_SLOT, 0, ContainerInput.QUICK_MOVE, player);
				ItemStack locked = ItemStack.EMPTY;
				for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
					MapItemSavedData data = MapItem.getSavedData(player.getInventory().getItem(slot), level);
					if (data != null && data.locked) {
						locked = player.getInventory().getItem(slot);
					}
				}
				check(!locked.isEmpty(), "no locked scale-" + SCALE + " map");
				MapItemSavedData lockedData = MapItem.getSavedData(locked, level);
				check(lockedData.scale == SCALE, "locking changed the scale to " + lockedData.scale);
				ids[1] = locked.get(DataComponents.MAP_ID).id();
				player.closeContainer();

				// Item frame with the scale-6 map, in front of the player.
				BlockPos framePos = player.blockPosition().above().north(3);
				level.setBlockAndUpdate(framePos.north(), Blocks.STONE.defaultBlockState());
				ItemFrame frame = new ItemFrame(level, framePos, Direction.SOUTH);
				frame.setItem(original.copyWithCount(1));
				level.addFreshEntity(frame);
			});
			context.getInput().lookAt(context.computeOnClient(client -> client.player.blockPosition().above().north(4)));
			context.waitTicks(40);
			context.takeScreenshot("minimapmod-highscale-02-item-frame");

			// The client received the scale-6 data (frame + inventory sync) with the same pixels as the server.
			int serverPainted = server.computeOnServer(s -> painted(s.overworld().getMapData(new MapId(ids[0]))));
			int[] client = context.computeOnClient(c -> {
				MapItemSavedData data = c.level.getMapData(new MapId(ids[0]));
				return data == null ? new int[] {-1, -1} : new int[] {data.scale, painted(data)};
			});
			check(client[0] == SCALE, "client map data has scale " + client[0] + ", expected " + SCALE);
			check(client[1] == serverPainted, "client has " + client[1] + " pixels, server " + serverPainted);
		}

		// E6.3 / E5.5: after saving and loading, both maps keep scale 6, the colors and the locked flag.
		try (TestSingleplayerContext reopened = save.open()) {
			reopened.getConnection().waitForChunksRender();
			reopened.getServer().runOnServer(s -> {
				ServerLevel overworld = s.overworld();
				MapItemSavedData drawn = overworld.getMapData(new MapId(ids[0]));
				MapItemSavedData locked = overworld.getMapData(new MapId(ids[1]));
				check(drawn != null && drawn.scale == SCALE,
					"drawn map lost its scale after reopening: " + (drawn == null ? "missing" : drawn.scale));
				check(painted(drawn) >= paintedBefore[0], "drawn map lost pixels after reopening");
				check(locked != null && locked.scale == SCALE && locked.locked,
					"locked map lost its scale or lock after reopening");
			});
		}
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private static int painted(MapItemSavedData data) {
		int count = 0;
		for (byte color : data.colors) {
			if (color != 0) {
				count++;
			}
		}
		return count;
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
