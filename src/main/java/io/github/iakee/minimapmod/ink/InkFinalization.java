package io.github.iakee.minimapmod.ink;

import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.api.ModComponents.InkState;
import io.github.iakee.minimapmod.api.ModComponents.MapMode;
import io.github.iakee.minimapmod.history.HistoryService;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Puts a map in the finalized state and records the game day of the finalization (D45). */
public final class InkFinalization {
	private InkFinalization() {
	}

	public static void markFinalized(ItemStack stack, Level level) {
		stack.set(ModComponents.INK_STATE, new InkState(false, 0, MapMode.FINALIZED));
		MinecraftServer server = level.getServer();
		if (server != null) {
			stack.set(ModComponents.FINALIZED_DAY, HistoryService.currentDay(server));
		}
	}
}
