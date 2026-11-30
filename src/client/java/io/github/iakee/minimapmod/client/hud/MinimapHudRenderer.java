package io.github.iakee.minimapmod.client.hud;

import io.github.iakee.minimapmod.client.death.DeathMarkerDecorations;
import io.github.iakee.minimapmod.hud.HudEdgeMarkers;
import io.github.iakee.minimapmod.api.ModConfig;
import io.github.iakee.minimapmod.hud.HudCorner;
import io.github.iakee.minimapmod.hud.HudMapCandidate;
import io.github.iakee.minimapmod.hud.HudMapSelection;
import io.github.iakee.minimapmod.hud.HudMapSelector;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

public final class MinimapHudRenderer implements HudElement {
	private static final int SCREEN_MARGIN = 8;
	private static final int MIN_HUD_SIZE = 48;
	private static final int MAX_HUD_SIZE = 320;
	private static final int FOOTER_LINE_HEIGHT = 11;
	private static final int CIRCLE_STRIP_STEP = 2;

	private final HudState hudState;
	private final MapRenderState fullMapRenderState = new MapRenderState();
	private final MapRenderState stripMapRenderState = new MapRenderState();

	public MinimapHudRenderer(HudState hudState) {
		this.hudState = hudState;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft minecraft = Minecraft.getInstance();
		if (!shouldRenderHud(minecraft)) {
			return;
		}

		LocalPlayer player = minecraft.player;
		ClientLevel level = minecraft.level;
		Optional<HudMapSelection> selectionOpt = HudInventoryScanner.findBestMap(player, level);
		if (selectionOpt.isEmpty()) {
			return;
		}

		HudMapSelection selection = selectionOpt.get();
		HudMapCandidate candidate = selection.candidate();
		MapId mapId = new MapId(candidate.mapId());
		MapItemSavedData mapData = MapItem.getSavedData(mapId, level);
		if (mapData == null) {
			return;
		}

		HudTextures.ensureRegistered(minecraft);

		ModConfig.Hud hudConfig = ModConfig.get().hud();
		HudCorner corner = HudCorner.fromConfig(hudConfig.corner());
		int mapSize = Math.clamp(hudConfig.size(), MIN_HUD_SIZE, MAX_HUD_SIZE);
		float opacity = (float) Math.clamp(hudConfig.opacity(), 0.1, 1.0);
		boolean rotate = hudConfig.rotate();
		boolean circle = hudConfig.circle();

		List<Component> footerLines = buildFooterLines(selection, hudConfig, player, level);
		int footerHeight = footerLines.isEmpty() ? 0 : 4 + footerLines.size() * FOOTER_LINE_HEIGHT;
		int totalHeight = mapSize + footerHeight;

		int mapX = corner.computeX(graphics.guiWidth(), mapSize, SCREEN_MARGIN);
		int mapY = corner.computeY(graphics.guiHeight(), totalHeight, SCREEN_MARGIN);

		io.github.iakee.minimapmod.client.map.MapStackContext.set(player.getInventory().getItem(candidate.slotIndex()));
		try {
			minecraft.getMapRenderer().extractRenderState(mapId, mapData, this.fullMapRenderState);
		} finally {
			io.github.iakee.minimapmod.client.map.MapStackContext.clear();
		}
		if (candidate.historical()) {
			this.fullMapRenderState.decorations.clear();
		}

		float partialTick = deltaTracker.getGameTimeDeltaPartialTick(false);
		float playerYaw = player.getViewYRot(partialTick);
		float zoom = this.hudState.getZoom();

		renderMapViewport(
			graphics,
			minecraft,
			selection,
			mapX,
			mapY,
			mapSize,
			opacity,
			rotate,
			circle,
			playerYaw,
			zoom
		);

		renderFrameAndIndicators(
			graphics,
			minecraft.font,
			selection,
			mapX,
			mapY,
			mapSize,
			opacity,
			rotate,
			circle,
			playerYaw
		);

		renderEdgeMarkers(graphics, selection, mapX, mapY, mapSize, opacity, rotate, circle, playerYaw, zoom);

		renderFooter(graphics, minecraft.font, footerLines, mapX, mapY + mapSize + 4, mapSize, opacity, candidate.historical());
	}

