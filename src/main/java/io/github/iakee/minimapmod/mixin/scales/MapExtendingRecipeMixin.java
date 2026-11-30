package io.github.iakee.minimapmod.mixin.scales;

import io.github.iakee.minimapmod.scales.ScalesItems;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.MapExtendingRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MapExtendingRecipe.class)
public abstract class MapExtendingRecipeMixin {
	@Shadow
	private static ItemStack findFilledMap(CraftingInput input) {
		return ItemStack.EMPTY;
	}

	@Inject(
		method = "matches(Lnet/minecraft/world/item/crafting/CraftingInput;Lnet/minecraft/world/level/Level;)Z",
		at = @At("HEAD"),
		cancellable = true
	)
	private void minimapmod$matchesExtendedScale(
		CraftingInput input,
		Level level,
		CallbackInfoReturnable<Boolean> cir
	) {
		ItemStack mapStack = findFilledMap(input);
		if (mapStack.isEmpty()) {
			cir.setReturnValue(false);
			return;
		}
		MapItemSavedData savedData = MapItem.getSavedData(mapStack, level);
		if (savedData == null) {
			cir.setReturnValue(false);
			return;
		}
		cir.setReturnValue(ScalesItems.matchesCraftingTableZoom(input, mapStack, savedData));
	}
}
