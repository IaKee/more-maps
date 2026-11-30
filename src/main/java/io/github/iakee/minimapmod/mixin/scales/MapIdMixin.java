package io.github.iakee.minimapmod.mixin.scales;

import io.github.iakee.minimapmod.scales.ScalesLogic;
import net.minecraft.world.level.saveddata.maps.MapId;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(MapId.class)
public abstract class MapIdMixin {
	@ModifyConstant(
		method = "addToTooltip",
		constant = @Constant(intValue = 4)
	)
	private int minimapmod$extendTooltipMaxScale(int originalMax) {
		return ScalesLogic.getConfiguredMaxScale();
	}
}
