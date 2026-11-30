package io.github.iakee.minimapmod.client.mixin.night;

import io.github.iakee.minimapmod.client.map.MapStackContext;
import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FirstPersonHandsAndItems.class)
public abstract class FirstPersonMapContextMixin {
	@Inject(method = "extractMapRenderState", at = @At("HEAD"))
	private void minimapmod$setMapStack(LocalPlayer player, ItemStack stack, MapRenderState state,
		CallbackInfoReturnable<Boolean> cir) {
		MapStackContext.set(stack);
	}

	@Inject(method = "extractMapRenderState", at = @At("RETURN"))
	private void minimapmod$clearMapStack(LocalPlayer player, ItemStack stack, MapRenderState state,
		CallbackInfoReturnable<Boolean> cir) {
		MapStackContext.clear();
	}
}