	/** E4.5/E10.8: banners and death markers outside the visible part are pinned to the border with a pointer. */
	private void renderEdgeMarkers(
		GuiGraphicsExtractor graphics,
		HudMapSelection selection,
		int mapX,
		int mapY,
		int mapSize,
		float opacity,
		boolean rotate,
		boolean circle,
		float playerYaw,
		float zoom
	) {
		if (this.fullMapRenderState.decorations.isEmpty()) {
			return;
		}
		float centerX = mapX + mapSize * 0.5F;
		float centerY = mapY + mapSize * 0.5F;
		float mapScale = (mapSize / (float) HudMapCandidate.MAP_PIXEL_SIZE) * zoom;
		float rotation = rotate ? (float) Math.toRadians(HudMapSelector.mapRotationDegrees(playerYaw, true)) : 0.0F;
		float cos = (float) Math.cos(rotation);
		float sin = (float) Math.sin(rotation);
		float focusX = (float) selection.focusMapPixelX();
		float focusZ = (float) selection.focusMapPixelZ();
		int tint = ARGB.white(opacity);
		int pointer = ARGB.color(Mth.clamp(Math.round(opacity * 255.0F), 25, 255), 0x20, 0x20, 0x20);
		for (MapRenderState.MapDecorationRenderState decoration : this.fullMapRenderState.decorations) {
			if (decoration.atlasSprite == null || !isEdgeMarker(decoration)) {
				continue;
			}
			float px = (decoration.x / 2.0F + 64.0F - focusX) * mapScale;
			float pz = (decoration.y / 2.0F + 64.0F - focusZ) * mapScale;
			float dx = px * cos - pz * sin;
			float dy = px * sin + pz * cos;
			HudEdgeMarkers.Edge edge = HudEdgeMarkers.edge(dx, dy, mapSize * 0.5F, circle, circle ? 5.0F : 2.0F, 7.0F);
			if (edge == null) {
				continue;
			}
			graphics.pose().pushMatrix();
			graphics.pose().translate(centerX + edge.x(), centerY + edge.y());
			graphics.pose().pushMatrix();
			graphics.pose().rotate(edge.angle());
			graphics.fill(4, -2, 5, 3, pointer);
			graphics.fill(5, -1, 6, 2, pointer);
			graphics.fill(6, 0, 7, 1, pointer);
			graphics.pose().popMatrix();
			graphics.pose().scale(3.0F, 3.0F);
			graphics.blitSprite(RenderPipelines.GUI_TEXTURED, decoration.atlasSprite, -1, -1, 2, 2, tint);
			graphics.pose().popMatrix();
		}
	}

	private static boolean isEdgeMarker(MapRenderState.MapDecorationRenderState decoration) {
		Identifier sprite = decoration.atlasSprite.contents().name();
		return sprite.getPath().startsWith("banner_") || sprite.equals(DeathMarkerDecorations.SPRITE);
	}

	private boolean shouldRenderHud(Minecraft minecraft) {
		if (minecraft == null || !this.hudState.isVisible()) {
			return false;
		}
		if (minecraft.player == null || minecraft.level == null) {
			return false;
		}
		if (minecraft.gui.hud.isHidden()) {
			return false;
		}
		if (minecraft.getDebugOverlay().showDebugScreen()) {
			return false;
		}
		Screen currentScreen = minecraft.gui.screen();
		return currentScreen == null || currentScreen instanceof ChatScreen;
	}

