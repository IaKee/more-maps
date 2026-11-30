package io.github.iakee.minimapmod.gametest;

import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.api.ModComponents.InkState;
import io.github.iakee.minimapmod.api.ModComponents.MapMode;
import io.github.iakee.minimapmod.client.history.HistoricalMapScreen;
import io.github.iakee.minimapmod.history.HistoricalMapMenu;
import io.github.iakee.minimapmod.history.HistoryService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.gui.screens.inventory.CartographyTableScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * End-to-end check in a real client + integrated server: a drawing map paints from the inventory, the history
 * records presence and pixels, the cartography table shows the "History" button, the historical map screen opens,
 * and drawing a day puts a locked historical map in the result slot. Screenshots go to the run directory.
 */
public final class MinimapClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		TestWorldSave save;
		long[] days = new long[2];
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			save = singleplayer.getWorldSave();
			singleplayer.getConnection().waitForChunksRender();
			TestServerContext server = singleplayer.getServer();
			server.runCommand("gamemode creative @a");
			server.runCommand("time set 1000");

			// 1. A map in DRAWING state anywhere in the inventory paints around the player.
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				ItemStack map = MapItem.create(player.level(), player.getBlockX(), player.getBlockZ(), (byte) 0,
					true, false);
				map.set(ModComponents.INK_STATE, new InkState(true, 4096, MapMode.DRAWING));
				player.getInventory().setItem(9, map);
				player.getInventory().setItem(10, new ItemStack(Items.INK_SAC, 16));
			});
			context.waitTicks(120);
			int paintedDay0 = server.computeOnServer(s -> painted(s, player(s).getInventory().getItem(9)));
			check(paintedDay0 > 0, "drawing map in the inventory painted nothing");
			long day0 = server.computeOnServer(HistoryService::currentDay);
			List<Long> online = server.computeOnServer(s -> HistoryService.daysOnline(player(s).getUUID()));
			check(online.contains(day0), "presence of day " + day0 + " not recorded: " + online);
			context.takeScreenshot("minimapmod-01-hud");

			// 2. Next game day, walk a bit so the map draws more.
			server.runCommand("time add 24000");
			server.runCommand("tp @a ~30 ~ ~");
			context.waitTicks(120);
			long dayAfter = server.computeOnServer(HistoryService::currentDay);
			check(dayAfter == day0 + 1, "day did not advance: " + day0 + " -> " + dayAfter);
			// Ten more days online, so the list (9 visible rows) needs scrolling.
			for (int i = 0; i < 10; i++) {
				server.runCommand("time add 24000");
				context.waitTicks(25);
			}
			long day1 = server.computeOnServer(HistoryService::currentDay);
			days[0] = day0;
			days[1] = day1;
			check(day1 == day0 + 11, "days did not advance: " + day0 + " -> " + day1);
			List<Long> onlineAfter = server.computeOnServer(s -> HistoryService.daysOnline(player(s).getUUID()));
			check(onlineAfter.contains(day1), "presence of day " + day1 + " not recorded: " + onlineAfter);

			// 3. Cartography table shows the "History" button, which opens the historical map screen.
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				ServerLevel level = player.level();
				BlockPos pos = player.blockPosition().north(2);
				level.setBlockAndUpdate(pos, Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
				player.openMenu(level.getBlockState(pos).getMenuProvider(level, pos));
			});
			context.waitForScreen(CartographyTableScreen.class);
			context.takeScreenshot("minimapmod-02-cartography");
			context.clickScreenButton("minimapmod.history.button.open");
			context.waitForScreen(HistoricalMapScreen.class);
			context.waitTicks(20);
			context.takeScreenshot("minimapmod-03a-history-empty");

			// Every message under the preview fits its lines in both languages (98 px wide, 3 lines in total:
			// the cost line plus up to 2 lines of hint, or up to 3 lines of error).
			List<String> tooLong = context.computeOnClient(client -> textsThatDoNotFit(client));
			check(tooLong.isEmpty(), "texts too long for the historical map screen: " + tooLong);

			// 4. Fill the slots; the most recent day is selected and previewed.
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				check(player.containerMenu instanceof HistoricalMapMenu, "server did not open the historical menu");
				HistoricalMapMenu menu = (HistoricalMapMenu) player.containerMenu;
				menu.getSlot(HistoricalMapMenu.TEMPLATE_SLOT).set(player.getInventory().getItem(9).copy());
				menu.getSlot(HistoricalMapMenu.EMPTY_MAP_SLOT).set(new ItemStack(Items.MAP, 2));
				menu.getSlot(HistoricalMapMenu.CLOCK_SLOT).set(new ItemStack(Items.CLOCK, 2));
				menu.getSlot(HistoricalMapMenu.INK_SLOT).set(new ItemStack(Items.INK_SAC, 8));
				menu.broadcastChanges();
			});
			context.waitTicks(40);
			context.takeScreenshot("minimapmod-03-history-screen");

			// E8.5 with the mouse: 12 days, most recent first. Click the second row, scroll to the end and click the
			// last visible row (day 0), then scroll back and click the first row.
			clickDayRow(context, 1);
			context.waitTicks(20);
			check(Long.valueOf(day1 - 1).equals(context.computeOnClient(client -> screen(client).previewDay())),
				"clicking the second row did not preview day " + (day1 - 1));
			moveToDayRow(context, 4);
			for (int notch = 0; notch < 5; notch++) {
				context.getInput().scroll(-1);
			}
			context.waitTicks(2);
			check(context.computeOnClient(client -> screen(client).scrollOffset()) == 3,
				"scrolling down should stop at the last page (offset 3 of 12 days)");
			clickDayRow(context, 8);
			context.waitTicks(20);
			check(Long.valueOf(day0).equals(context.computeOnClient(client -> screen(client).previewDay())),
				"last row after scrolling should be day " + day0);
			context.takeScreenshot("minimapmod-03b-history-scrolled-day0");
			for (int notch = 0; notch < 5; notch++) {
				context.getInput().scroll(1);
			}
			context.waitTicks(2);
			check(context.computeOnClient(client -> screen(client).scrollOffset()) == 0, "scrolling up should return");
			// Fast clicking: previews are coalesced on the server, and the last click wins.
			for (int click = 0; click < 20; click++) {
				clickDayRow(context, click % 2);
			}
			clickDayRow(context, 2);
			context.waitTicks(40);
			check(Long.valueOf(day1 - 2).equals(context.computeOnClient(client -> screen(client).previewDay())),
				"after fast clicks the preview should be the last clicked day " + (day1 - 2));
			clickDayRow(context, 0);
			context.waitTicks(20);
			check(Long.valueOf(day1).equals(context.computeOnClient(client -> screen(client).previewDay())),
				"clicking the first row did not preview day " + day1);

			// 5. Draw: a new locked map with HISTORICAL(day1) and the snapshot colors appears in the result slot.
			context.clickScreenButton("minimapmod.history.button.draw");
			context.waitTicks(40);
			context.takeScreenshot("minimapmod-04-history-created");
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				HistoricalMapMenu menu = (HistoricalMapMenu) player.containerMenu;
				ItemStack result = menu.getSlot(HistoricalMapMenu.RESULT_SLOT).getItem();
				check(result.is(Items.FILLED_MAP), "no historical map in the result slot: " + result);
				ModComponents.HistoricalMap historical = result.get(ModComponents.HISTORICAL);
				check(historical != null && historical.day() == day1, "wrong HISTORICAL component: " + historical);
				MapItemSavedData data = MapItem.getSavedData(result, player.level());
				check(data != null && data.locked, "historical map data missing or not locked");
				check(data.getBanners().isEmpty(), "historical map must not carry banners");
				check(!result.get(DataComponents.MAP_ID).equals(
					menu.getSlot(HistoricalMapMenu.TEMPLATE_SLOT).getItem().get(DataComponents.MAP_ID)),
					"historical map must get a new MapId");
				check(painted(s, result) >= paintedDay0, "historical map has fewer pixels than day 0 drew");
				check(menu.getSlot(HistoricalMapMenu.CLOCK_SLOT).getItem().getCount() == 1, "clock not consumed");
				check(menu.getSlot(HistoricalMapMenu.EMPTY_MAP_SLOT).getItem().getCount() == 1,
					"empty map not consumed");
				check(menu.getSlot(HistoricalMapMenu.INK_SLOT).getItem().getCount() < 8, "ink not consumed");
				check(!menu.getSlot(HistoricalMapMenu.TEMPLATE_SLOT).getItem().isEmpty(), "template was consumed");

				// Shift + click: a clock goes to the clock slot, an unrelated item stays in the inventory.
				player.getInventory().setItem(0, new ItemStack(Items.CLOCK));
				player.getInventory().setItem(1, new ItemStack(Items.STONE));
				menu.quickMoveStack(player, HOTBAR_START);
				menu.quickMoveStack(player, HOTBAR_START + 1);
				check(menu.getSlot(HistoricalMapMenu.CLOCK_SLOT).getItem().getCount() == 2,
					"shift + click did not move the clock to its slot");
				check(player.getInventory().getItem(1).is(Items.STONE), "shift + click moved an unrelated item");
			});
			// Close like ESC does: the server gives the inputs and the result back to the inventory.
			server.runOnServer(s -> player(s).closeContainer());
			context.waitTicks(5);
		}

		// 6. Reopen the world: the history engine restarts and keeps presence and pixels; the historical map
		//    (returned to the inventory when the menu closed) keeps its locked data.
		Path history = save.getSaveDirectory().resolve("data").resolve("minimapmod").resolve("history");
		check(Files.isRegularFile(history.resolve("presence.dat")), "presence.dat not written on shutdown");
		check(Files.isRegularFile(history.resolve("meta.dat")), "meta.dat not written on shutdown");
		check(Files.isDirectory(history.resolve("regions").resolve("minecraft").resolve("overworld")),
			"no overworld region files written");
		try (TestSingleplayerContext reopened = save.open()) {
			reopened.getConnection().waitForChunksRender();
			reopened.getServer().runOnServer(s -> {
				ServerPlayer player = player(s);
				List<Long> online = HistoryService.daysOnline(player.getUUID());
				check(online.contains(days[0]) && online.contains(days[1]), "presence lost after reopening: " + online);
				ItemStack template = player.getInventory().getItem(9);
				MapItemSavedData data = MapItem.getSavedData(template, player.level());
				check(data != null, "template map lost");
				int painted = HistoryService.snapshot(data.dimension, data.centerX, data.centerZ, data.scale, days[1])
					.paintedPixels();
				check(painted > 0, "history snapshot empty after reopening");
				ItemStack historical = ItemStack.EMPTY;
				for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
					if (player.getInventory().getItem(slot).has(ModComponents.HISTORICAL)) {
						historical = player.getInventory().getItem(slot);
					}
				}
				check(!historical.isEmpty(), "historical map was not returned to the inventory");
				MapItemSavedData historicalData = MapItem.getSavedData(historical, player.level());
				check(historicalData != null && historicalData.locked && painted(s, historical) > 0,
					"historical map data not persisted");

				// The historical map in an item frame, in front of the player.
				ServerLevel level = player.level();
				BlockPos framePos = player.blockPosition().above().north(3);
				level.setBlockAndUpdate(framePos.north(), Blocks.STONE.defaultBlockState());
				ItemFrame frame = new ItemFrame(level, framePos, Direction.SOUTH);
				frame.setItem(historical.copyWithCount(1));
				level.addFreshEntity(frame);
			});
			context.getInput().lookAt(context.computeOnClient(client -> client.player.blockPosition().above().north(4)));
			context.waitTicks(40);
			reopened.getServer().runOnServer(s -> check(!player(s).level().getEntitiesOfClass(ItemFrame.class,
				player(s).getBoundingBox().inflate(6)).isEmpty(), "item frame with the historical map fell"));
			context.takeScreenshot("minimapmod-05-item-frame");
		}
	}

	/** Menu index of hotbar slot 0: 5 inputs/result + 27 main inventory slots. */
	private static final int HOTBAR_START = 5 + 27;

	private static HistoricalMapScreen screen(net.minecraft.client.Minecraft client) {
		return (HistoricalMapScreen) client.gui.screen();
	}

	private static void clickDayRow(ClientGameTestContext context, int row) {
		moveToDayRow(context, row);
		context.getInput().pressMouse(0);
	}

	/** Moves the real cursor over a row of the day list (window pixels = GUI pixels × scale). */
	private static void moveToDayRow(ClientGameTestContext context, int row) {
		double[] pos = context.computeOnClient(client -> {
			HistoricalMapScreen screen = screen(client);
			double scale = client.getWindow().getGuiScale();
			int left = (screen.width - HistoricalMapMenu.IMAGE_WIDTH) / 2;
			int top = (screen.height - HistoricalMapMenu.IMAGE_HEIGHT) / 2;
			return new double[] {(left + 30) * scale, (top + 18 + row * 11 + 5) * scale};
		});
		context.getInput().setCursorPos(pos[0], pos[1]);
	}

	private static List<String> textsThatDoNotFit(net.minecraft.client.Minecraft client) {
		List<String> result = new java.util.ArrayList<>();
		int width = HistoricalMapMenu.INPUT_X - 84 - 4;
		for (String lang : List.of("en_us", "pt_br")) {
			String path = "/assets/minimapmod/lang/" + lang + ".json";
			com.google.gson.JsonObject json;
			try (var in = MinimapClientGameTest.class.getResourceAsStream(path)) {
				check(in != null, "missing " + path);
				json = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in,
					java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
			} catch (java.io.IOException exception) {
				throw new java.io.UncheckedIOException(exception);
			}
			for (String key : json.keySet()) {
				int maxLines;
				if (key.startsWith("minimapmod.history.error.") || key.equals("minimapmod.history.approximate")) {
					maxLines = 2; // second item under the cost line (an error alone would even have 3 lines)
				} else if (key.equals("minimapmod.history.cost")) {
					maxLines = 1;
				} else {
					continue;
				}
				// Days get 5 digits; the cost stays in 3 digits even with an extreme pixelsPerInkSac.
				String sample = key.equals("minimapmod.history.cost") ? "999" : "99999";
				String text = json.get(key).getAsString().replace("%s", sample);
				int lines = client.font.split(net.minecraft.network.chat.Component.literal(text), width).size();
				if (lines > maxLines) {
					result.add(lang + " " + key + " (" + lines + " lines)");
				}
			}
		}
		return result;
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private static int painted(MinecraftServer server, ItemStack map) {
		MapItemSavedData data = MapItem.getSavedData(map, server.overworld());
		if (data == null) {
			return 0;
		}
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
