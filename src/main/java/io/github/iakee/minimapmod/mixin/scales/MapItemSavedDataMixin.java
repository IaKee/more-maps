package io.github.iakee.minimapmod.mixin.scales;

import io.github.iakee.minimapmod.scales.ScalesLogic;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(MapItemSavedData.class)
public abstract class MapItemSavedDataMixin {
	@ModifyConstant(
		method = "<init>(Lnet/minecraft/resources/ResourceKey;IIBLjava/nio/ByteBuffer;ZZZLjava/util/List;Ljava/util/List;)V",
		constant = @Constant(intValue = 4)
	)
	private static int minimapmod$extendCodecMaxScale(int originalMax) {
		return Math.max(originalMax, ScalesLogic.getMaxAllowedSavedScale());
	}

	@ModifyConstant(
		method = "scaled",
		constant = @Constant(intValue = 4)
	)
	private int minimapmod$extendScaledMaxScale(int originalMax) {
		return ScalesLogic.getConfiguredMaxScale();
	}
}
