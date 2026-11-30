package io.github.iakee.minimapmod.history;

import io.github.iakee.minimapmod.MinimapMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * Historical map mode of the cartography table (E8.4): template map (kept), empty map, clock and ink sacs
 * (consumed), and a take-only result slot that the server fills when the player draws a day.
 */
public final class HistoricalMapMenu extends AbstractContainerMenu {
	public static final int TEMPLATE_SLOT = 0;
	public static final int EMPTY_MAP_SLOT = 1;
	public static final int CLOCK_SLOT = 2;
	public static final int INK_SLOT = 3;
	public static final int RESULT_SLOT = 4;
	private static final int INPUT_SLOTS = 4;
	private static final int INV_SLOT_START = 5;
	private static final int USE_ROW_SLOT_END = INV_SLOT_START + 36;

	/** Layout shared with the client screen. */
	public static final int IMAGE_WIDTH = 256;
	public static final int IMAGE_HEIGHT = 226;
	public static final int INPUT_X = 186;
	public static final int INPUT_Y = 18;
	public static final int INPUT_STEP = 22;
	public static final int RESULT_X = 226;
	public static final int RESULT_Y = 51;
	public static final int INVENTORY_X = 48;
	public static final int INVENTORY_Y = 144;

	public static final MenuType<HistoricalMapMenu> TYPE = Registry.register(
		BuiltInRegistries.MENU,
		Identifier.fromNamespaceAndPath(MinimapMod.MOD_ID, "historical_map"),
		new MenuType<>(HistoricalMapMenu::new, FeatureFlags.VANILLA_SET)
	);

	private final ContainerLevelAccess access;
	private final SimpleContainer inputs = new SimpleContainer(INPUT_SLOTS) {
		@Override
		public void setChanged() {
			super.setChanged();
			HistoricalMapMenu.this.slotsChanged(this);
		}
	};
	private final SimpleContainer output = new SimpleContainer(1);

	/** Client constructor. */
	public HistoricalMapMenu(int containerId, Inventory inventory) {
		this(containerId, inventory, ContainerLevelAccess.NULL);
	}

	public HistoricalMapMenu(int containerId, Inventory inventory, ContainerLevelAccess access) {
		super(TYPE, containerId);
		this.access = access;
		addSlot(new FilteredSlot(inputs, TEMPLATE_SLOT, INPUT_X, INPUT_Y, Items.FILLED_MAP));
		addSlot(new FilteredSlot(inputs, EMPTY_MAP_SLOT, INPUT_X, INPUT_Y + INPUT_STEP, Items.MAP));
		addSlot(new FilteredSlot(inputs, CLOCK_SLOT, INPUT_X, INPUT_Y + 2 * INPUT_STEP, Items.CLOCK));
		addSlot(new FilteredSlot(inputs, INK_SLOT, INPUT_X, INPUT_Y + 3 * INPUT_STEP, Items.INK_SAC));
		addSlot(new Slot(output, 0, RESULT_X, RESULT_Y) {
			@Override
			public boolean mayPlace(ItemStack stack) {
				return false;
			}
		});
		addStandardInventorySlots(inventory, INVENTORY_X, INVENTORY_Y);
	}

	public ItemStack input(int slot) {
		return inputs.getItem(slot);
	}

	public boolean hasResult() {
		return !output.getItem(0).isEmpty();
	}

	/** Server only: consumes the inputs of a validated request and puts the new map in the result slot. */
	void finishCraft(ItemStack result, int inkCost) {
		inputs.removeItem(EMPTY_MAP_SLOT, 1);
		inputs.removeItem(CLOCK_SLOT, 1);
		inputs.removeItem(INK_SLOT, inkCost);
		output.setItem(0, result);
		broadcastChanges();
	}

	ContainerLevelAccess access() {
		return access;
	}

	@Override
	public boolean stillValid(Player player) {
		return stillValid(access, player, Blocks.CARTOGRAPHY_TABLE);
	}

	@Override
	public void removed(Player player) {
		super.removed(player);
		access.execute((level, pos) -> {
			clearContainer(player, inputs);
			clearContainer(player, output);
		});
	}

	@Override
	public ItemStack quickMoveStack(Player player, int slotIndex) {
		Slot slot = slots.get(slotIndex);
		if (!slot.hasItem()) {
			return ItemStack.EMPTY;
		}
		ItemStack stack = slot.getItem();
		ItemStack original = stack.copy();
		if (slotIndex < INV_SLOT_START) {
			if (!moveItemStackTo(stack, INV_SLOT_START, USE_ROW_SLOT_END, true)) {
				return ItemStack.EMPTY;
			}
			if (slotIndex == RESULT_SLOT) {
				slot.onQuickCraft(stack, original);
			}
		} else {
			int target = targetSlot(stack);
			if (target < 0 || !moveItemStackTo(stack, target, target + 1, false)) {
				return ItemStack.EMPTY;
			}
		}
		if (stack.isEmpty()) {
			slot.setByPlayer(ItemStack.EMPTY);
		}
		slot.setChanged();
		if (stack.getCount() == original.getCount()) {
			return ItemStack.EMPTY;
		}
		slot.onTake(player, stack);
		broadcastChanges();
		return original;
	}

	private static int targetSlot(ItemStack stack) {
		if (stack.is(Items.FILLED_MAP)) {
			return TEMPLATE_SLOT;
		}
		if (stack.is(Items.MAP)) {
			return EMPTY_MAP_SLOT;
		}
		if (stack.is(Items.CLOCK)) {
			return CLOCK_SLOT;
		}
		if (stack.is(Items.INK_SAC)) {
			return INK_SLOT;
		}
		return -1;
	}

	@Override
	public boolean canTakeItemForPickAll(ItemStack carried, Slot target) {
		return target.container != output && super.canTakeItemForPickAll(carried, target);
	}

	/** Registers the menu type (class loading does the work). */
	public static void init() {
	}

	private static final class FilteredSlot extends Slot {
		private final net.minecraft.world.item.Item item;

		FilteredSlot(Container container, int index, int x, int y, net.minecraft.world.item.Item item) {
			super(container, index, x, y);
			this.item = item;
		}

		@Override
		public boolean mayPlace(ItemStack stack) {
			return stack.is(item);
		}

		@Override
		public int getMaxStackSize() {
			return item == Items.FILLED_MAP ? 1 : super.getMaxStackSize();
		}
	}
}
