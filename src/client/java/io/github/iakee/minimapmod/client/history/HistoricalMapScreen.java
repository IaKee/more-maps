package io.github.iakee.minimapmod.client.history;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.iakee.minimapmod.MinimapMod;
import io.github.iakee.minimapmod.api.ModConfig;
import io.github.iakee.minimapmod.history.HistoricalMapLogic;
import io.github.iakee.minimapmod.history.HistoricalMapMenu;
import io.github.iakee.minimapmod.history.HistoryGeometry;
import io.github.iakee.minimapmod.history.HistoryPayloads;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapId;

/**
 * Historical map screen (E8.4, E8.5): list of the days the player was online, preview of the selected day, cost in
 * ink sacs and the "draw" button. Everything shown here comes from the server, which validates the request again.
 */
public final class HistoricalMapScreen extends AbstractContainerScreen<HistoricalMapMenu> {
	private static final Identifier PREVIEW_TEXTURE = Identifier.fromNamespaceAndPath(MinimapMod.MOD_ID,
		"history/preview");
	private static final int LIST_X = 8;
	private static final int LIST_Y = 18;
	private static final int LIST_WIDTH = 70;
	private static final int ROW_HEIGHT = 11;
	private static final int VISIBLE_ROWS = 9;
	private static final int PREVIEW_X = 84;
	private static final int PREVIEW_Y = 18;
	private static final int PREVIEW_SIZE = 96;
	private static final int TEXT_Y = 116;
	private static final int TEXT_LINE = 9;
	private static final int TEXT_MAX_LINES = 3;
	private static final int PANEL = 0xFFC6C6C6;
	private static final int PANEL_DARK = 0xFF555555;
	private static final int PANEL_LIGHT = 0xFFFFFFFF;
	private static final int SLOT_BG = 0xFF8B8B8B;
	private static final int PAPER = 0xFFE3D6B4;
	private static final int LABEL = 0xFF404040;
	private static final int ERROR = 0xFFAA2020;

	private static DynamicTexture previewTexture;

	private List<Long> days = List.of();
	private boolean daysReceived;
	private int scroll;
	private Long selectedDay;
	private HistoryPayloads.Preview preview;
	private Component message;
	private Button drawButton;
	private MapId lastTemplate;
	private boolean waitingCreate;

