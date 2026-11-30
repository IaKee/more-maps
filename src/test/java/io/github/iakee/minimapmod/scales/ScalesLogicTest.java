package io.github.iakee.minimapmod.scales;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.iakee.minimapmod.scales.ScalesLogic.ComplementaryConsumption;
import io.github.iakee.minimapmod.scales.ScalesLogic.ComponentSnapshot;
import io.github.iakee.minimapmod.scales.ScalesLogic.ScaleCost;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ScalesLogicTest {
	@Test
	void blocksPerPixelAndMapSideFollowPowersOfTwo() {
		assertEquals(1, ScalesLogic.blocksPerPixel(0));
		assertEquals(128, ScalesLogic.mapSideInBlocks(0));

		assertEquals(16, ScalesLogic.blocksPerPixel(4));
		assertEquals(2048, ScalesLogic.mapSideInBlocks(4));

		assertEquals(32, ScalesLogic.blocksPerPixel(5));
		assertEquals(4096, ScalesLogic.mapSideInBlocks(5));

		assertEquals(64, ScalesLogic.blocksPerPixel(6));
		assertEquals(8192, ScalesLogic.mapSideInBlocks(6));

		assertEquals(128, ScalesLogic.blocksPerPixel(7));
		assertEquals(16384, ScalesLogic.mapSideInBlocks(7));
	}

	@Test
	void configuredMaxScaleDefaultsToSixAndClampsBounds() {
		assertEquals(6, ScalesLogic.getConfiguredMaxScale());
		assertEquals(0, ScalesLogic.clampConfigMaxScale(-3));
		assertEquals(6, ScalesLogic.clampConfigMaxScale(6));
		assertEquals(ScalesLogic.HARD_MAX_SCALE, ScalesLogic.clampConfigMaxScale(99));

		assertEquals(5, ScalesLogic.nextScale(4, 6));
		assertEquals(6, ScalesLogic.nextScale(5, 6));
		assertEquals(6, ScalesLogic.nextScale(6, 6));
	}

	@Test
	void vanillaScalesZeroToFourOnlyCostPaper() {
		for (int targetScale = 1; targetScale <= 4; targetScale++) {
			assertFalse(ScalesLogic.requiresRareIngredient(targetScale));
			assertEquals(Optional.empty(), ScalesLogic.rareIngredientTagId(targetScale));

			Optional<ScaleCost> cost = ScalesLogic.costForNextScale(targetScale - 1, 6);
			assertTrue(cost.isPresent());
			assertEquals(targetScale, cost.get().targetScale());
			assertEquals(1, cost.get().paperCount());
			assertFalse(cost.get().requiresRareItem());
			assertEquals(Optional.empty(), cost.get().rareIngredientTagId());
		}
	}

	@Test
	void extendedScalesFivePlusRequirePaperAndRareTag() {
		for (int targetScale = 5; targetScale <= 7; targetScale++) {
			assertTrue(ScalesLogic.requiresRareIngredient(targetScale));
			assertEquals(
				Optional.of("minimapmod:scale_ingredient/" + targetScale),
				ScalesLogic.rareIngredientTagId(targetScale)
			);

			Optional<ScaleCost> cost = ScalesLogic.costForNextScale(targetScale - 1, 7);
			assertTrue(cost.isPresent());
			assertEquals(targetScale, cost.get().targetScale());
			assertEquals(1, cost.get().paperCount());
			assertTrue(cost.get().requiresRareItem());
			assertEquals(
				Optional.of("minimapmod:scale_ingredient/" + targetScale),
				cost.get().rareIngredientTagId()
			);
		}

		assertEquals(Optional.of("minecraft:compass"), ScalesLogic.defaultRareIngredientItemId(5));
		assertEquals(Optional.of("minecraft:amethyst_shard"), ScalesLogic.defaultRareIngredientItemId(6));
		assertEquals(Optional.of("minecraft:echo_shard"), ScalesLogic.defaultRareIngredientItemId(7));
		assertEquals(Optional.empty(), ScalesLogic.defaultRareIngredientItemId(4));

		assertEquals(Optional.empty(), ScalesLogic.costForNextScale(6, 6));
	}

	@Test
	void defaultTagFilesContainExpectedRareItems() throws IOException {
		Path tagsDir = Path.of("src/main/resources/data/minimapmod/tags/item/scale_ingredient");
		assertTrue(Files.readString(tagsDir.resolve("5.json")).contains("minecraft:compass"));
		assertTrue(Files.readString(tagsDir.resolve("6.json")).contains("minecraft:amethyst_shard"));
		assertTrue(Files.readString(tagsDir.resolve("7.json")).contains("minecraft:echo_shard"));
	}

	@Test
	void lockedHistoricalAndNightMapsCannotZoom() {
		assertTrue(ScalesLogic.canZoomMap(4, 6, false, false, false));
		assertFalse(ScalesLogic.canZoomMap(6, 6, false, false, false));
		assertFalse(ScalesLogic.canZoomMap(2, 6, true, false, false));
		assertFalse(ScalesLogic.canZoomMap(2, 6, false, true, false));
		assertFalse(ScalesLogic.canZoomMap(2, 6, false, false, true));
		assertFalse(ScalesLogic.canZoomMap(4, 6, false, true, false));
		assertFalse(ScalesLogic.canZoomMap(4, 6, false, false, true));
	}

	@Test
	void cartographyZoomRulesAndConsumptionForVanillaAndExtendedScales() {
		// Vanilla scale 3 -> 4 only needs paper in slot
		assertTrue(ScalesLogic.canSatisfyCartographyZoom(3, 6, false, false, false, true, false, false, false));
		assertEquals(
			ComplementaryConsumption.NONE,
			ScalesLogic.determineCartographyConsumption(3, 6, false, false, false, true, false, false, false)
		);

		// Extended scale 4 -> 5 fails with paper alone or rare item alone
		assertFalse(ScalesLogic.canSatisfyCartographyZoom(4, 6, false, false, false, true, false, true, false));
		assertFalse(ScalesLogic.canSatisfyCartographyZoom(4, 6, false, false, false, false, true, false, true));

		// Extended scale 4 -> 5 succeeds with rare item in slot + paper in inventory
		assertTrue(ScalesLogic.canSatisfyCartographyZoom(4, 6, false, false, false, false, true, true, false));
		assertEquals(
			ComplementaryConsumption.PAPER_FROM_INVENTORY,
			ScalesLogic.determineCartographyConsumption(4, 6, false, false, false, false, true, true, false)
		);

		// Extended scale 4 -> 5 succeeds with paper in slot + rare item in inventory
		assertTrue(ScalesLogic.canSatisfyCartographyZoom(4, 6, false, false, false, true, false, false, true));
		assertEquals(
			ComplementaryConsumption.RARE_FROM_INVENTORY,
			ScalesLogic.determineCartographyConsumption(4, 6, false, false, false, true, false, false, true)
		);

		// Historical and night maps never zoom even with all ingredients
		assertFalse(ScalesLogic.canSatisfyCartographyZoom(4, 6, false, true, false, false, true, true, true));
		assertFalse(ScalesLogic.canSatisfyCartographyZoom(4, 6, false, false, true, false, true, true, true));

		// Cannot exceed maxScale
		assertFalse(ScalesLogic.canSatisfyCartographyZoom(6, 6, false, false, false, false, true, true, true));
	}

	@Test
	void craftingTableZoomRulesRequirePaperPlusRareForExtendedScales() {
		// Scale 0..3 -> 1..4 requires 8 paper
		assertTrue(ScalesLogic.canSatisfyCraftingTableZoom(3, 6, false, false, false, 8, 0, 8));
		assertFalse(ScalesLogic.canSatisfyCraftingTableZoom(3, 6, false, false, false, 7, 1, 8));

		// Scale 4+ -> 5+ requires 7 paper + 1 matching rare item
		assertFalse(ScalesLogic.canSatisfyCraftingTableZoom(4, 6, false, false, false, 8, 0, 8));
		assertTrue(ScalesLogic.canSatisfyCraftingTableZoom(4, 6, false, false, false, 7, 1, 8));

		// Historical, night, locked, and >= maxScale cannot zoom in crafting table
		assertFalse(ScalesLogic.canSatisfyCraftingTableZoom(4, 6, true, false, false, 7, 1, 8));
		assertFalse(ScalesLogic.canSatisfyCraftingTableZoom(4, 6, false, true, false, 7, 1, 8));
		assertFalse(ScalesLogic.canSatisfyCraftingTableZoom(4, 6, false, false, true, 7, 1, 8));
		assertFalse(ScalesLogic.canSatisfyCraftingTableZoom(6, 6, false, false, false, 7, 1, 8));
	}

	@Test
	void minimumUpdateRadiusRemainsValidAtHighScales() {
		assertEquals(8, ScalesLogic.computeUpdateRadiusPixels(4, false));
		assertEquals(4, ScalesLogic.computeUpdateRadiusPixels(4, true));
		assertEquals(4, ScalesLogic.computeUpdateRadiusPixels(5, false));
		assertEquals(2, ScalesLogic.computeUpdateRadiusPixels(5, true));
		assertEquals(2, ScalesLogic.computeUpdateRadiusPixels(6, false));
		assertEquals(2, ScalesLogic.computeUpdateRadiusPixels(6, true));
		assertEquals(2, ScalesLogic.computeUpdateRadiusPixels(7, false));
		assertEquals(2, ScalesLogic.computeUpdateRadiusPixels(7, true));
	}

	@Test
	void componentTransitionsPreserveInkOnZoomAndStripInkOnCloneKeepingHistoricalAndNight() {
		ComponentSnapshot<String, String, String> drawingMap = new ComponentSnapshot<>("DRAWING_4096", null, null);
		assertEquals("DRAWING_4096", drawingMap.afterZoomOut().inkState());
		assertNull(drawingMap.afterClone().inkState());
		assertNull(drawingMap.afterLock().inkState());

		ComponentSnapshot<String, String, String> historicalNightMap = new ComponentSnapshot<>("STALE_INK", "DAY_12", "NIGHT_LIGHTS");
		ComponentSnapshot<String, String, String> clonedSpecial = historicalNightMap.afterClone();
		assertNull(clonedSpecial.inkState());
		assertEquals("DAY_12", clonedSpecial.historical());
		assertEquals("NIGHT_LIGHTS", clonedSpecial.night());

		assertThrows(IllegalStateException.class, historicalNightMap::afterZoomOut);
	}
}
