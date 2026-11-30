package io.github.iakee.minimapmod.mixin.scales;

import io.github.iakee.minimapmod.scales.ScalesItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.component.MapPostProcessing;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CartographyTableMenu.class)
public abstract class CartographyTableMenuMixin extends AbstractContainerMenu {
	@Shadow
	@Final
	public Container container;

	@Shadow
	@Final
	private ResultContainer resultContainer;

	@Unique
	private Inventory minimapmod$playerInventory;

	protected CartographyTableMenuMixin(MenuType<?> menuType, int containerId) {
		super(menuType, containerId);
	}

	@Inject(
		method = "<init>(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/inventory/ContainerLevelAccess;)V",
		at = @At("TAIL")
	)
	private void minimapmod$capturePlayerInventory(
		int containerId,
		Inventory playerInventory,
		ContainerLevelAccess access,
		CallbackInfo ci
	) {
		this.minimapmod$playerInventory = playerInventory;
	}

	@Inject(method = "lambda$setupResultSlot$0", at = @At("HEAD"), cancellable = true)
	private void minimapmod$setupExtendedScaleAndCloneResult(
		ItemStack map,
		ItemStack additional,
		ItemStack result,
		Level level,
		BlockPos pos,
		CallbackInfo ci
	) {
		MapItemSavedData savedData = MapItem.getSavedData(map, level);
		if (savedData == null) {
			return;
		}
		if (ScalesItems.isZoomAttemptIngredient(additional)) {
			if (ScalesItems.canZoomInCartography(map, savedData, additional, this.minimapmod$playerInventory)) {
				ItemStack scaledResult = ScalesItems.createZoomPreviewStack(map);
				if (!ItemStack.matches(scaledResult, result)) {
					this.resultContainer.setItem(CartographyTableMenu.RESULT_SLOT, scaledResult);
				}
				this.broadcastChanges();
			} else {
				this.resultContainer.removeItemNoUpdate(CartographyTableMenu.RESULT_SLOT);
				this.broadcastChanges();
			}
			ci.cancel();
			return;
		}
		if (additional.is(Items.MAP)) {
			ItemStack clonedResult = ScalesItems.createClonedMapStack(map, 2);
			if (!ItemStack.matches(clonedResult, result)) {
				this.resultContainer.setItem(CartographyTableMenu.RESULT_SLOT, clonedResult);
			}
			this.broadcastChanges();
			ci.cancel();
			return;
		}
		if (additional.is(Items.GLASS_PANE) && !savedData.locked) {
			ItemStack lockedResult = map.copyWithCount(1);
			lockedResult.set(DataComponents.MAP_POST_PROCESSING, MapPostProcessing.LOCK);
			ScalesItems.stripCloneExcludedComponents(lockedResult);
			if (!ItemStack.matches(lockedResult, result)) {
				this.resultContainer.setItem(CartographyTableMenu.RESULT_SLOT, lockedResult);
			}
			this.broadcastChanges();
			ci.cancel();
		}
	}

	@Redirect(
		method = "quickMoveStack",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/item/ItemStack;is(Ljava/lang/Object;)Z",
			ordinal = 2
		)
	)
	private boolean minimapmod$allowQuickMoveScaleIngredient(ItemStack stack, Object item) {
		return stack.is((Item) item) || ScalesItems.isAnyScaleIngredient(stack);
	}

	@Override
	public void clicked(int slotId, int button, ContainerInput input, Player player) {
		super.clicked(slotId, button, input, player);
		this.slotsChanged(this.container);
	}
}
