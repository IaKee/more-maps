package io.github.iakee.minimapmod.night;

import io.github.iakee.minimapmod.MinimapMod;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.RecipeSerializer;

/** Night map (E9): light index by day, glow ink recipe and the photo of the lights. */
public final class NightModule {
	public static final RecipeSerializer<NightMapRecipe> NIGHT_MAP_RECIPE_SERIALIZER = new RecipeSerializer<>(
		NightMapRecipe.CODEC,
		NightMapRecipe.STREAM_CODEC
	);

	private NightModule() {
	}

	public static void init() {
		Registry.register(
			BuiltInRegistries.RECIPE_SERIALIZER,
			Identifier.fromNamespaceAndPath(MinimapMod.MOD_ID, "night_map"),
			NIGHT_MAP_RECIPE_SERIALIZER
		);
		ServerLifecycleEvents.SERVER_STARTING.register(NightLightService::start);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> NightLightService.stop());
		ServerLifecycleEvents.AFTER_SAVE.register((server, flush, force) -> NightLightService.save());
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> NightLightService.onChunkLoad(level, chunk));
	}
}
