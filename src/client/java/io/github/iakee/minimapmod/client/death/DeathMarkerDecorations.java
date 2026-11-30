package io.github.iakee.minimapmod.client.death;

import io.github.iakee.minimapmod.MinimapMod;
import io.github.iakee.minimapmod.api.MapStateQuery;
import io.github.iakee.minimapmod.api.ModComponents.DeathMarker;
import io.github.iakee.minimapmod.client.mixin.death.MapRendererSpritesAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * D41/D43: the death markers of a map item are drawn by the mod with its own skull sprite, on top of the vanilla
 * decorations, never as a vanilla decoration (E10.7).
 */
public final class DeathMarkerDecorations {
	/** Sprite {@code assets/minimapmod/textures/map/decorations/death.png} in the map decorations atlas. */
	public static final Identifier SPRITE = Identifier.fromNamespaceAndPath(MinimapMod.MOD_ID, "death");

	private DeathMarkerDecorations() {
	}

	public static void add(ItemStack stack, MapItemSavedData data, MapRenderState state) {
		if (stack.isEmpty()) {
			return;
		}
		String dimension = data.dimension.identifier().toString();
		for (DeathMarker marker : MapStateQuery.deathMarkers(stack)) {
			if (!dimension.equals(marker.dimension())) {
				continue;
			}
			float mapX = (marker.x() + 0.5F - data.centerX) / (1 << data.scale);
			float mapZ = (marker.z() + 0.5F - data.centerZ) / (1 << data.scale);
			if (mapX < -64.0F || mapX >= 64.0F || mapZ < -64.0F || mapZ >= 64.0F) {
				continue;
			}
			MapRenderState.MapDecorationRenderState decoration = new MapRenderState.MapDecorationRenderState();
			decoration.atlasSprite = ((MapRendererSpritesAccessor) Minecraft.getInstance().getMapRenderer())
				.minimapmod$getDecorationSprites().getSprite(SPRITE);
			decoration.x = (byte) Math.clamp(Math.round(mapX * 2.0F), -128, 127);
			decoration.y = (byte) Math.clamp(Math.round(mapZ * 2.0F), -128, 127);
			decoration.rot = 0;
			decoration.name = Component.translatable("minimapmod.death.marker_name", marker.ownerName());
			decoration.renderOnFrame = true;
			state.decorations.add(decoration);
		}
	}
}
