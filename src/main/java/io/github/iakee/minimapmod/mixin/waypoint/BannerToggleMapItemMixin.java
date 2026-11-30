package io.github.iakee.minimapmod.mixin.waypoint;

import io.github.iakee.minimapmod.waypoint.BannerWaypointService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps the persisted banner index in sync with the vanilla "click the banner with the map" interaction,
 * which keeps working unchanged.
 */
@Mixin(MapItem.class)
public abstract class BannerToggleMapItemMixin {
	@Inject(method = "useOn", at = @At("RETURN"))
	private void minimapmod$afterBannerToggle(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
		if (!(context.getLevel() instanceof ServerLevel level)) {
			return;
		}
		BlockPos pos = context.getClickedPos();
		if (!level.getBlockState(pos).is(BlockTags.BANNERS)) {
			return;
		}
		BannerWaypointService.syncIndexForStack(level, pos.immutable(), context.getItemInHand());
	}
}
