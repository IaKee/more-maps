package io.github.iakee.minimapmod.gametest;

import io.github.iakee.minimapmod.MinimapMod;
import io.github.iakee.minimapmod.api.MapStateQuery;
import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.api.ModComponents.InkState;
import io.github.iakee.minimapmod.api.ModComponents.MapMode;
import io.github.iakee.minimapmod.client.scales.HiResClientStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.component.MapPostProcessing;
import net.minecraft.world.level.saveddata.maps.MapId;

/**
 * E6.4 (one client): the mod on a dedicated server, with the client connected over the network. Checks what only
 * a real connection exercises: the high-resolution payload, item components (night, death markers) reaching the
 * client, and the mod loading on a server without client classes.
 */
public final class DedicatedServerClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!eulaAccepted()) {
			MinimapMod.LOGGER.warn("Dedicated server game test skipped: run with -Pminimapmod.acceptEula=true to accept "
				+ "the Minecraft EULA (https://aka.ms/MinecraftEULA) for the test run");
			return;
		}
		try (TestDedicatedServerContext server = context.worldBuilder().createServer();
			TestDedicatedServerConnection connection = server.connect()) {
			connection.waitForChunksRender();
			server.runCommand("time set 1000");
			server.runCommand("gamemode survival @a");
			server.runCommand("effect give @a minecraft:resistance infinite 255 true");
			server.runCommand("clear @a");

			// High resolution: the 256x256 pixels reach the client through the mod payload.
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				ItemStack map = MapItem.create(player.level(), player.getBlockX(), player.getBlockZ(), (byte) 4, true,
					false);
				map.set(DataComponents.MAP_POST_PROCESSING, MapPostProcessing.SCALE);
				map.getItem().onCraftedPostProcess(map, player.level());
				map.set(ModComponents.INK_STATE, new InkState(true, 1_000_000, MapMode.DRAWING));
				player.setItemInHand(InteractionHand.MAIN_HAND, map);
			});
			context.waitTicks(60);
			MapId hiResId = server.computeOnServer(s -> player(s).getMainHandItem().get(DataComponents.MAP_ID));
			boolean received = context.computeOnClient(client -> {
				HiResClientStore.Entry entry = HiResClientStore.get(hiResId);
				if (entry == null || entry.resolution() != 256) {
					return false;
				}
				for (byte color : entry.colors()) {
					if (color != 0) {
						return true;
					}
				}
				return false;
			});
			check(received, "dedicated server: the client did not receive the high-resolution pixels");
			context.takeScreenshot("minimapmod-dedicated-01-hires");

			// Death marker: written on the server, visible in the client's copy of the item.
			int[] home = server.computeOnServer(s -> new int[] {player(s).getBlockX(), player(s).getBlockZ()});
			server.runCommand("clear @a");
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				player.getInventory().setItem(0, drawingMap(player, home));
				player.getInventory().setItem(1, new ItemStack(Items.DIRT, 3));
			});
			server.runCommand("kill @a");
			context.waitTicks(5);
			context.runOnClient(client -> client.player.respawn());
			context.waitFor(client -> client.player != null && client.player.isAlive());
			context.setScreen(() -> null);
			server.runOnServer(s -> player(s).getInventory().setItem(0, drawingMap(player(s), home)));
			context.waitTicks(20);
			int clientMarkers = context.computeOnClient(client ->
				MapStateQuery.deathMarkers(client.player.getInventory().getItem(0)).size());
			check(clientMarkers == 1, "dedicated server: the client does not see the death marker: " + clientMarkers);
			context.takeScreenshot("minimapmod-dedicated-02-death");
			server.runCommand("kill @e[type=item]");
			context.waitTicks(20);
			int clientMarkersAfter = context.computeOnClient(client ->
				MapStateQuery.deathMarkers(client.player.getInventory().getItem(0)).size());
			check(clientMarkersAfter == 0, "dedicated server: the marker did not go away on the client");
		}
	}

	private static boolean eulaAccepted() {
		try {
			return Files.readString(Path.of("eula.txt")).contains("eula=true");
		} catch (IOException exception) {
			return false;
		}
	}

	private static ItemStack drawingMap(ServerPlayer player, int[] center) {
		ItemStack map = MapItem.create(player.level(), center[0], center[1], (byte) 0, true, false);
		map.set(ModComponents.INK_STATE, new InkState(true, 1_000_000, MapMode.DRAWING));
		return map;
	}

	private static ServerPlayer player(MinecraftServer server) {
		List<ServerPlayer> players = server.getPlayerList().getPlayers();
		return players.getFirst();
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
