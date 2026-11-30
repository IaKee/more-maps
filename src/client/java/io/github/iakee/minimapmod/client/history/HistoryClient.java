package io.github.iakee.minimapmod.client.history;

import io.github.iakee.minimapmod.history.HistoricalMapMenu;
import io.github.iakee.minimapmod.history.HistoryPayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.CartographyTableScreen;
import net.minecraft.network.chat.Component;

/** Client wiring of the historical map: screen, packets and the "History" button on the cartography table. */
public final class HistoryClient {
	private static final int CARTOGRAPHY_WIDTH = 176;
	private static final int CARTOGRAPHY_HEIGHT = 166;

	/** Days that arrived before the screen finished opening. */
	private static HistoryPayloads.Days pendingDays;

	private HistoryClient() {
	}

	public static void init() {
		MenuScreens.register(HistoricalMapMenu.TYPE, HistoricalMapScreen::new);

		ClientPlayNetworking.registerGlobalReceiver(HistoryPayloads.Days.TYPE, (payload, context) -> {
			if (context.client().gui.screen() instanceof HistoricalMapScreen screen
				&& screen.getMenu().containerId == payload.containerId()) {
				screen.acceptDays(payload);
			} else {
				pendingDays = payload;
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(HistoryPayloads.Preview.TYPE, (payload, context) -> {
			if (context.client().gui.screen() instanceof HistoricalMapScreen screen
				&& screen.getMenu().containerId == payload.containerId()) {
				screen.acceptPreview(payload);
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(HistoryPayloads.CreateResult.TYPE, (payload, context) -> {
			if (context.client().gui.screen() instanceof HistoricalMapScreen screen
				&& screen.getMenu().containerId == payload.containerId()) {
				screen.acceptCreateResult(payload);
			}
		});

		ScreenEvents.AFTER_INIT.register(HistoryClient::addCartographyButton);
	}

	static HistoryPayloads.Days takePendingDays(int containerId) {
		HistoryPayloads.Days days = pendingDays;
		pendingDays = null;
		return days != null && days.containerId() == containerId ? days : null;
	}

	private static void addCartographyButton(Minecraft client, net.minecraft.client.gui.screens.Screen screen,
		int width, int height) {
		if (!(screen instanceof CartographyTableScreen)
			|| !ClientPlayNetworking.canSend(HistoryPayloads.OpenHistoricalScreen.TYPE)) {
			return;
		}
		int left = (width - CARTOGRAPHY_WIDTH) / 2;
		int top = (height - CARTOGRAPHY_HEIGHT) / 2;
		Button button = Button.builder(Component.translatable("minimapmod.history.button.open"),
				pressed -> ClientPlayNetworking.send(new HistoryPayloads.OpenHistoricalScreen()))
			.bounds(left + CARTOGRAPHY_WIDTH - 58, top + 2, 54, 12)
			.tooltip(Tooltip.create(Component.translatable("minimapmod.history.button.open.tooltip")))
			.build();
		Screens.getWidgets(screen).add(button);
	}
}
