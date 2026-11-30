package io.github.iakee.minimapmod.client.mixin.ink;

import io.github.iakee.minimapmod.client.ink.InkItemDisplay;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
	@Inject(method = "isBarVisible", at = @At("HEAD"), cancellable = true)
	private void minimapmod$showInkBar(CallbackInfoReturnable<Boolean> callback) {
		if (InkItemDisplay.hasInkBar((ItemStack) (Object) this)) {
			callback.setReturnValue(true);
		}
	}

	@Inject(method = "getBarWidth", at = @At("HEAD"), cancellable = true)
	private void minimapmod$inkBarWidth(CallbackInfoReturnable<Integer> callback) {
		ItemStack stack = (ItemStack) (Object) this;
		if (InkItemDisplay.hasInkBar(stack)) {
			callback.setReturnValue(InkItemDisplay.barWidth(stack));
		}
	}

	@Inject(method = "getBarColor", at = @At("HEAD"), cancellable = true)
	private void minimapmod$inkBarColor(CallbackInfoReturnable<Integer> callback) {
		if (InkItemDisplay.hasInkBar((ItemStack) (Object) this)) {
			callback.setReturnValue(InkItemDisplay.barColor());
		}
	}

	@Inject(method = "getTooltipLines", at = @At("RETURN"), cancellable = true)
	private void minimapmod$appendInkTooltip(
		Item.TooltipContext context,
		Player player,
		TooltipFlag flag,
		CallbackInfoReturnable<List<Component>> callback
	) {
		List<Component> lines = new ArrayList<>(callback.getReturnValue());
		InkItemDisplay.appendTooltip((ItemStack) (Object) this, lines);
		callback.setReturnValue(lines);
	}
}