	private void renderMapViewport(
		GuiGraphicsExtractor graphics,
		Minecraft minecraft,
		HudMapSelection selection,
		int mapX,
		int mapY,
		int mapSize,
		float opacity,
		boolean rotate,
		boolean circle,
		float playerYaw,
		float zoom
	) {
		HudMapCandidate candidate = selection.candidate();
		int alphaInt = Mth.clamp(Math.round(opacity * 255.0F), 25, 255);
		int canvasColor = candidate.historical()
			? ARGB.color(alphaInt, 0xDF, 0xC7, 0x9C)
			: ARGB.color(alphaInt, 0xF2, 0xE8, 0xD5);
		int mapTintColor = candidate.historical()
			? ARGB.color(alphaInt, 0xEC, 0xD5, 0xAF)
			: ARGB.white(opacity);
		boolean canUseDirectVanillaCall = opacity >= 0.999F && !candidate.historical();

		float centerX = mapX + mapSize * 0.5F;
		float centerY = mapY + mapSize * 0.5F;
		float mapScale = (mapSize / (float) HudMapCandidate.MAP_PIXEL_SIZE) * zoom;
		float mapRotationRad = (float) Math.toRadians(HudMapSelector.mapRotationDegrees(playerYaw, rotate));
		float focusX = (float) selection.focusMapPixelX();
		float focusZ = (float) selection.focusMapPixelZ();

		if (!circle) {
			graphics.fill(mapX, mapY, mapX + mapSize, mapY + mapSize, canvasColor);
			graphics.enableScissor(mapX, mapY, mapX + mapSize, mapY + mapSize);
			graphics.pose().pushMatrix();
			applyMapTransform(graphics, centerX, centerY, mapRotationRad, mapScale, focusX, focusZ, rotate);
			drawMapRenderState(graphics, minecraft, this.fullMapRenderState, mapTintColor, canUseDirectVanillaCall, true);
			graphics.pose().popMatrix();
			graphics.disableScissor();
			return;
		}

		float radius = mapSize * 0.5F - 2.0F;
		this.stripMapRenderState.texture = this.fullMapRenderState.texture;
		this.stripMapRenderState.decorations.clear();

		for (int stripY = mapY; stripY < mapY + mapSize; stripY += CIRCLE_STRIP_STEP) {
			int stripEndY = Math.min(mapY + mapSize, stripY + CIRCLE_STRIP_STEP);
			float dy = ((stripY + stripEndY) * 0.5F) - centerY;
			float chordSq = radius * radius - dy * dy;
			if (chordSq <= 1.0F) {
				continue;
			}
			int halfChord = (int) Math.round(Math.sqrt(chordSq));
			int x1 = Math.max(mapX, Math.round(centerX) - halfChord);
			int x2 = Math.min(mapX + mapSize, Math.round(centerX) + halfChord);
			if (x2 <= x1) {
				continue;
			}

			graphics.enableScissor(x1, stripY, x2, stripEndY);
			graphics.fill(x1, stripY, x2, stripEndY, canvasColor);
			graphics.pose().pushMatrix();
			applyMapTransform(graphics, centerX, centerY, mapRotationRad, mapScale, focusX, focusZ, rotate);
			if (canUseDirectVanillaCall) {
				graphics.map(this.stripMapRenderState);
			} else if (this.stripMapRenderState.texture != null) {
				graphics.blit(
					RenderPipelines.GUI_TEXTURED,
					this.stripMapRenderState.texture,
					0,
					0,
					0.0F,
					0.0F,
					HudMapCandidate.MAP_PIXEL_SIZE,
					HudMapCandidate.MAP_PIXEL_SIZE,
					HudMapCandidate.MAP_PIXEL_SIZE,
					HudMapCandidate.MAP_PIXEL_SIZE,
					mapTintColor
				);
			}
			graphics.pose().popMatrix();
			graphics.disableScissor();
		}

		if (!this.fullMapRenderState.decorations.isEmpty()) {
			graphics.enableScissor(mapX, mapY, mapX + mapSize, mapY + mapSize);
			graphics.pose().pushMatrix();
			applyMapTransform(graphics, centerX, centerY, mapRotationRad, mapScale, focusX, focusZ, rotate);
			drawCircularDecorations(
				graphics,
				minecraft,
				this.fullMapRenderState,
				mapTintColor,
				focusX,
				focusZ,
				mapScale,
				radius - 3.0F
			);
			graphics.pose().popMatrix();
			graphics.disableScissor();
		}
	}

