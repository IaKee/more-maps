package io.github.iakee.minimapmod.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.iakee.minimapmod.MinimapMod;
import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

public final class ModComponents {
	public static final DataComponentType<InkState> INK_STATE = register("ink_state", InkState.CODEC);
	public static final DataComponentType<HistoricalMap> HISTORICAL = register("historical", HistoricalMap.CODEC);
	public static final DataComponentType<NightMap> NIGHT = register("night", NightMap.CODEC);

	private ModComponents() {
	}

	public static void init() {
		// Loading this class performs the registrations before modules use them.
	}

	private static <T> DataComponentType<T> register(String path, Codec<T> codec) {
		StreamCodec<RegistryFriendlyByteBuf, T> streamCodec = ByteBufCodecs.fromCodecWithRegistries(codec);
		return Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			Identifier.fromNamespaceAndPath(MinimapMod.MOD_ID, path),
			DataComponentType.<T>builder().persistent(codec).networkSynchronized(streamCodec).build()
		);
	}

	public enum MapMode {
		BLANK_DEFAULT,
		DRAWING,
		FINALIZED;

		public static final Codec<MapMode> CODEC = Codec.STRING.xmap(MapMode::valueOf, MapMode::name);
	}

	public record InkState(boolean hasQuill, int inkPixels, MapMode mode) {
		public static final Codec<InkState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.BOOL.fieldOf("has_quill").forGetter(InkState::hasQuill),
			Codec.INT.fieldOf("ink_pixels").forGetter(InkState::inkPixels),
			MapMode.CODEC.fieldOf("mode").forGetter(InkState::mode)
		).apply(instance, InkState::new));
	}

	public record HistoricalMap(long day) {
		public static final Codec<HistoricalMap> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.LONG.fieldOf("day").forGetter(HistoricalMap::day)
		).apply(instance, HistoricalMap::new));
	}

	public record LightPoint(int px, int pz, int level, int colorRgb) {
		public static final Codec<LightPoint> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.INT.fieldOf("px").forGetter(LightPoint::px),
			Codec.INT.fieldOf("pz").forGetter(LightPoint::pz),
			Codec.INT.fieldOf("level").forGetter(LightPoint::level),
			Codec.INT.fieldOf("color_rgb").forGetter(LightPoint::colorRgb)
		).apply(instance, LightPoint::new));
	}

	public record NightMap(long day, List<LightPoint> lights) {
		public static final Codec<NightMap> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.LONG.fieldOf("day").forGetter(NightMap::day),
			LightPoint.CODEC.listOf().fieldOf("lights").forGetter(NightMap::lights)
		).apply(instance, NightMap::new));

		public NightMap {
			lights = List.copyOf(lights);
		}
	}
}
