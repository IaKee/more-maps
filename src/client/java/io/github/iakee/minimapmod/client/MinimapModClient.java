package io.github.iakee.minimapmod.client;

import io.github.iakee.minimapmod.client.history.HistoryModule;
import io.github.iakee.minimapmod.client.hud.HudModule;
import io.github.iakee.minimapmod.client.ink.InkModule;
import io.github.iakee.minimapmod.client.night.NightModule;
import io.github.iakee.minimapmod.client.scales.ScalesModule;
import io.github.iakee.minimapmod.client.waypoint.WaypointModule;
import net.fabricmc.api.ClientModInitializer;

public final class MinimapModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		HudModule.initClient();
		InkModule.initClient();
		ScalesModule.initClient();
		WaypointModule.initClient();
		HistoryModule.initClient();
		NightModule.initClient();
	}
}
