package io.github.iakee.minimapmod.client.mixin.scales;

import io.github.iakee.minimapmod.client.scales.CartographyScalesOverlay;
import io.github.iakee.minimapmod.scales.ScalesItems;
import io.github.iakee.minimapmod.scales.ScalesLogic;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CartographyTableScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CartographyTableScreen.class)
public abstract class CartographyTableScreenMixin extends AbstractContainerScreen<CartographyTableMenu> {
	protected CartographyTableScreenMixin(CartographyTableMenu menu, Inventory playerInventory, Component title) {
		super(menu, playerInventory, title);
	}

	@Redirect(
		method = "extractBackground",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/item/ItemStack;is(Ljava/lang/Object;)Z",
			ordinal = 1
		)
	)
	private boolean minimapmod$treatScaleIngredientsAsZoomAttempt(ItemStack additionalStack, Object paperItem) {
		return additionalStack.is((Item) paperItem) || ScalesItems.isAnyScaleIngredient(additionalStack);
	}

	@Redirect(
		method = "extractBackground",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/tags/TagKey;)Z"
		)
	)
	private boolean minimapmod$validateExtendedCartographyZoom(ItemStack mapStack, TagKey<Item> extendableTag) {
		if (!mapStack.is(extendableTag) || this.minecraft == null || this.minecraft.level == null) {
			return false;
		}
		ItemStack additionalStack = this.menu.getSlot(CartographyTableMenu.ADDITIONAL_SLOT).getItem();
		MapItemSavedData savedData = MapItem.getSavedData(mapStack, this.minecraft.level);
		Container playerInventory = this.minecraft.player != null ? this.minecraft.player.getInventory() : null;
		return ScalesItems.canZoomInCartography(mapStack, savedData, additionalStack, playerInventory);
	}

	@ModifyConstant(
		method = "extractBackground",
		constant = @Constant(intValue = 4)
	)
	private int minimapmod$extendScreenMaxScale(int originalMax) {
		return ScalesLogic.getConfiguredMaxScale();
	}

	@Inject(method = "extractBackground", at = @At("TAIL"))
	private void minimapmod$renderScaleCostOverlay(
		GuiGraphicsExtractor guiGraphics,
		int mouseX,
		int mouseY,
		float partialTick,
		CallbackInfo ci
	) {
		CartographyScalesOverlay.render(guiGraphics, this.font, this.menu, this.leftPos, this.topPos, mouseX, mouseY);
	}
}
