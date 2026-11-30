package io.github.iakee.minimapmod;

import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.api.ModConfig;
import io.github.iakee.minimapmod.death.DeathModule;
import io.github.iakee.minimapmod.history.HistoryModule;
import io.github.iakee.minimapmod.ink.InkModule;
import io.github.iakee.minimapmod.night.NightModule;
import io.github.iakee.minimapmod.scales.ScalesModule;
import io.github.iakee.minimapmod.waypoint.WaypointModule;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class MinimapMod implements ModInitializer {
	public static final String MOD_ID = "minimapmod";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ModComponents.init();
		ModConfig.load();
		InkModule.init();
		ScalesModule.init();
		WaypointModule.init();
		HistoryModule.init();
		NightModule.init();
		DeathModule.init();
	}
}
