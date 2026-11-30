package io.github.iakee.minimapmod.api;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

public final class MapEvents {
	public static final Event<PixelsDrawn> PIXELS_DRAWN = EventFactory.createArrayBacked(
		PixelsDrawn.class,
		listeners -> (level, id, data, changedPixelIndices) -> {
			for (PixelsDrawn listener : listeners) {
				listener.onPixelsDrawn(level, id, data, changedPixelIndices);
			}
		}
	);

	public static final Event<MapFinalized> MAP_FINALIZED = EventFactory.createArrayBacked(
		MapFinalized.class,
		listeners -> (player, map, data) -> {
			for (MapFinalized listener : listeners) {
				listener.onMapFinalized(player, map, data);
			}
		}
	);

	private MapEvents() {
	}

	/**
	 * A drawing map changed pixels: new pixels and repaints of pixels that already had a color (D44). Indices are
	 * always in the vanilla 128x128 array ({@code x + z * 128}), also for high-resolution maps, whose overview is
	 * that array.
	 */
	@FunctionalInterface
	public interface PixelsDrawn {
		void onPixelsDrawn(ServerLevel level, MapId id, MapItemSavedData data, int[] changedPixelIndices);
	}

	@FunctionalInterface
	public interface MapFinalized {
		void onMapFinalized(ServerPlayer player, ItemStack map, MapItemSavedData data);
	}
}
