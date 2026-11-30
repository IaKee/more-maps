package io.github.iakee.minimapmod.mixin.night;

import io.github.iakee.minimapmod.night.NightMapService;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fills in the lights of a night map crafted with glow ink when the result is taken. */
@Mixin(MapItem.class)
public abstract class MapItemNightMixin {
	@Inject(method = "onCraftedPostProcess", at = @At("HEAD"))
	private void minimapmod$fillNightLights(ItemStack stack, Level level, CallbackInfo ci) {
		if (level instanceof ServerLevel serverLevel) {
			NightMapService.fillPending(stack, serverLevel);
		}
	}
}
