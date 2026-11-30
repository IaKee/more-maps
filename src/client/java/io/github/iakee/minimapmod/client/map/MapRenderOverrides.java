package io.github.iakee.minimapmod.client.map;

import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.api.ModComponents.NightMap;
import io.github.iakee.minimapmod.client.death.DeathMarkerDecorations;
import io.github.iakee.minimapmod.client.night.NightMapTextures;
import io.github.iakee.minimapmod.client.scales.HiResClientStore;
import io.github.iakee.minimapmod.night.NightLogic;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * Runs after {@code MapRenderer.extractRenderState} and adjusts what vanilla prepared: the texture of
 * high-resolution and night maps, and the death markers. Every map render path (hand, item frame, cartography
 * table, HUD) goes through it; the renderers draw a 128-unit quad with UV 0..1, so a bigger texture just works.
 */
public final class MapRenderOverrides {
	private MapRenderOverrides() {
	}

	public static void apply(MapId id, MapItemSavedData data, MapRenderState state) {
		ItemStack stack = MapStackContext.get();
		HiResClientStore.Entry hiRes = HiResClientStore.get(id);
		NightMap night = stack.isEmpty() ? null : stack.get(ModComponents.NIGHT);
		Identifier texture = null;
		if (night != null && night.day() != NightLogic.PENDING_DAY) {
			texture = hiRes != null
				? NightMapTextures.texture(id, hiRes.colors(), hiRes.resolution(), hiRes.version(), night)
				: NightMapTextures.texture(id, data.colors, 128, NightMapTextures.version(id), night);
		} else if (hiRes != null) {
			texture = HiResClientStore.texture(id, hiRes);
		}
		if (texture != null) {
			state.texture = texture;
		}
		DeathMarkerDecorations.add(stack, data, state);
	}

	public static void clear() {
		NightMapTextures.clear();
		HiResClientStore.clear();
		MapDataVersions.clear();
	}
}
