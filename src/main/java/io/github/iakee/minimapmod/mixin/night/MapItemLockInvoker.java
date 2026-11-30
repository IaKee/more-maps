package io.github.iakee.minimapmod.mixin.night;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MapItem.class)
public interface MapItemLockInvoker {
	@Invoker("lockMap")
	static void minimapmod$lockMap(ItemStack map, ServerLevel level) {
		throw new AssertionError();
	}
}
