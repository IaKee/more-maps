package io.github.iakee.minimapmod.mixin.death;

import io.github.iakee.minimapmod.death.DeathService;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityDropMixin {
	@Inject(method = "createItemStackToDrop", at = @At("RETURN"))
	private void minimapmod$trackDeathItem(ItemStack stack, boolean randomly, boolean thrownFromHand,
		CallbackInfoReturnable<ItemEntity> cir) {
		DeathService.onDeathItemCreated((LivingEntity) (Object) this, cir.getReturnValue());
	}
}
