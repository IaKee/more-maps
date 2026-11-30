package io.github.iakee.minimapmod.mixin.history;

import java.util.Map;
import net.minecraft.world.level.saveddata.maps.MapBanner;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets the historical map drop the banner markers that {@code MapItemSavedData.locked()} copies (D24). */
@Mixin(MapItemSavedData.class)
public interface MapItemSavedDataHistoryAccessor {
	@Accessor("bannerMarkers")
	Map<String, MapBanner> minimapmod$getHistoryBannerMarkers();

	@Invoker("removeDecoration")
	void minimapmod$removeHistoryDecoration(String id);
}
