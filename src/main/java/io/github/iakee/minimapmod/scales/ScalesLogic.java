package io.github.iakee.minimapmod.scales;

import io.github.iakee.minimapmod.MinimapMod;
import io.github.iakee.minimapmod.api.ModConfig;
import java.util.Optional;

/**
 * Pure scale and cost calculations for extended map scales (5+), free of Minecraft registry/world dependencies.
 */
public final class ScalesLogic {
	public static final int MIN_SCALE = 0;
	public static final int VANILLA_MAX_SCALE = 4;
	public static final int DEFAULT_MAX_SCALE = 6;
	public static final int HARD_MAX_SCALE = 15;
	public static final int MAP_PIXEL_SIZE = 128;
	public static final int MIN_UPDATE_RADIUS_PIXELS = 2;

	public static final String INGREDIENT_TAG_PREFIX = "scale_ingredient/";
	public static final String PAPER_ITEM_ID = "minecraft:paper";

	private ScalesLogic() {
	}

	public static int clampConfigMaxScale(int configuredMaxScale) {
		return Math.clamp(configuredMaxScale, MIN_SCALE, HARD_MAX_SCALE);
	}

	public static int getConfiguredMaxScale() {
		ModConfig config = ModConfig.get();
		if (config == null || config.scales() == null) {
			return DEFAULT_MAX_SCALE;
		}
		return clampConfigMaxScale(config.scales().maxScale());
	}

	public static int getMaxAllowedSavedScale() {
		return Math.max(VANILLA_MAX_SCALE, getConfiguredMaxScale());
	}

	public static int clampScale(int scale, int maxScale) {
		return Math.clamp(scale, MIN_SCALE, clampConfigMaxScale(maxScale));
	}

	public static int nextScale(int currentScale, int maxScale) {
		int clampedMax = clampConfigMaxScale(maxScale);
		if (currentScale < MIN_SCALE) {
			return MIN_SCALE;
		}
		return Math.min(currentScale + 1, clampedMax);
	}

	public static int blocksPerPixel(int scale) {
		int clamped = Math.clamp(scale, MIN_SCALE, HARD_MAX_SCALE);
		return 1 << clamped;
	}

	public static int mapSideInBlocks(int scale) {
		return MAP_PIXEL_SIZE * blocksPerPixel(scale);
	}

	public static int computeUpdateRadiusPixels(int scale, boolean hasCeiling) {
		int radius = MAP_PIXEL_SIZE / blocksPerPixel(scale);
		if (hasCeiling) {
			radius /= 2;
		}
		return Math.max(MIN_UPDATE_RADIUS_PIXELS, radius);
	}

	public static boolean requiresRareIngredient(int targetScale) {
		return targetScale > VANILLA_MAX_SCALE;
	}

	public static Optional<String> rareIngredientTagPath(int targetScale) {
		if (!requiresRareIngredient(targetScale)) {
			return Optional.empty();
		}
		return Optional.of(INGREDIENT_TAG_PREFIX + targetScale);
	}

	public static Optional<String> rareIngredientTagId(int targetScale) {
		return rareIngredientTagPath(targetScale).map(path -> MinimapMod.MOD_ID + ":" + path);
	}

	public static Optional<String> defaultRareIngredientItemId(int targetScale) {
		return switch (targetScale) {
			case 5 -> Optional.of("minecraft:compass");
			case 6 -> Optional.of("minecraft:amethyst_shard");
			case 7 -> Optional.of("minecraft:echo_shard");
			default -> Optional.empty();
		};
	}

	public static Optional<ScaleCost> costForTargetScale(int targetScale, int maxScale) {
		int clampedMax = clampConfigMaxScale(maxScale);
		if (targetScale <= MIN_SCALE || targetScale > clampedMax) {
			return Optional.empty();
		}
		return Optional.of(new ScaleCost(targetScale, 1, rareIngredientTagId(targetScale)));
	}

