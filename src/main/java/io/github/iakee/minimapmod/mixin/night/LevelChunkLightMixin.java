package io.github.iakee.minimapmod.mixin.night;

import io.github.iakee.minimapmod.night.NightLightService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Every light placed, broken, lit or put out ends up replacing a block state in a chunk (E9.3). */
@Mixin(LevelChunk.class)
public abstract class LevelChunkLightMixin {
	@Inject(method = "setBlockState", at = @At("RETURN"))
	private void minimapmod$trackLight(BlockPos pos, BlockState state, int flags,
		CallbackInfoReturnable<BlockState> cir) {
		BlockState previous = cir.getReturnValue();
		if (previous == null || previous == state) {
			return;
		}
		if (previous.getLightEmission() == 0 && state.getLightEmission() == 0) {
			return;
		}
		if (((LevelChunk) (Object) this).getLevel() instanceof ServerLevel level) {
			NightLightService.onBlockChanged(level, pos, previous, state);
		}
	}
}
