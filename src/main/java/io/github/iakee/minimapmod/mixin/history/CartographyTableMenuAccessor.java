package io.github.iakee.minimapmod.mixin.history;

import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Position of the cartography table, so the historical map screen stays tied to the same block. */
@Mixin(CartographyTableMenu.class)
public interface CartographyTableMenuAccessor {
	@Accessor("access")
	ContainerLevelAccess minimapmod$getHistoryAccess();
}