	private static void applyMapTransform(
		GuiGraphicsExtractor graphics,
		float centerX,
		float centerY,
		float mapRotationRad,
		float mapScale,
		float focusX,
		float focusZ,
		boolean rotate
	) {
		graphics.pose().translate(centerX, centerY);
		if (rotate) {
			graphics.pose().rotate(mapRotationRad);
		}
		graphics.pose().scale(mapScale, mapScale);
		graphics.pose().translate(-focusX, -focusZ);
	}

	private static void drawMapRenderState(
		GuiGraphicsExtractor graphics,
		Minecraft minecraft,
		MapRenderState state,
		int tintColor,
		boolean useDirectVanillaCall,
		boolean includeTexture
	) {
		if (useDirectVanillaCall && includeTexture) {
			graphics.map(state);
			return;
		}
		if (includeTexture && state.texture != null) {
			graphics.blit(
				RenderPipelines.GUI_TEXTURED,
				state.texture,
				0,
				0,
				0.0F,
				0.0F,
				HudMapCandidate.MAP_PIXEL_SIZE,
				HudMapCandidate.MAP_PIXEL_SIZE,
				HudMapCandidate.MAP_PIXEL_SIZE,
				HudMapCandidate.MAP_PIXEL_SIZE,
				tintColor
			);
		}
		for (MapRenderState.MapDecorationRenderState decoration : state.decorations) {
			if (!decoration.renderOnFrame) {
				continue;
			}
			drawSingleDecoration(graphics, minecraft, decoration, tintColor);
		}
	}

	private static void drawCircularDecorations(
		GuiGraphicsExtractor graphics,
		Minecraft minecraft,
		MapRenderState state,
		int tintColor,
		float focusX,
		float focusZ,
		float mapScale,
		float maxScreenRadius
	) {
		float maxRadiusSq = maxScreenRadius * maxScreenRadius;
		for (MapRenderState.MapDecorationRenderState decoration : state.decorations) {
			if (!decoration.renderOnFrame) {
				continue;
			}
			float decMapX = decoration.x / 2.0F + 64.0F;
			float decMapZ = decoration.y / 2.0F + 64.0F;
			float dx = (decMapX - focusX) * mapScale;
			float dz = (decMapZ - focusZ) * mapScale;
			if (dx * dx + dz * dz > maxRadiusSq) {
				continue;
			}
			drawSingleDecoration(graphics, minecraft, decoration, tintColor);
		}
	}

	private static void drawSingleDecoration(
		GuiGraphicsExtractor graphics,
		Minecraft minecraft,
		MapRenderState.MapDecorationRenderState decoration,
		int tintColor
	) {
		TextureAtlasSprite sprite = decoration.atlasSprite;
		if (sprite != null) {
			graphics.pose().pushMatrix();
			graphics.pose().translate(decoration.x / 2.0F + 64.0F, decoration.y / 2.0F + 64.0F);
			graphics.pose().rotate((float) Math.toRadians(decoration.rot * 360.0F / 16.0F));
			graphics.pose().scale(4.0F, 4.0F);
			graphics.pose().translate(-0.125F, 0.125F);
			graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, -1, -1, 1, 1, tintColor);
			graphics.pose().popMatrix();
		}