	public static Optional<ScaleCost> costForNextScale(int currentScale, int maxScale) {
		if (currentScale < MIN_SCALE) {
			return Optional.empty();
		}
		return costForTargetScale(currentScale + 1, maxScale);
	}

	public static boolean canZoomMap(int currentScale, int maxScale, boolean locked, boolean historical, boolean night) {
		if (locked || historical || night) {
			return false;
		}
		int clampedMax = clampConfigMaxScale(maxScale);
		return currentScale >= MIN_SCALE && currentScale < clampedMax;
	}

	public static boolean canSatisfyCartographyZoom(
		int currentScale,
		int maxScale,
		boolean locked,
		boolean historical,
		boolean night,
		boolean slotHasPaper,
		boolean slotHasMatchingRareItem,
		boolean inventoryHasPaper,
		boolean inventoryHasMatchingRareItem
	) {
		if (!canZoomMap(currentScale, maxScale, locked, historical, night)) {
			return false;
		}
		int targetScale = currentScale + 1;
		if (!requiresRareIngredient(targetScale)) {
			return slotHasPaper;
		}
		return (slotHasMatchingRareItem && inventoryHasPaper)
			|| (slotHasPaper && inventoryHasMatchingRareItem);
	}

	public static ComplementaryConsumption determineCartographyConsumption(
		int currentScale,
		int maxScale,
		boolean locked,
		boolean historical,
		boolean night,
		boolean slotHasPaper,
		boolean slotHasMatchingRareItem,
		boolean inventoryHasPaper,
		boolean inventoryHasMatchingRareItem
	) {
		if (!canSatisfyCartographyZoom(
			currentScale,
			maxScale,
			locked,
			historical,
			night,
			slotHasPaper,
			slotHasMatchingRareItem,
			inventoryHasPaper,
			inventoryHasMatchingRareItem
		)) {
			return ComplementaryConsumption.NONE;
		}
		int targetScale = currentScale + 1;
		if (!requiresRareIngredient(targetScale)) {
			return ComplementaryConsumption.NONE;
		}
		if (slotHasMatchingRareItem && inventoryHasPaper) {
			return ComplementaryConsumption.PAPER_FROM_INVENTORY;
		}
		if (slotHasPaper && inventoryHasMatchingRareItem) {
			return ComplementaryConsumption.RARE_FROM_INVENTORY;
		}
		return ComplementaryConsumption.NONE;
	}

	public static boolean canSatisfyCraftingTableZoom(
		int currentScale,
		int maxScale,
		boolean locked,
		boolean historical,
		boolean night,
		int paperCount,
		int matchingRareItemCount,
		int totalSurroundingItems
	) {
		if (!canZoomMap(currentScale, maxScale, locked, historical, night) || totalSurroundingItems != 8) {
			return false;
		}
		int targetScale = currentScale + 1;
		if (!requiresRareIngredient(targetScale)) {
			return paperCount == 8 && matchingRareItemCount == 0;
		}
		return paperCount == 7 && matchingRareItemCount == 1;
	}

	public record ScaleCost(int targetScale, int paperCount, Optional<String> rareIngredientTagId) {
		public boolean requiresRareItem() {
			return rareIngredientTagId.isPresent();
		}
	}

	public enum ComplementaryConsumption {
		NONE,
		PAPER_FROM_INVENTORY,
		RARE_FROM_INVENTORY
	}

	public record ComponentSnapshot<I, H, N>(I inkState, H historical, N night) {
		public ComponentSnapshot<I, H, N> afterZoomOut() {
			if (this.historical != null || this.night != null) {
				throw new IllegalStateException("Historical and night maps cannot be zoomed out");
			}
			return this;
		}

		public ComponentSnapshot<I, H, N> afterClone() {
			return new ComponentSnapshot<>(null, this.historical, this.night);
		}

		public ComponentSnapshot<I, H, N> afterLock() {
			return new ComponentSnapshot<>(null, this.historical, this.night);
		}
	}
}
