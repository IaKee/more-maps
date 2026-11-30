package io.github.iakee.minimapmod.gametest;

import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.api.ModComponents.InkState;
import io.github.iakee.minimapmod.api.ModComponents.MapMode;
import io.github.iakee.minimapmod.client.waypoint.ClientWaypointStore;
import io.github.iakee.minimapmod.waypoint.WaypointSyncPayload;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.maps.MapBanner;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * In-game checks of the new map scales on the cartography table (E5.1, E5.3, D25) and of banner waypoints
 * (E4.1, E4.4, E4.6 sync to the client).
 */
public final class ScalesAndWaypointClientGameTest implements FabricClientGameTest {
	private static final BlockPos TABLE = new BlockPos(0, -60, 3);

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			singleplayer.getConnection().waitForChunksRender();
			TestServerContext server = singleplayer.getServer();
			server.runCommand("time set 1000");
			server.runCommand("gamemode survival @a");
			server.runCommand("effect give @a minecraft:resistance infinite 255 true");
			server.runCommand("clear @a");

			// E5.3: scale 4 -> 5 costs paper + compass; the drawing map keeps quill and ink (D25).
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				ServerLevel level = player.level();
				level.setBlockAndUpdate(TABLE, Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
				player.openMenu(level.getBlockState(TABLE).getMenuProvider(level, TABLE));
				CartographyTableMenu menu = (CartographyTableMenu) player.containerMenu;
				ItemStack map = MapItem.create(level, 0, 0, (byte) 4, true, false);
				map.set(ModComponents.INK_STATE, new InkState(true, 1234, MapMode.DRAWING));
				player.getInventory().setItem(20, new ItemStack(Items.PAPER, 1));
				menu.getSlot(CartographyTableMenu.MAP_SLOT).set(map);
				menu.getSlot(CartographyTableMenu.ADDITIONAL_SLOT).set(new ItemStack(Items.COMPASS));
				menu.broadcastChanges();
			});
			context.waitTicks(10);
			context.takeScreenshot("minimapmod-scales-01-zoom-preview");
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				CartographyTableMenu menu = (CartographyTableMenu) player.containerMenu;
				check(!menu.getSlot(CartographyTableMenu.RESULT_SLOT).getItem().isEmpty(),
					"no zoom result for scale 4 + compass + paper in inventory");
				menu.clicked(CartographyTableMenu.RESULT_SLOT, 0, ContainerInput.QUICK_MOVE, player);
				ItemStack scaled = findMap(player, 5);
				check(scaled != null, "no scale-5 map in the inventory after taking the result");
				InkState ink = scaled.get(ModComponents.INK_STATE);
				check(ink != null && ink.mode() == MapMode.DRAWING && ink.inkPixels() == 1234,
					"zoom out lost quill or ink: " + ink);
				check(player.getInventory().countItem(Items.PAPER) == 0, "paper was not consumed");
				check(menu.getSlot(CartographyTableMenu.ADDITIONAL_SLOT).getItem().isEmpty(),
					"compass was not consumed");
			});

			// E5.1: default max scale is 6, so a scale-6 map cannot go to 7.
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				CartographyTableMenu menu = (CartographyTableMenu) player.containerMenu;
				menu.getSlot(CartographyTableMenu.MAP_SLOT).set(MapItem.create(player.level(), 0, 0, (byte) 6, true,
					false));
				menu.getSlot(CartographyTableMenu.ADDITIONAL_SLOT).set(new ItemStack(Items.ECHO_SHARD));
				player.getInventory().setItem(21, new ItemStack(Items.PAPER, 1));
				menu.broadcastChanges();
			});
			context.waitTicks(10);
			context.takeScreenshot("minimapmod-scales-02-max-scale");
			server.runOnServer(s -> {
				CartographyTableMenu menu = (CartographyTableMenu) player(s).containerMenu;
				check(menu.getSlot(CartographyTableMenu.RESULT_SLOT).getItem().isEmpty(),
					"scale 6 should not zoom past the configured maximum");
				player(s).closeContainer();
			});
			server.runCommand("clear @a");

			// E4.1: placing any banner with a covering map in the inventory adds the marker, no click, no ink.
			BlockPos bannerPos = new BlockPos(8, -60, 8);
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				ServerLevel level = player.level();
				ItemStack map = MapItem.create(level, 0, 0, (byte) 0, true, false);
				player.getInventory().setItem(9, map);
				ItemStack banner = new ItemStack(Items.BANNER.pick(DyeColor.RED));
				banner.set(DataComponents.CUSTOM_NAME, Component.literal("Base"));
				player.setItemInHand(InteractionHand.MAIN_HAND, banner);
				BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(bannerPos.below()).add(0, 0.5, 0), Direction.UP,
					bannerPos.below(), false);
				player.gameMode.useItemOn(player, level, banner, InteractionHand.MAIN_HAND, hit);
				check(level.getBlockState(bannerPos).is(Blocks.BANNER.pick(DyeColor.RED)), "banner was not placed");
				MapItemSavedData data = MapItem.getSavedData(map, level);
				check(data != null && hasBanner(data, bannerPos, "Base"), "map did not get the named banner marker");
			});
			context.waitTicks(40);
			boolean clientSeesBanner = context.computeOnClient(client -> clientHasBanner(bannerPos));
			check(clientSeesBanner, "banner waypoint did not reach the client");
			server.runCommand("tp @a 8 -60 -20 0 0");
			context.waitTicks(20);
			context.takeScreenshot("minimapmod-waypoint-01-beam");

			// E4.4: breaking the banner removes the marker from the map and from the client.
			server.runOnServer(s -> player(s).level().destroyBlock(bannerPos, false));
			context.waitTicks(40);
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				MapItemSavedData data = MapItem.getSavedData(player.getInventory().getItem(9), player.level());
				check(data != null && data.getBanners().isEmpty(), "broken banner is still a marker on the map");
			});
			boolean clientStillSees = context.computeOnClient(client -> clientHasBanner(bannerPos));
			check(!clientStillSees, "broken banner is still a waypoint on the client");
			context.takeScreenshot("minimapmod-waypoint-02-removed");
		}
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private static ItemStack findMap(ServerPlayer player, int scale) {
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			MapItemSavedData data = MapItem.getSavedData(stack, player.level());
			if (stack.is(Items.FILLED_MAP) && data != null && data.scale == scale) {
				return stack;
			}
		}
		return null;
	}

	private static boolean hasBanner(MapItemSavedData data, BlockPos pos, String name) {
		for (MapBanner banner : data.getBanners()) {
			if (banner.pos().equals(pos) && banner.name().map(Component::getString).orElse("").equals(name)) {
				return true;
			}
		}
		return false;
	}

	private static boolean clientHasBanner(BlockPos pos) {
		for (WaypointSyncPayload.MapEntry entry : ClientWaypointStore.maps()) {
			for (MapBanner banner : entry.banners()) {
				if (banner.pos().equals(pos)) {
					return true;
				}
			}
		}
		return false;
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
