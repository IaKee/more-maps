package io.github.iakee.minimapmod.mixin.death;

import io.github.iakee.minimapmod.death.DeathService;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Before {@code fromItem} gives its stack to {@code toItem} (and may disappear), pass the death tracking on. */
@Mixin(ItemEntity.class)
public abstract class ItemEntityMergeMixin {
	@Inject(
		method = "merge(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/world/item/ItemStack;"
			+ "Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/world/item/ItemStack;)V",
		at = @At("HEAD")
	)
	private static void minimapmod$transferDeathTracking(ItemEntity toItem, ItemStack toStack, ItemEntity fromItem,
		ItemStack fromStack, CallbackInfo ci) {
		if (!toItem.level().isClientSide()) {
			DeathService.onItemsMerging(toItem.level().getServer(), toItem, fromItem);
		}
	}
}
