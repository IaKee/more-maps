package io.github.iakee.minimapmod.ink;

import io.github.iakee.minimapmod.MinimapMod;
import io.github.iakee.minimapmod.api.MapEvents;
import io.github.iakee.minimapmod.api.MapStateQuery;
import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.api.ModComponents.InkState;
import io.github.iakee.minimapmod.api.ModComponents.MapMode;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

public final class InkModule {
	public static final RecipeSerializer<InkMapRecipe> INK_MAP_RECIPE_SERIALIZER = new RecipeSerializer<>(
		InkMapRecipe.CODEC,
		InkMapRecipe.STREAM_CODEC
	);

	private InkModule() {
	}

	public static void init() {
		Registry.register(
			BuiltInRegistries.RECIPE_SERIALIZER,
			Identifier.fromNamespaceAndPath(MinimapMod.MOD_ID, "ink_map"),
			INK_MAP_RECIPE_SERIALIZER
		);
		UseItemCallback.EVENT.register((player, level, hand) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (!player.isSecondaryUseActive() || !MapStateQuery.isDrawing(stack)) {
				return InteractionResult.PASS;
			}
			if (level.isClientSide()) {
				return InteractionResult.SUCCESS;
			}

			stack.set(ModComponents.INK_STATE, new InkState(false, 0, MapMode.FINALIZED));
			MapItemSavedData data = MapItem.getSavedData(stack, level);
			if (data != null && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
				MapEvents.MAP_FINALIZED.invoker().onMapFinalized(serverPlayer, stack, data);
			}
			player.sendOverlayMessage(Component.translatable("minimapmod.ink.finalized"));
			player.playSound(SoundEvents.BOOK_PAGE_TURN, 1.0F, 1.0F);
			return InteractionResult.SUCCESS_SERVER;
		});
	}
}
