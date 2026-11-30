package io.github.iakee.minimapmod.mixin.death;

import io.github.iakee.minimapmod.death.DeathService;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** E10.1/E10.2: writes the death location before the items fall and tracks the item entities they become. */
@Mixin(Player.class)
public abstract class PlayerDeathDropMixin {
	@Inject(method = "dropEquipment", at = @At("HEAD"))
	private void minimapmod$beforeDeathDrops(ServerLevel level, CallbackInfo ci) {
		if ((Object) this instanceof ServerPlayer player) {
			DeathService.beforeDeathDrops(player, level);
		}
	}

	@Inject(method = "dropEquipment", at = @At("RETURN"))
	private void minimapmod$afterDeathDrops(ServerLevel level, CallbackInfo ci) {
		if ((Object) this instanceof ServerPlayer player) {
			DeathService.afterDeathDrops(player, level);
		}
	}
}