		if (decoration.name != null) {
			Font font = minecraft.font;
			float textWidth = font.width(decoration.name);
			float scale = Mth.clamp(25.0F / textWidth, 0.0F, 6.0F / 9.0F);
			graphics.pose().pushMatrix();
			graphics.pose().translate(
				decoration.x / 2.0F + 64.0F - textWidth * scale / 2.0F,
				decoration.y / 2.0F + 64.0F + 4.0F
			);
			graphics.pose().scale(scale, scale);
			graphics.text(font, decoration.name, 0, 0, tintColor, false);
			graphics.pose().popMatrix();
		}
	}

	private void renderFrameAndIndicators(
		GuiGraphicsExtractor graphics,
		Font font,
		HudMapSelection selection,
		int mapX,
		int mapY,
		int mapSize,
		float opacity,
		boolean rotate,
		boolean circle,
		float playerYaw
	) {
		HudMapCandidate candidate = selection.candidate();
		int whiteTint = ARGB.white(opacity);
		Identifier frameId;
		if (circle) {
			frameId = candidate.historical() ? HudTextures.FRAME_CIRCLE_SEPIA : HudTextures.FRAME_CIRCLE;
		} else {
			frameId = candidate.historical() ? HudTextures.FRAME_SEPIA : HudTextures.FRAME_SQUARE;
		}

		graphics.blit(
			RenderPipelines.GUI_TEXTURED,
			frameId,
			mapX,
			mapY,
			0.0F,
			0.0F,
			mapSize,
			mapSize,
			128,
			128,
			whiteTint
		);

		float centerX = mapX + mapSize * 0.5F;
		float centerY = mapY + mapSize * 0.5F;

		// Player arrow at the center when the map covers the player's position
		if (selection.coversPlayer()) {
			float arrowDeg = HudMapSelector.playerArrowAngleDegrees(playerYaw, rotate);
			graphics.pose().pushMatrix();
			graphics.pose().translate(centerX, centerY);
			graphics.pose().rotate((float) Math.toRadians(arrowDeg));
			graphics.blit(
				RenderPipelines.GUI_TEXTURED,
				HudTextures.PLAYER_ARROW,
				-6,
				-6,
				0.0F,
				0.0F,
				12,
				12,
				16,
				16,
				whiteTint
			);
			graphics.pose().popMatrix();
		} else {
			// Out of bounds: arrow on the border pointing toward the nearest map
			float borderAngleDeg = selection.borderArrowAngleDegrees(playerYaw, rotate);
			BorderPoint targetPoint = computeBorderPoint(centerX, centerY, mapSize * 0.5F - 6.0F, borderAngleDeg, circle);
			graphics.pose().pushMatrix();
			graphics.pose().translate(targetPoint.x(), targetPoint.y());
			graphics.pose().rotate((float) Math.toRadians(borderAngleDeg));
			graphics.blit(
				RenderPipelines.GUI_TEXTURED,
				HudTextures.TARGET_ARROW,
				-7,
				-7,
				0.0F,
				0.0F,
				14,
				14,
				16,
				16,
				whiteTint
			);
			graphics.pose().popMatrix();
		}

		// North indicator on the border
		float northAngleDeg = HudMapSelector.northIndicatorAngleDegrees(playerYaw, rotate);
		BorderPoint northPoint = computeBorderPoint(centerX, centerY, mapSize * 0.5F - 2.0F, northAngleDeg, circle);
		Component northText = Component.translatable("minimapmod.hud.north");
		int northWidth = font.width(northText);
		int badgeX = Math.round(northPoint.x()) - (northWidth / 2) - 2;
		int badgeY = Math.round(northPoint.y()) - 5;
		int alphaInt = Mth.clamp(Math.round(opacity * 255.0F), 25, 255);
		int badgeBg = candidate.historical()
			? ARGB.color(alphaInt, 0x3A, 0x26, 0x14)
			: ARGB.color(alphaInt, 0x1A, 0x1D, 0x24);
		int badgeBorder = candidate.historical()
			? ARGB.color(alphaInt, 0xC8, 0x9B, 0x62)
			: ARGB.color(alphaInt, 0xD4, 0xB1, 0x6A);
		graphics.fill(badgeX - 1, badgeY - 1, badgeX + northWidth + 5, badgeY + 11, badgeBorder);
		graphics.fill(badgeX, badgeY, badgeX + northWidth + 4, badgeY + 10, badgeBg);
		graphics.text(
			font,
			northText,
			badgeX + 2,
			badgeY + 1,
			ARGB.color(alphaInt, 0xFF, 0xDF, 0x7A),
			true
		);

		// Small quill icon when the displayed map is in DRAWING state
		if (candidate.drawing()) {
			int quillX = circle ? Math.round(centerX - mapSize * 0.34F) - 7 : mapX + 5;
			int quillY = circle ? Math.round(centerY - mapSize * 0.34F) - 7 : mapY + 5;
			graphics.fill(quillX - 1, quillY - 1, quillX + 13, quillY + 13, badgeBg);
			graphics.blit(
				RenderPipelines.GUI_TEXTURED,
				HudTextures.QUILL_ICON,
				quillX,
				quillY,
				0.0F,
				0.0F,
				12,
				12,
				16,
				16,
				whiteTint
			);
		}
	}

	private static List<Component> buildFooterLines(
		HudMapSelection selection,
		ModConfig.Hud hudConfig,
		LocalPlayer player,
		ClientLevel level
	) {
		List<Component> lines = new ArrayList<>(4);
		HudMapCandidate candidate = selection.candidate();

		if (candidate.historical()) {
			lines.add(Component.translatable("minimapmod.hud.historical_day", candidate.historicalDay()));
		}

		if (!selection.coversPlayer()) {
			lines.add(Component.translatable("minimapmod.hud.distance_blocks", selection.distanceBlocks()));
		}

		BlockPos pos = player.blockPosition();
		if (hudConfig.showCoords()) {
			lines.add(Component.translatable("minimapmod.hud.coords", pos.getX(), pos.getY(), pos.getZ()));
		}

		if (hudConfig.showBiome()) {
			lines.add(resolveBiomeComponent(level, pos));
		}

		return lines;
	}

	private static Component resolveBiomeComponent(ClientLevel level, BlockPos pos) {
		Holder<Biome> biomeHolder = level.getBiome(pos);
		Optional<ResourceKey<Biome>> keyOpt = biomeHolder.unwrapKey();
		if (keyOpt.isPresent()) {
			Identifier biomeId = keyOpt.get().identifier();
			return Component.translatable(biomeId.toLanguageKey("biome"));
		}
		return Component.translatable("minimapmod.hud.biome_unknown");
	}

	private static void renderFooter(
		GuiGraphicsExtractor graphics,
		Font font,
		List<Component> lines,
		int x,
		int y,
		int width,
		float opacity,
		boolean historical
	) {
		if (lines.isEmpty()) {
			return;
		}

		int alphaInt = Mth.clamp(Math.round(opacity * 255.0F), 25, 255);
		int bgAlpha = Mth.clamp(Math.round(opacity * 170.0F), 20, 200);
		int bgColor = historical
			? ARGB.color(bgAlpha, 0x35, 0x22, 0x12)
			: ARGB.color(bgAlpha, 0x14, 0x17, 0x1C);
		int textColor = historical
			? ARGB.color(alphaInt, 0xF5, 0xDF, 0xB8)
			: ARGB.color(alphaInt, 0xF0, 0xF4, 0xF8);

		int centerX = x + width / 2;
		int currentY = y;
		for (Component line : lines) {
			int lineWidth = font.width(line);
			int boxLeft = centerX - (lineWidth / 2) - 3;
			int boxRight = centerX + (lineWidth / 2) + 3;
			graphics.fill(boxLeft, currentY - 1, boxRight, currentY + 9, bgColor);
			graphics.text(font, line, centerX - (lineWidth / 2), currentY, textColor, true);
			currentY += FOOTER_LINE_HEIGHT;
		}
	}

	private static BorderPoint computeBorderPoint(
		float centerX,
		float centerY,
		float radius,
		float angleFromNorthDegrees,
		boolean circle
	) {
		double rad = Math.toRadians(angleFromNorthDegrees);
		float dirX = (float) Math.sin(rad);
		float dirY = (float) -Math.cos(rad);
		if (circle) {
			return new BorderPoint(centerX + dirX * radius, centerY + dirY * radius);
		}
		float maxAxis = Math.max(Math.abs(dirX), Math.abs(dirY));
		if (maxAxis < 1.0e-4F) {
			return new BorderPoint(centerX, centerY - radius);
		}
		float scale = radius / maxAxis;
		return new BorderPoint(centerX + dirX * scale, centerY + dirY * scale);
	}

	private record BorderPoint(float x, float y) {
	}
}
