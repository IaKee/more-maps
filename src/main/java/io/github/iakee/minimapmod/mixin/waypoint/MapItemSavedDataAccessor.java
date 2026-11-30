package io.github.iakee.minimapmod.mixin.waypoint;

import java.util.Map;
import net.minecraft.world.level.saveddata.maps.MapBanner;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Gives the waypoint module access to the vanilla banner marker bookkeeping, so markers can be removed
 * even when the banner block no longer exists (vanilla only removes them lazily while the map updates).
 */
@Mixin(MapItemSavedData.class)
public interface MapItemSavedDataAccessor {
	@Accessor("bannerMarkers")
	Map<String, MapBanner> minimapmod$getBannerMarkers();

	@Invoker("removeDecoration")
	void minimapmod$removeDecoration(String id);
}
