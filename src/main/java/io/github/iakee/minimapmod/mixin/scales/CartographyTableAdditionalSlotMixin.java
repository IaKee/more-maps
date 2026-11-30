package io.github.iakee.minimapmod.mixin.scales;

import io.github.iakee.minimapmod.scales.ScalesItems;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.world.inventory.CartographyTableMenu$4")
public abstract class CartographyTableAdditionalSlotMixin {
	@Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
	private void minimapmod$allowScaleIngredients(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
		if (ScalesItems.isAnyScaleIngredient(stack)) {
			cir.setReturnValue(true);
		}
	}
}
