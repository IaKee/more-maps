package io.github.iakee.minimapmod.scales;

import io.github.iakee.minimapmod.MinimapMod;
import io.github.iakee.minimapmod.api.MapStateQuery;
import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.scales.ScalesLogic.ComplementaryConsumption;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.MapPostProcessing;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

public final class ScalesItems {
	private static final Map<Integer, TagKey<Item>> SCALE_INGREDIENT_TAGS = new ConcurrentHashMap<>();

	private ScalesItems() {
	}

	public static TagKey<Item> getIngredientTag(int targetScale) {
		return SCALE_INGREDIENT_TAGS.computeIfAbsent(targetScale, scale ->
			TagKey.create(
				Registries.ITEM,
				Identifier.fromNamespaceAndPath(MinimapMod.MOD_ID, ScalesLogic.INGREDIENT_TAG_PREFIX + scale)
			)
		);
	}

	public static boolean isScaleIngredientFor(ItemStack stack, int targetScale) {
		if (stack == null || stack.isEmpty() || !ScalesLogic.requiresRareIngredient(targetScale)) {
			return false;
		}
		return stack.is(getIngredientTag(targetScale));
	}

	public static boolean isAnyScaleIngredient(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return false;
		}
		int maxScaleToCheck = Math.max(ScalesLogic.getConfiguredMaxScale(), ScalesLogic.HARD_MAX_SCALE);
		for (int scale = ScalesLogic.VANILLA_MAX_SCALE + 1; scale <= maxScaleToCheck; scale++) {
			if (stack.is(getIngredientTag(scale))) {
				return true;
			}
		}
		return false;
	}

	public static boolean isZoomAttemptIngredient(ItemStack stack) {
		return stack != null && !stack.isEmpty() && (stack.is(Items.PAPER) || isAnyScaleIngredient(stack));
	}

	public static boolean hasPaperInInventory(Container inventory) {
		return hasMatchingItem(inventory, stack -> stack.is(Items.PAPER));
	}

	public static boolean hasScaleIngredientInInventory(Container inventory, int targetScale) {
		if (!ScalesLogic.requiresRareIngredient(targetScale)) {
			return false;
		}
		TagKey<Item> tag = getIngredientTag(targetScale);
		return hasMatchingItem(inventory, stack -> stack.is(tag));
	}

	public static boolean hasMatchingItem(Container inventory, Predicate<ItemStack> predicate) {
		if (inventory == null) {
			return false;
		}
		int size = inventory.getContainerSize();
		for (int i = 0; i < size; i++) {
			ItemStack stack = inventory.getItem(i);
			if (!stack.isEmpty() && predicate.test(stack)) {
				return true;
			}
		}
		return false;
	}

	public static boolean consumeOneFromInventory(Container inventory, Predicate<ItemStack> predicate) {
		if (inventory == null) {
			return false;
		}
		int size = inventory.getContainerSize();
		for (int i = 0; i < size; i++) {
			ItemStack stack = inventory.getItem(i);
			if (!stack.isEmpty() && predicate.test(stack)) {
				inventory.removeItem(i, 1);
				inventory.setChanged();
				return true;
			}
		}
		return false;
	}

	public static boolean canZoomMapStack(ItemStack mapStack, MapItemSavedData savedData) {
		if (mapStack == null || mapStack.isEmpty() || savedData == null || !mapStack.is(ItemTags.EXTENDABLE_MAPS)) {
			return false;
		}
		return ScalesLogic.canZoomMap(
			savedData.scale,
			ScalesLogic.getConfiguredMaxScale(),
			savedData.locked,
			MapStateQuery.isHistorical(mapStack),
			MapStateQuery.isNight(mapStack)
		);
	}

	public static boolean canZoomInCartography(
		ItemStack mapStack,
		MapItemSavedData savedData,
		ItemStack additionalStack,
		Container playerInventory
	) {
		if (mapStack == null || mapStack.isEmpty() || savedData == null || additionalStack == null || additionalStack.isEmpty()) {
			return false;
		}
		if (!mapStack.is(ItemTags.EXTENDABLE_MAPS)) {
			return false;
		}
		int currentScale = savedData.scale;
		int maxScale = ScalesLogic.getConfiguredMaxScale();
		int targetScale = currentScale + 1;
		boolean slotHasPaper = additionalStack.is(Items.PAPER);
		boolean slotHasRare = isScaleIngredientFor(additionalStack, targetScale);
		boolean invHasPaper = hasPaperInInventory(playerInventory);
		boolean invHasRare = hasScaleIngredientInInventory(playerInventory, targetScale);
		return ScalesLogic.canSatisfyCartographyZoom(
			currentScale,
			maxScale,
			savedData.locked,
			MapStateQuery.isHistorical(mapStack),
			MapStateQuery.isNight(mapStack),
			slotHasPaper,
			slotHasRare,
			invHasPaper,
			invHasRare
		);
	}

	public static void consumeComplementaryCartographyIngredient(
		ItemStack mapStack,
		MapItemSavedData savedData,
		ItemStack additionalStack,
		Container playerInventory
	) {
		if (mapStack == null || mapStack.isEmpty() || savedData == null || additionalStack == null || additionalStack.isEmpty() || playerInventory == null) {
			return;
		}
		if (!mapStack.is(ItemTags.EXTENDABLE_MAPS)) {
			return;
		}
		int currentScale = savedData.scale;
		int maxScale = ScalesLogic.getConfiguredMaxScale();
		int targetScale = currentScale + 1;
		ComplementaryConsumption consumption = ScalesLogic.determineCartographyConsumption(
			currentScale,
			maxScale,
			savedData.locked,
			MapStateQuery.isHistorical(mapStack),
			MapStateQuery.isNight(mapStack),
			additionalStack.is(Items.PAPER),
			isScaleIngredientFor(additionalStack, targetScale),
			hasPaperInInventory(playerInventory),
			hasScaleIngredientInInventory(playerInventory, targetScale)
		);
		if (consumption == ComplementaryConsumption.PAPER_FROM_INVENTORY) {
			consumeOneFromInventory(playerInventory, stack -> stack.is(Items.PAPER));
		} else if (consumption == ComplementaryConsumption.RARE_FROM_INVENTORY) {
			TagKey<Item> tag = getIngredientTag(targetScale);
			consumeOneFromInventory(playerInventory, stack -> stack.is(tag));
		}
	}

	public static boolean matchesCraftingTableZoom(
		CraftingInput input,
		ItemStack mapStack,
		MapItemSavedData savedData
	) {
		if (input == null || input.width() != 3 || input.height() != 3) {
			return false;
		}
		if (mapStack == null || mapStack.isEmpty() || savedData == null || !mapStack.is(ItemTags.EXTENDABLE_MAPS)) {
			return false;
		}
		ItemStack center = input.getItem(1, 1);
		if (center.isEmpty() || !center.has(DataComponents.MAP_ID) || !center.is(ItemTags.EXTENDABLE_MAPS)) {
			return false;
		}
		int currentScale = savedData.scale;
		int maxScale = ScalesLogic.getConfiguredMaxScale();
		int targetScale = currentScale + 1;
		int paperCount = 0;
		int rareCount = 0;
		int surroundingCount = 0;
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 3; col++) {
				if (row == 1 && col == 1) {
					continue;
				}
				ItemStack slotStack = input.getItem(col, row);
				if (slotStack.isEmpty()) {
					return false;
				}
				surroundingCount++;
				if (slotStack.is(Items.PAPER)) {
					paperCount++;
				} else if (isScaleIngredientFor(slotStack, targetScale)) {
					rareCount++;
				}
			}
		}
		return ScalesLogic.canSatisfyCraftingTableZoom(
			currentScale,
			maxScale,
			savedData.locked,
			MapStateQuery.isHistorical(mapStack),
			MapStateQuery.isNight(mapStack),
			paperCount,
			rareCount,
			surroundingCount
		);
	}

	public static ItemStack createZoomPreviewStack(ItemStack mapStack) {
		ItemStack result = mapStack.copyWithCount(1);
		result.set(DataComponents.MAP_POST_PROCESSING, MapPostProcessing.SCALE);
		return result;
	}

	public static ItemStack createClonedMapStack(ItemStack mapStack, int count) {
		ItemStack result = mapStack.copyWithCount(count);
		stripCloneExcludedComponents(result);
		return result;
	}

	public static void stripCloneExcludedComponents(ItemStack stack) {
		if (stack != null && !stack.isEmpty()) {
			stack.remove(ModComponents.INK_STATE);
		}
	}
}
