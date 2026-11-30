package io.github.iakee.minimapmod.mixin.ink;

import io.github.iakee.minimapmod.ink.InkDrawingService;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MapItem.class)
public abstract class MapItemMixin {
	@Inject(method = "inventoryTick", at = @At("HEAD"), cancellable = true)
	private void minimapmod$drawWithInk(
		ItemStack stack,
		ServerLevel level,
		Entity entity,
		EquipmentSlot slot,
		CallbackInfo callback
	) {
		callback.cancel();
		MapItemSavedData data = MapItem.getSavedData(stack, level);
		if (data == null) {
			return;
		}
		if (entity instanceof Player player) {
			data.tickCarriedBy(player, stack, null);
		}
		if (!data.locked && entity instanceof ServerPlayer player) {
			InkDrawingService.tick((MapItem) (Object) this, stack, level, player, data);
		}
	}
}
