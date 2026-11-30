package io.github.iakee.minimapmod.gametest;

import io.github.iakee.minimapmod.api.MapStateQuery;
import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.api.ModComponents.InkState;
import io.github.iakee.minimapmod.api.ModComponents.MapMode;
import io.github.iakee.minimapmod.api.ModConfig;
import io.github.iakee.minimapmod.client.hud.HudModule;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import com.mojang.blaze3d.platform.InputConstants;

/**
 * In-game checks of the ink rules (D7–D10, E2) and of the HUD outside the map area (E1.3, E3.5). Screenshots of the
 * HUD go to the run directory for a visual check.
 */
public final class InkAndHudClientGameTest implements FabricClientGameTest {
	private static final int MAP_SLOT = 9;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			singleplayer.getConnection().waitForChunksRender();
			TestServerContext server = singleplayer.getServer();
			server.runCommand("time set 1000");
			server.runCommand("gamemode survival @a");
			server.runCommand("effect give @a minecraft:resistance infinite 255 true");
			server.runCommand("clear @a");

			// D10: using an empty map creates a blank map that does not draw without quill and ink, even in hand.
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.MAP));
				player.gameMode.useItem(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
			});
			context.waitTicks(60);
			server.runOnServer(s -> {
				ItemStack held = player(s).getMainHandItem();
				check(held.is(Items.FILLED_MAP), "using an empty map did not give a filled map: " + held);
				check(!MapStateQuery.isDrawing(held), "a new map must not be drawing");
				check(painted(s, held) == 0, "a new map must be blank, painted " + painted(s, held));
			});

			// E2.1: filled map + feather + ink sac (crafting) becomes a drawing map with a full sac of ink.
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				ItemStack map = player.getMainHandItem().copy();
				CraftingInput input = CraftingInput.of(2, 2,
					List.of(map, new ItemStack(Items.FEATHER), new ItemStack(Items.INK_SAC), ItemStack.EMPTY));
				Optional<RecipeHolder<CraftingRecipe>> recipe = s.getRecipeManager().getRecipeFor(
					RecipeType.CRAFTING, input, player.level());
				check(recipe.isPresent(), "map + feather + ink sac has no crafting recipe");
				ItemStack result = recipe.get().value().assemble(input);
				InkState state = result.get(ModComponents.INK_STATE);
				check(state != null && state.mode() == MapMode.DRAWING && state.hasQuill()
					&& state.inkPixels() == ModConfig.get().ink().pixelsPerInkSac(),
					"crafted map is not drawing with a full sac: " + state);
			});

			// D7, D8, D8b: drawing in any slot spends ink, refills from sacs and loses the quill when they run out.
			server.runCommand("clear @a");
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				Inventory inventory = player.getInventory();
				ItemStack map = MapItem.create(player.level(), player.getBlockX(), player.getBlockZ(), (byte) 0,
					true, false);
				map.set(ModComponents.INK_STATE, new InkState(true, 50, MapMode.DRAWING));
				inventory.setItem(MAP_SLOT, map);
				inventory.setItem(20, new ItemStack(Items.INK_SAC, 2));
			});
			context.waitTicks(200);
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				ItemStack map = player.getInventory().getItem(MAP_SLOT);
				InkState state = map.get(ModComponents.INK_STATE);
				int expected = 50 + 2 * ModConfig.get().ink().pixelsPerInkSac();
				check(player.getInventory().countItem(Items.INK_SAC) == 0, "ink sacs were not consumed");
				check(state != null && state.mode() == MapMode.FINALIZED && !state.hasQuill(),
					"map should be finalized without quill after the ink ran out: " + state);
				check(painted(s, map) == expected, "painted " + painted(s, map) + " pixels, expected " + expected);
			});

			// D9: shift + right click with a drawing map in hand finalizes it.
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				ItemStack map = MapItem.create(player.level(), player.getBlockX() + 300, player.getBlockZ(), (byte) 0,
					true, false);
				map.set(ModComponents.INK_STATE, new InkState(true, 4096, MapMode.DRAWING));
				player.setItemInHand(InteractionHand.MAIN_HAND, map);
				player.setShiftKeyDown(true);
				player.gameMode.useItem(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
				player.setShiftKeyDown(false);
				InkState state = player.getMainHandItem().get(ModComponents.INK_STATE);
				check(state != null && state.mode() == MapMode.FINALIZED && !state.hasQuill(),
					"shift + right click did not finalize: " + state);
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			});

			// HUD inside the area, zoomed in, outside the area (arrow + distance) and in another dimension (hidden).
			context.waitTicks(20);
			context.takeScreenshot("minimapmod-hud-01-inside");
			float zoomBefore = context.computeOnClient(client -> HudModule.getState().getZoom());
			context.getInput().pressKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_EQUALS));
			context.getInput().pressKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_EQUALS));
			context.waitTicks(5);
			float zoomIn = context.computeOnClient(client -> HudModule.getState().getZoom());
			check(zoomIn > zoomBefore, "zoom key did not zoom in: " + zoomBefore + " -> " + zoomIn);
			context.takeScreenshot("minimapmod-hud-02-zoom-in");
			context.getInput().pressKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_MINUS));
			context.getInput().pressKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_MINUS));
			context.waitTicks(5);
			float zoomBack = context.computeOnClient(client -> HudModule.getState().getZoom());
			check(zoomBack == zoomBefore, "zoom out did not return: " + zoomBack + " vs " + zoomBefore);
			context.getInput().pressKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_H));
			context.waitTicks(2);
			check(!context.computeOnClient(client -> HudModule.getState().isVisible()), "H did not hide the HUD");
			context.getInput().pressKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_H));
			context.waitTicks(2);
			check(context.computeOnClient(client -> HudModule.getState().isVisible()), "H did not show the HUD again");
			server.runCommand("tp @a ~200 ~ ~");
			singleplayer.getConnection().waitForChunksRender();
			context.waitTicks(20);
			context.takeScreenshot("minimapmod-hud-03-outside-area");
			server.runCommand("execute in minecraft:the_nether run tp @a 0 70 0");
			context.waitTicks(100);
			context.takeScreenshot("minimapmod-hud-04-nether");
			boolean shownWithoutNetherMap = context.computeOnClient(client -> io.github.iakee.minimapmod.client.hud
				.HudModule.getState().isVisible());
			check(shownWithoutNetherMap, "HUD state should stay enabled; only the render hides without a map");

			// A drawing map of the Nether, in the Nether, is shown and draws there (E1.2, D7).
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				ItemStack map = MapItem.create(player.level(), player.getBlockX(), player.getBlockZ(), (byte) 0, true,
					false);
				map.set(ModComponents.INK_STATE, new InkState(true, 4096, MapMode.DRAWING));
				player.getInventory().setItem(MAP_SLOT + 1, map);
			});
			context.waitTicks(100);
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				ItemStack map = player.getInventory().getItem(MAP_SLOT + 1);
				MapItemSavedData data = MapItem.getSavedData(map, player.level());
				check(data != null && data.dimension.equals(net.minecraft.world.level.Level.NETHER),
					"nether map data missing or in the wrong dimension");
				int count = 0;
				for (byte color : data.colors) {
					if (color != 0) {
						count++;
					}
				}
				check(count > 0, "nether map did not draw in the nether");
			});
			context.takeScreenshot("minimapmod-hud-05-nether-map");
		}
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
