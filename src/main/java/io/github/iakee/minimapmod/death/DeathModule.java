package io.github.iakee.minimapmod.death;

import io.github.iakee.minimapmod.history.HistoryService;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.world.entity.item.ItemEntity;

/** Death location on the map (E10, D35-D43, D48-D50). */
public final class DeathModule {
	private static long lastForgetDay = Long.MIN_VALUE;

	private DeathModule() {
	}

	public static void init() {
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (entity instanceof ItemEntity item) {
				DeathService.onItemRemoved(item, level);
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 200 != 0) {
				return;
			}
			long day = HistoryService.currentDay(server);
			if (day != lastForgetDay) {
				lastForgetDay = day;
				DeathService.forgetOldPoints(server);
			}
		});
	}
}
