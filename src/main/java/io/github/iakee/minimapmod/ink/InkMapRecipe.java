package io.github.iakee.minimapmod.ink;

import com.mojang.serialization.MapCodec;
import io.github.iakee.minimapmod.api.MapStateQuery;
import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.api.ModComponents.InkState;
import io.github.iakee.minimapmod.api.ModComponents.MapMode;
import io.github.iakee.minimapmod.api.ModConfig;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

public final class InkMapRecipe extends CustomRecipe {
	public static final InkMapRecipe INSTANCE = new InkMapRecipe();
	public static final MapCodec<InkMapRecipe> CODEC = MapCodec.unit(INSTANCE);
	public static final StreamCodec<RegistryFriendlyByteBuf, InkMapRecipe> STREAM_CODEC = StreamCodec.unit(INSTANCE);

	@Override
	public boolean matches(CraftingInput input, Level level) {
		Ingredients ingredients = inspect(input);
		if (ingredients == null || MapStateQuery.isHistorical(ingredients.map()) || MapStateQuery.isNight(ingredients.map())) {
			return false;
		}
		MapItemSavedData data = MapItem.getSavedData(ingredients.map(), level);
		if (data == null || data.locked) {
			return false;
		}
		return ingredients.reload()
			? MapStateQuery.isDrawing(ingredients.map())
			: MapStateQuery.canAcceptQuill(ingredients.map());
	}

	@Override
	public ItemStack assemble(CraftingInput input) {
		Ingredients ingredients = inspect(input);
		if (ingredients == null) {
			return ItemStack.EMPTY;
		}
		ItemStack result = ingredients.map().copyWithCount(1);
		InkState oldState = result.get(ModComponents.INK_STATE);
		int oldInk = oldState == null ? 0 : Math.max(0, oldState.inkPixels());
		int charge = Math.max(0, ModConfig.get().ink().pixelsPerInkSac());
		int ink = (int) Math.min(Integer.MAX_VALUE, (long) oldInk + charge);
		result.set(ModComponents.INK_STATE, new InkState(true, ink, MapMode.DRAWING));
		result.remove(ModComponents.FINALIZED_DAY);
		return result;
	}

	@Override
	public RecipeSerializer<InkMapRecipe> getSerializer() {
		return InkModule.INK_MAP_RECIPE_SERIALIZER;
	}

	private static Ingredients inspect(CraftingInput input) {
		ItemStack map = ItemStack.EMPTY;
		int feathers = 0;
		int inkSacs = 0;
		for (int slot = 0; slot < input.size(); slot++) {
			ItemStack stack = input.getItem(slot);
			if (stack.isEmpty()) {
				continue;
			}
			if (stack.is(Items.FILLED_MAP) && map.isEmpty()) {
				map = stack;
			} else if (stack.is(Items.FEATHER)) {
				feathers++;
			} else if (stack.is(Items.INK_SAC)) {
				inkSacs++;
			} else {
				return null;
			}
		}

		if (map.isEmpty() || inkSacs != 1) {
			return null;
		}
		boolean reload = MapStateQuery.isDrawing(map);
		if ((reload && feathers != 0) || (!reload && feathers != 1)) {
			return null;
		}
		return new Ingredients(map, reload);
	}

	private record Ingredients(ItemStack map, boolean reload) {
	}
}
