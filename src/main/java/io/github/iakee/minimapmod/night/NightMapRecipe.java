package io.github.iakee.minimapmod.night;

import com.mojang.serialization.MapCodec;
import io.github.iakee.minimapmod.api.MapStateQuery;
import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.api.ModComponents.InkState;
import io.github.iakee.minimapmod.api.ModComponents.MapMode;
import io.github.iakee.minimapmod.api.ModComponents.NightMap;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * E9.1/E9.4: a finalized (or historical) map + a glow ink sac in the crafting grid gives a night map. The lights are
 * filled in by the server when the result is taken ({@code MapItem.onCraftedPostProcess}), because they come from
 * the world's light index.
 */
public final class NightMapRecipe extends CustomRecipe {
	public static final NightMapRecipe INSTANCE = new NightMapRecipe();
	public static final MapCodec<NightMapRecipe> CODEC = MapCodec.unit(INSTANCE);
	public static final StreamCodec<RegistryFriendlyByteBuf, NightMapRecipe> STREAM_CODEC = StreamCodec.unit(INSTANCE);

	@Override
	public boolean matches(CraftingInput input, Level level) {
		ItemStack map = findMap(input);
		return map != null && acceptsGlowInk(map);
	}

	/** D34: finalized or historical maps only; a drawing map or a map that is already a night map does not. */
	public static boolean acceptsGlowInk(ItemStack map) {
		if (!map.is(Items.FILLED_MAP) || MapStateQuery.isNight(map) || MapStateQuery.isDrawing(map)) {
			return false;
		}
		if (MapStateQuery.isHistorical(map)) {
			return true;
		}
		InkState state = map.get(ModComponents.INK_STATE);
		return state == null || state.mode() == MapMode.FINALIZED;
	}

	@Override
	public ItemStack assemble(CraftingInput input) {
		ItemStack map = findMap(input);
		if (map == null) {
			return ItemStack.EMPTY;
		}
		ItemStack result = map.copyWithCount(1);
		result.set(ModComponents.NIGHT, new NightMap(NightLogic.PENDING_DAY, List.of()));
		return result;
	}

	@Override
	public RecipeSerializer<NightMapRecipe> getSerializer() {
		return NightModule.NIGHT_MAP_RECIPE_SERIALIZER;
	}

	private static ItemStack findMap(CraftingInput input) {
		ItemStack map = null;
		int glowInk = 0;
		for (int slot = 0; slot < input.size(); slot++) {
			ItemStack stack = input.getItem(slot);
			if (stack.isEmpty()) {
				continue;
			}
			if (stack.is(Items.FILLED_MAP) && map == null) {
				map = stack;
			} else if (stack.is(Items.GLOW_INK_SAC)) {
				glowInk++;
			} else {
				return null;
			}
		}
		return glowInk == 1 ? map : null;
	}
}
