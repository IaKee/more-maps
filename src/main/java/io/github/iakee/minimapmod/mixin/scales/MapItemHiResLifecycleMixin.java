package io.github.iakee.minimapmod.mixin.scales;

import io.github.iakee.minimapmod.scales.hires.HiResService;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** H6: zoom out creates blank high-resolution data for the new map; locking copies it to the new id. */
@Mixin(MapItem.class)
public abstract class MapItemHiResLifecycleMixin {
	@Unique
	private static MapId minimapmod$lockingFrom;

	@Inject(method = "scaleMap", at = @At("TAIL"))
	private static void minimapmod$createHiRes(ItemStack stack, ServerLevel level, CallbackInfo ci) {
		MapItemSavedData data = MapItem.getSavedData(stack, level);
		if (data != null) {
			HiResService.onMapCreated(stack, level, data.scale);
		}
	}

	@Inject(method = "lockMap", at = @At("HEAD"))
	private static void minimapmod$rememberOriginal(ItemStack stack, ServerLevel level, CallbackInfo ci) {
		minimapmod$lockingFrom = stack.get(DataComponents.MAP_ID);
	}

	@Inject(method = "lockMap", at = @At("TAIL"))
	private static void minimapmod$copyHiRes(ItemStack stack, ServerLevel level, CallbackInfo ci) {
		MapId original = minimapmod$lockingFrom;
		minimapmod$lockingFrom = null;
		HiResService.onMapLocked(stack, level, original);
	}
}