	public HistoricalMapScreen(HistoricalMapMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, HistoricalMapMenu.IMAGE_WIDTH, HistoricalMapMenu.IMAGE_HEIGHT);
	}

	@Override
	protected void init() {
		super.init();
		drawButton = addRenderableWidget(Button.builder(Component.translatable("minimapmod.history.button.draw"),
				button -> requestCreate())
			.bounds(leftPos + HistoricalMapMenu.INPUT_X - 2, topPos + 106, 62, 18)
			.build());
		addRenderableWidget(Button.builder(Component.translatable("minimapmod.history.button.back"),
				button -> ClientPlayNetworking.send(new HistoryPayloads.BackToTable(menu.containerId)))
			.bounds(leftPos + HistoricalMapMenu.IMAGE_WIDTH - 50, topPos + 3, 46, 12)
			.tooltip(net.minecraft.client.gui.components.Tooltip.create(
				Component.translatable("minimapmod.history.button.back.tooltip")))
			.build());
		HistoryPayloads.Days pending = HistoryClient.takePendingDays(menu.containerId);
		if (pending != null) {
			acceptDays(pending);
		}
		updateButton();
	}

	/** Day selected in the list, or {@code null} (read-only, for tests). */
	public Long selectedDay() {
		return selectedDay;
	}

	/** First visible row of the day list (read-only, for tests). */
	public int scrollOffset() {
		return scroll;
	}

	/** Day of the preview on screen, or {@code null} while none arrived (read-only, for tests). */
	public Long previewDay() {
		return preview == null ? null : preview.day();
	}

	// ------------------------------------------------------------------ packets

	void acceptDays(HistoryPayloads.Days payload) {
		days = List.copyOf(payload.days());
		daysReceived = true;
		scroll = 0;
		if (!days.isEmpty()) {
			select(days.get(0));
		}
	}

	void acceptPreview(HistoryPayloads.Preview payload) {
		if (selectedDay == null || payload.day() != selectedDay) {
			return;
		}
		preview = payload;
		message = payload.status().isEmpty() ? null : Component.translatable(payload.status());
		if (payload.colors().length == HistoryGeometry.MAP_PIXELS) {
			uploadPreview(payload.colors());
		}
		updateButton();
	}

	void acceptCreateResult(HistoryPayloads.CreateResult payload) {
		waitingCreate = false;
		message = payload.status().isEmpty() ? null : Component.translatable(payload.status());
		updateButton();
	}

	// ------------------------------------------------------------------ actions

	private void select(long day) {
		selectedDay = day;
		preview = null;
		message = null;
		ClientPlayNetworking.send(new HistoryPayloads.SelectDay(menu.containerId, day));
		updateButton();
	}

	private void requestCreate() {
		if (selectedDay == null || waitingCreate) {
			return;
		}
		waitingCreate = true;
		ClientPlayNetworking.send(new HistoryPayloads.CreateMap(menu.containerId, selectedDay));
		updateButton();
	}

	@Override
	protected void containerTick() {
		super.containerTick();
		MapId template = menu.input(HistoricalMapMenu.TEMPLATE_SLOT).get(DataComponents.MAP_ID);
		if (!Objects.equals(template, lastTemplate)) {
			lastTemplate = template;
			if (selectedDay != null) {
				select(selectedDay);
			}
		}
		updateButton();
	}

	private void updateButton() {
		if (drawButton == null) {
			return;
		}
		drawButton.active = !waitingCreate && selectedDay != null && preview != null && preview.status().isEmpty()
			&& !menu.hasResult() && localCheck().ok();
	}

	/** Same rules as the server, with what the client sees; only used to grey out the button. */
	private HistoricalMapLogic.Result localCheck() {
		if (selectedDay == null || preview == null) {
			return HistoricalMapLogic.Result.MISSING_TEMPLATE;
		}
		ItemStack template = menu.input(HistoricalMapMenu.TEMPLATE_SLOT);
		return HistoricalMapLogic.validate(new HistoricalMapLogic.Request(
			selectedDay,
			days,
			template.is(Items.FILLED_MAP),
			template.has(DataComponents.MAP_ID),
			count(HistoricalMapMenu.EMPTY_MAP_SLOT, Items.MAP),
			count(HistoricalMapMenu.CLOCK_SLOT, Items.CLOCK),
			count(HistoricalMapMenu.INK_SLOT, Items.INK_SAC),
			preview.paintedPixels(),
			ModConfig.get().ink().pixelsPerInkSac()
		));
	}

	private int count(int slot, net.minecraft.world.item.Item item) {
		ItemStack stack = menu.input(slot);
		return stack.is(item) ? stack.getCount() : 0;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		int row = rowAt(event.x(), event.y());
		if (row >= 0 && event.button() == 0) {
			long day = days.get(row);
			if (selectedDay == null || selectedDay != day) {
				select(day);
			}
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (isOverList(x, y)) {
			int max = Math.max(0, days.size() - VISIBLE_ROWS);
			scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, max);
			return true;
		}
		return super.mouseScrolled(x, y, scrollX, scrollY);
	}

	private boolean isOverList(double x, double y) {
		return x >= leftPos + LIST_X && x < leftPos + LIST_X + LIST_WIDTH && y >= topPos + LIST_Y
			&& y < topPos + LIST_Y + VISIBLE_ROWS * ROW_HEIGHT;
	}

	private int rowAt(double x, double y) {
		if (!isOverList(x, y)) {
			return -1;
		}
		int row = scroll + (int) ((y - topPos - LIST_Y) / ROW_HEIGHT);
		return row < days.size() ? row : -1;
	}

	// ------------------------------------------------------------------ rendering

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(graphics, mouseX, mouseY, partialTick);
		int x = leftPos;
		int y = topPos;
		bevel(graphics, x, y, imageWidth, imageHeight, PANEL_LIGHT, PANEL_DARK, PANEL);
		for (Slot slot : menu.slots) {
			bevel(graphics, x + slot.x - 1, y + slot.y - 1, 18, 18, PANEL_DARK, PANEL_LIGHT, SLOT_BG);
		}
		ghost(graphics, HistoricalMapMenu.TEMPLATE_SLOT, new ItemStack(Items.FILLED_MAP));
		ghost(graphics, HistoricalMapMenu.EMPTY_MAP_SLOT, new ItemStack(Items.MAP));
		ghost(graphics, HistoricalMapMenu.CLOCK_SLOT, new ItemStack(Items.CLOCK));
		ghost(graphics, HistoricalMapMenu.INK_SLOT, new ItemStack(Items.INK_SAC));

		extractDayList(graphics, mouseX, mouseY);
		extractPreview(graphics);
	}

	private void extractDayList(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		int x = leftPos + LIST_X;
		int y = topPos + LIST_Y;
		bevel(graphics, x - 1, y - 1, LIST_WIDTH + 2, VISIBLE_ROWS * ROW_HEIGHT + 2, PANEL_DARK, PANEL_LIGHT,
			0xFF2B2B2B);
		if (days.isEmpty()) {
			Component empty = Component.translatable(daysReceived
				? "minimapmod.history.no_days"
				: "minimapmod.history.loading");
			int line = 0;
			for (var part : font.split(empty, LIST_WIDTH - 4)) {
				graphics.text(font, part, x + 2, y + 2 + line * 10, 0xFFA0A0A0, false);
				line++;
			}
			return;
		}
		int hovered = rowAt(mouseX, mouseY);
		for (int i = 0; i < VISIBLE_ROWS && scroll + i < days.size(); i++) {
			int index = scroll + i;
			long day = days.get(index);
			int rowY = y + i * ROW_HEIGHT;
			boolean selected = selectedDay != null && selectedDay == day;
			if (selected) {
				graphics.fill(x, rowY, x + LIST_WIDTH, rowY + ROW_HEIGHT, 0xFF6B5A2E);
			} else if (index == hovered) {
				graphics.fill(x, rowY, x + LIST_WIDTH, rowY + ROW_HEIGHT, 0xFF404040);
			}
			graphics.text(font, Component.translatable("minimapmod.history.day", day), x + 3, rowY + 2,
				selected ? 0xFFFFFF80 : 0xFFE0E0E0, false);
		}
		if (days.size() > VISIBLE_ROWS) {
			int trackHeight = VISIBLE_ROWS * ROW_HEIGHT;
			int thumbHeight = Math.max(8, trackHeight * VISIBLE_ROWS / days.size());
			int maxScroll = days.size() - VISIBLE_ROWS;
			int thumbY = y + (trackHeight - thumbHeight) * scroll / maxScroll;
			graphics.fill(x + LIST_WIDTH - 2, thumbY, x + LIST_WIDTH, thumbY + thumbHeight, 0xFFB0B0B0);
		}
	}

	private void extractPreview(GuiGraphicsExtractor graphics) {
		int x = leftPos + PREVIEW_X;
		int y = topPos + PREVIEW_Y;
		bevel(graphics, x - 1, y - 1, PREVIEW_SIZE + 2, PREVIEW_SIZE + 2, PANEL_DARK, PANEL_LIGHT, PAPER);
		if (preview != null && preview.colors().length == HistoryGeometry.MAP_PIXELS && previewTexture != null) {
			graphics.blit(RenderPipelines.GUI_TEXTURED, PREVIEW_TEXTURE, x, y, 0.0F, 0.0F, PREVIEW_SIZE, PREVIEW_SIZE,
				HistoryGeometry.MAP_SIZE, HistoryGeometry.MAP_SIZE, HistoryGeometry.MAP_SIZE, HistoryGeometry.MAP_SIZE);
			if (preview.approximate()) {
				// Compacted day: badge on the corner; hovering the preview explains it.
				int badgeX = x + PREVIEW_SIZE - 11;
				graphics.fill(badgeX, y + 1, badgeX + 10, y + 11, 0xC0000000);
				graphics.centeredText(font, "≈", badgeX + 5, y + 2, 0xFFFFC94A);
			}
		}
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		super.extractLabels(graphics, mouseX, mouseY);
		List<Component> lines = new ArrayList<>();
		if (message != null) {
			lines.add(message.copy().withStyle(ChatFormatting.DARK_RED));
		} else if (selectedDay != null && preview == null) {
			lines.add(Component.translatable("minimapmod.history.loading"));
		} else if (preview != null) {
			lines.add(Component.translatable("minimapmod.history.cost", preview.inkCost()));
			// Second line: why the button is greyed out, otherwise the approximate-date warning.
			HistoricalMapLogic.Result check = localCheck();
			if (menu.hasResult()) {
				lines.add(Component.translatable("minimapmod.history.error.result_occupied")
					.withStyle(ChatFormatting.DARK_GRAY));
			} else if (!check.ok()) {
				lines.add(Component.translatable(check.translationKey()).withStyle(ChatFormatting.DARK_GRAY));
			} else if (preview.approximate()) {
				lines.add(Component.translatable("minimapmod.history.approximate", preview.effectiveDay())
					.withStyle(ChatFormatting.GOLD));
			}
		}
		int line = 0;
		for (Component text : lines) {
			for (var part : font.split(text, HistoricalMapMenu.INPUT_X - PREVIEW_X - 4)) {
				if (line >= TEXT_MAX_LINES) {
					break;
				}
				graphics.text(font, part, PREVIEW_X, TEXT_Y + line * TEXT_LINE, message != null ? ERROR : LABEL, false);
				line++;
			}
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		if (preview != null && preview.approximate() && mouseX >= leftPos + PREVIEW_X
			&& mouseX < leftPos + PREVIEW_X + PREVIEW_SIZE && mouseY >= topPos + PREVIEW_Y
			&& mouseY < topPos + PREVIEW_Y + PREVIEW_SIZE) {
			graphics.setTooltipForNextFrame(font.split(Component.translatable(
				"minimapmod.history.approximate.tooltip", preview.effectiveDay()), 180), mouseX, mouseY);
		}
		int menuIndex = hoveredSlot == null ? -1 : menu.slots.indexOf(hoveredSlot);
		if (menuIndex >= 0 && menuIndex <= HistoricalMapMenu.RESULT_SLOT && !hoveredSlot.hasItem()) {
			graphics.setTooltipForNextFrame(Component.translatable(
				"minimapmod.history.slot." + switch (menuIndex) {
					case HistoricalMapMenu.TEMPLATE_SLOT -> "template";
					case HistoricalMapMenu.EMPTY_MAP_SLOT -> "empty_map";
					case HistoricalMapMenu.CLOCK_SLOT -> "clock";
					case HistoricalMapMenu.INK_SLOT -> "ink";
					default -> "result";
				}), mouseX, mouseY);
		}
	}

	private void ghost(GuiGraphicsExtractor graphics, int slotIndex, ItemStack icon) {
		Slot slot = menu.getSlot(slotIndex);
		if (!slot.hasItem()) {
			int x = leftPos + slot.x;
			int y = topPos + slot.y;
			graphics.fakeItem(icon, x, y);
			graphics.fill(x, y, x + 16, y + 16, 0xA08B8B8B);
		}
	}

	private static void bevel(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int topLeft,
		int bottomRight, int fill) {
		graphics.fill(x, y, x + width, y + height, fill);
		graphics.fill(x, y, x + width - 1, y + 1, topLeft);
		graphics.fill(x, y, x + 1, y + height - 1, topLeft);
		graphics.fill(x + 1, y + height - 1, x + width, y + height, bottomRight);
		graphics.fill(x + width - 1, y + 1, x + width, y + height, bottomRight);
	}

	private void uploadPreview(byte[] colors) {
		if (previewTexture == null) {
			previewTexture = new DynamicTexture(PREVIEW_TEXTURE::toString, HistoryGeometry.MAP_SIZE,
				HistoryGeometry.MAP_SIZE, true);
			minecraft.getTextureManager().register(PREVIEW_TEXTURE, previewTexture);
		}
		NativeImage image = previewTexture.getPixels();
		if (image == null) {
			return;
		}
		for (int z = 0; z < HistoryGeometry.MAP_SIZE; z++) {
			for (int x = 0; x < HistoryGeometry.MAP_SIZE; x++) {
				int packed = colors[x + z * HistoryGeometry.MAP_SIZE] & 0xFF;
				image.setPixel(x, z, packed / 4 == 0 ? 0 : MapColor.getColorFromPackedId(packed));
			}
		}
		previewTexture.upload();
	}
}
