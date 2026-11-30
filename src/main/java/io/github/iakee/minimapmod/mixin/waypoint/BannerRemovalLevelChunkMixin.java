package io.github.iakee.minimapmod.mixin.waypoint;

import io.github.iakee.minimapmod.waypoint.BannerWaypointService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Catches every way a banner block can disappear (player, explosion, piston, commands, fluids...), because
 * all of them end up replacing the block state in the chunk.
 */
@Mixin(LevelChunk.class)
public abstract class BannerRemovalLevelChunkMixin {
	@Inject(method = "setBlockState", at = @At("RETURN"))
	private void minimapmod$onBannerRemoved(
		BlockPos pos,
		BlockState state,
		int flags,
		CallbackInfoReturnable<BlockState> cir
	) {
		BlockState previous = cir.getReturnValue();
		if (previous == null || !(previous.getBlock() instanceof AbstractBannerBlock)) {
			return;
		}
		if (state.getBlock() == previous.getBlock()) {
			return;
		}
		if (((LevelChunk) (Object) this).getLevel() instanceof ServerLevel level) {
			BannerWaypointService.onBannerRemoved(level, pos.immutable());
		}
	}
}
