package io.github.iakee.minimapmod.client.map;

import net.minecraft.world.item.ItemStack;

/**
 * The map item being prepared for rendering. {@code MapRenderer.extractRenderState} only receives the {@code MapId},
 * but night maps and death markers live on the item, so the callers that know the item (hand, item frame, HUD)
 * set it here around that call.
 */
public final class MapStackContext {
	private static final ThreadLocal<ItemStack> STACK = new ThreadLocal<>();

	private MapStackContext() {
	}

	public static void set(ItemStack stack) {
		STACK.set(stack);
	}

	public static void clear() {
		STACK.remove();
	}

	public static ItemStack get() {
		ItemStack stack = STACK.get();
		return stack == null ? ItemStack.EMPTY : stack;
	}
}
