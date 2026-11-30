package io.github.iakee.minimapmod.mixin.waypoint;

import io.github.iakee.minimapmod.waypoint.BannerWaypointService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.AbstractBannerBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Detects a player placing any banner (standing or wall, named or not).
 */
@Mixin(BlockItem.class)
public abstract class BannerPlaceBlockItemMixin {
	@Inject(method = "place", at = @At("RETURN"))
	private void minimapmod$onBannerPlaced(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> cir) {
		InteractionResult result = cir.getReturnValue();
		if (result == null || !result.consumesAction()) {
			return;
		}
		if (!(((BlockItem) (Object) this).getBlock() instanceof AbstractBannerBlock)) {
			return;
		}
		if (!(context.getLevel() instanceof ServerLevel level)) {
			return;
		}
		Player player = context.getPlayer();
		if (player == null) {
			return;
		}
		BlockPos pos = context.getClickedPos().immutable();
		if (!(level.getBlockState(pos).getBlock() instanceof AbstractBannerBlock)) {
			return;
		}
		BannerWaypointService.onBannerPlaced(level, pos, player);
	}
}
