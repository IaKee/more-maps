package io.github.iakee.minimapmod.client.map;

import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.api.ModComponents.NightMap;
import io.github.iakee.minimapmod.client.death.DeathMarkerDecorations;
import io.github.iakee.minimapmod.client.night.NightMapTextures;
import io.github.iakee.minimapmod.night.NightLogic;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * Runs after {@code MapRenderer.extractRenderState} and adjusts what vanilla prepared (texture of night maps).
 * Every map render path (hand, item frame, cartography table, HUD) goes through it.
 */
public final class MapRenderOverrides {
	private MapRenderOverrides() {
	}

	public static void apply(MapId id, MapItemSavedData data, MapRenderState state) {
		ItemStack stack = MapStackContext.get();
		NightMap night = stack.isEmpty() ? null : stack.get(ModComponents.NIGHT);
		if (night != null && night.day() != NightLogic.PENDING_DAY) {
			Identifier texture = NightMapTextures.texture(id, data.colors, 128, NightMapTextures.version(id), night);
			if (texture != null) {
				state.texture = texture;
			}
		}
		DeathMarkerDecorations.add(stack, data, state);
	}

	public static void clear() {
		NightMapTextures.clear();
		MapDataVersions.clear();
	}
}
