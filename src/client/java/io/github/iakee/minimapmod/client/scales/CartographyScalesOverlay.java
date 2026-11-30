package io.github.iakee.minimapmod.client.scales;

import io.github.iakee.minimapmod.api.MapStateQuery;
import io.github.iakee.minimapmod.scales.ScalesItems;
import io.github.iakee.minimapmod.scales.ScalesLogic;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

public final class CartographyScalesOverlay {
	private static final Identifier SLOT_SPRITE = Identifier.withDefaultNamespace("container/slot");
	private static final int BADGE_REL_X = 34;
	private static final int BADGE_REL_Y = 51;
	private static final int BADGE_SIZE = 18;
	private static final int ARROW_REL_X = 35;
	private static final int ARROW_REL_Y = 31;
	private static final int ARROW_WIDTH = 28;
	private static final int ARROW_HEIGHT = 21;

	private CartographyScalesOverlay() {
	}

	public static void render(
		GuiGraphicsExtractor guiGraphics,
		Font font,
		CartographyTableMenu menu,
		int leftPos,
		int topPos,
		int mouseX,
		int mouseY
	) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft == null || minecraft.level == null) {
			return;
		}
		ItemStack mapStack = menu.getSlot(CartographyTableMenu.MAP_SLOT).getItem();
		if (mapStack.isEmpty()) {
			return;
		}
		MapItemSavedData savedData = MapItem.getSavedData(mapStack, minecraft.level);
		if (savedData == null) {
			return;
		}
		ItemStack additionalStack = menu.getSlot(CartographyTableMenu.ADDITIONAL_SLOT).getItem();
		Container playerInventory = minecraft.player != null ? minecraft.player.getInventory() : null;
		int currentScale = savedData.scale;
		int maxScale = ScalesLogic.getConfiguredMaxScale();
		int targetScale = currentScale + 1;

		boolean showRareBadge = ScalesLogic.requiresRareIngredient(targetScale)
			&& ScalesItems.canZoomMapStack(mapStack, savedData);

		if (showRareBadge) {
			int badgeX = leftPos + BADGE_REL_X;
			int badgeY = topPos + BADGE_REL_Y;
			guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, SLOT_SPRITE, badgeX, badgeY, BADGE_SIZE, BADGE_SIZE);

			boolean slotHasRare = ScalesItems.isScaleIngredientFor(additionalStack, targetScale);
			ItemStack companionIcon = slotHasRare
				? new ItemStack(Items.PAPER)
				: resolveRepresentativeRareItem(targetScale);
			if (!companionIcon.isEmpty()) {
				guiGraphics.fakeItem(companionIcon, badgeX + 1, badgeY + 1);
			}
			boolean canZoom = ScalesItems.canZoomInCartography(mapStack, savedData, additionalStack, playerInventory);
			String statusSymbol = canZoom ? "+" : "!";
			int statusColor = canZoom ? 0xFF55FF55 : 0xFFFFAA00;
			guiGraphics.text(font, statusSymbol, badgeX + 12, badgeY + 9, statusColor, true);
		}

		if (!menu.getCarried().isEmpty()) {
			return;
		}
		boolean hoveringBadge = showRareBadge && isInside(mouseX, mouseY, leftPos + BADGE_REL_X, topPos + BADGE_REL_Y, BADGE_SIZE, BADGE_SIZE);
		boolean hoveringArrow = isInside(mouseX, mouseY, leftPos + ARROW_REL_X, topPos + ARROW_REL_Y, ARROW_WIDTH, ARROW_HEIGHT);
		if (!hoveringBadge && !hoveringArrow) {
			return;
		}

		List<Component> tooltip = buildTooltip(mapStack, savedData, additionalStack, playerInventory, currentScale, maxScale, targetScale);
		if (!tooltip.isEmpty()) {
			guiGraphics.setComponentTooltipForNextFrame(font, tooltip, mouseX, mouseY);
		}
	}

	private static List<Component> buildTooltip(
		ItemStack mapStack,
		MapItemSavedData savedData,
		ItemStack additionalStack,
		Container playerInventory,
		int currentScale,
		int maxScale,
		int targetScale
	) {
		List<Component> lines = new ArrayList<>();
		if (MapStateQuery.isHistorical(mapStack) && ScalesItems.isZoomAttemptIngredient(additionalStack)) {
			lines.add(Component.translatable("minimapmod.scales.cartography.cannot_zoom_historical").withStyle(ChatFormatting.RED));
			return lines;
		}
		if (MapStateQuery.isNight(mapStack) && ScalesItems.isZoomAttemptIngredient(additionalStack)) {
			lines.add(Component.translatable("minimapmod.scales.cartography.cannot_zoom_night").withStyle(ChatFormatting.RED));
			return lines;
		}
		if (currentScale >= maxScale && ScalesItems.isZoomAttemptIngredient(additionalStack)) {
			lines.add(Component.translatable("minimapmod.scales.cartography.max_scale_reached", maxScale).withStyle(ChatFormatting.RED));
			return lines;
		}
		if (ScalesLogic.requiresRareIngredient(targetScale) && ScalesItems.canZoomMapStack(mapStack, savedData)) {
			ItemStack rareStack = resolveRepresentativeRareItem(targetScale);
			Component rareName = rareStack.isEmpty()
				? Component.literal(ScalesLogic.rareIngredientTagId(targetScale).orElse("minimapmod:scale_ingredient/" + targetScale))
				: rareStack.getHoverName();
			lines.add(
				Component.translatable(
					"minimapmod.scales.cartography.zoom_target",
					targetScale,
					ScalesLogic.blocksPerPixel(targetScale)
				).withStyle(ChatFormatting.GOLD)
			);
			lines.add(
				Component.translatable("minimapmod.scales.cartography.cost_rare", rareName)
					.withStyle(ChatFormatting.GRAY)
			);
			boolean canZoom = ScalesItems.canZoomInCartography(mapStack, savedData, additionalStack, playerInventory);
			lines.add(
				Component.translatable(
					canZoom
						? "minimapmod.scales.cartography.ready"
						: "minimapmod.scales.cartography.hint"
				).withStyle(canZoom ? ChatFormatting.GREEN : ChatFormatting.YELLOW)
			);
		}
		return lines;
	}

	private static ItemStack resolveRepresentativeRareItem(int targetScale) {
		TagKey<Item> tag = ScalesItems.getIngredientTag(targetScale);
		for (Holder<Item> holder : BuiltInRegistries.ITEM.getTagOrEmpty(tag)) {
			return new ItemStack(holder.value());
		}
		return switch (targetScale) {
			case 5 -> new ItemStack(Items.COMPASS);
			case 6 -> new ItemStack(Items.AMETHYST_SHARD);
			case 7 -> new ItemStack(Items.ECHO_SHARD);
			default -> ItemStack.EMPTY;
		};
	}

	private static boolean isInside(int mouseX, int mouseY, int x, int y, int width, int height) {
		return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
	}
}
