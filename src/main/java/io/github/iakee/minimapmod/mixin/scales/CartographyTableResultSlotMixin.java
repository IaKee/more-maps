package io.github.iakee.minimapmod.mixin.scales;

import io.github.iakee.minimapmod.scales.ScalesItems;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.world.inventory.CartographyTableMenu$5")
public abstract class CartographyTableResultSlotMixin {
	@Shadow
	@Final
	CartographyTableMenu this$0;

	@Inject(method = "onTake", at = @At("HEAD"))
	private void minimapmod$consumeComplementaryScaleIngredient(Player player, ItemStack stack, CallbackInfo ci) {
		if (player == null) {
			return;
		}
		ItemStack mapStack = this.this$0.slots.get(CartographyTableMenu.MAP_SLOT).getItem();
		ItemStack additionalStack = this.this$0.slots.get(CartographyTableMenu.ADDITIONAL_SLOT).getItem();
		MapItemSavedData savedData = MapItem.getSavedData(mapStack, player.level());
		if (savedData != null && ScalesItems.canZoomInCartography(mapStack, savedData, additionalStack, player.getInventory())) {
			ScalesItems.consumeComplementaryCartographyIngredient(mapStack, savedData, additionalStack, player.getInventory());
		}
	}
}
