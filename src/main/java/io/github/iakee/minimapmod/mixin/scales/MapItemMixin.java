package io.github.iakee.minimapmod.mixin.scales;

import io.github.iakee.minimapmod.scales.ScalesItems;
import io.github.iakee.minimapmod.scales.ScalesLogic;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MapItem.class)
public abstract class MapItemMixin {
	@ModifyVariable(
		method = "update",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/saveddata/maps/MapItemSavedData;getHoldingPlayer(Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/level/saveddata/maps/MapItemSavedData$HoldingPlayer;"
		),
		ordinal = 5
	)
	private int minimapmod$ensureMinimumUpdateRadius(int radius) {
		return Math.max(ScalesLogic.MIN_UPDATE_RADIUS_PIXELS, radius);
	}

	@Inject(method = "lockMap", at = @At("TAIL"))
	private static void minimapmod$stripInkStateOnLock(ItemStack stack, ServerLevel level, CallbackInfo ci) {
		ScalesItems.stripCloneExcludedComponents(stack);
	}
}
