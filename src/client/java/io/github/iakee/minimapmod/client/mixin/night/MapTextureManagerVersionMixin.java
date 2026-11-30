package io.github.iakee.minimapmod.client.mixin.night;

import io.github.iakee.minimapmod.client.map.MapDataVersions;
import io.github.iakee.minimapmod.client.map.MapRenderOverrides;
import net.minecraft.client.resources.MapTextureManager;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The client got new pixels for a map, so derived textures must be rebuilt; leaving the world drops them. */
@Mixin(MapTextureManager.class)
public abstract class MapTextureManagerVersionMixin {
	@Inject(method = "update", at = @At("HEAD"))
	private void minimapmod$bumpVersion(MapId id, MapItemSavedData data, CallbackInfo ci) {
		MapDataVersions.bump(id.id());
	}

	@Inject(method = "resetData", at = @At("HEAD"))
	private void minimapmod$reset(CallbackInfo ci) {
		MapRenderOverrides.clear();
	}
}
