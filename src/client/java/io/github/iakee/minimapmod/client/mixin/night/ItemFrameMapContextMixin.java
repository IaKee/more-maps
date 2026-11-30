package io.github.iakee.minimapmod.client.mixin.night;

import io.github.iakee.minimapmod.client.map.MapStackContext;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.client.renderer.entity.state.ItemFrameRenderState;
import net.minecraft.world.entity.decoration.ItemFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemFrameRenderer.class)
public abstract class ItemFrameMapContextMixin {
	private static final String EXTRACT = "extractRenderState(Lnet/minecraft/world/entity/decoration/ItemFrame;"
		+ "Lnet/minecraft/client/renderer/entity/state/ItemFrameRenderState;F)V";

	@Inject(method = EXTRACT, at = @At("HEAD"))
	private void minimapmod$setMapStack(ItemFrame frame, ItemFrameRenderState state, float partialTicks,
		CallbackInfo ci) {
		MapStackContext.set(frame.getItem());
	}

	@Inject(method = EXTRACT, at = @At("RETURN"))
	private void minimapmod$clearMapStack(ItemFrame frame, ItemFrameRenderState state, float partialTicks,
		CallbackInfo ci) {
		MapStackContext.clear();
	}
}
