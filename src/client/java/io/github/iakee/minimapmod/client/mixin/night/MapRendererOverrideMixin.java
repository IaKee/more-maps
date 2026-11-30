package io.github.iakee.minimapmod.client.mixin.night;

import io.github.iakee.minimapmod.client.map.MapRenderOverrides;
import net.minecraft.client.renderer.MapRenderer;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MapRenderer.class)
public abstract class MapRendererOverrideMixin {
	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void minimapmod$overrideMapRender(MapId mapId, MapItemSavedData mapData, MapRenderState state,
		CallbackInfo ci) {
		MapRenderOverrides.apply(mapId, mapData, state);
	}
}
