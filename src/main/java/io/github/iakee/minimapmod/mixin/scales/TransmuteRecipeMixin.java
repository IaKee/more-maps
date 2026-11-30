package io.github.iakee.minimapmod.mixin.scales;

import io.github.iakee.minimapmod.scales.ScalesItems;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.TransmuteRecipe;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TransmuteRecipe.class)
public abstract class TransmuteRecipeMixin {
	@Shadow
	@Final
	private Ingredient material;

	@Inject(
		method = "assemble(Lnet/minecraft/world/item/crafting/CraftingInput;)Lnet/minecraft/world/item/ItemStack;",
		at = @At("RETURN")
	)
	private void minimapmod$stripInkStateOnMapClone(CraftingInput input, CallbackInfoReturnable<ItemStack> cir) {
		ItemStack result = cir.getReturnValue();
		if (result != null && !result.isEmpty() && result.has(DataComponents.MAP_ID) && this.material.test(new ItemStack(Items.MAP))) {
			ScalesItems.stripCloneExcludedComponents(result);
		}
	}
}
