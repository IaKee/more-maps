package io.github.iakee.minimapmod.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.iakee.minimapmod.MinimapMod;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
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
	/** Game day ({@code dayTime / 24000}) on which the map was finalized (D45). Removed when it draws again. */
	public static final DataComponentType<Long> FINALIZED_DAY = register("finalized_day", Codec.LONG);
	/** Death locations written on this copy of the map (D40). Never stored in the shared {@code MapId} data. */
	public static final DataComponentType<DeathMarkers> DEATH_MARKERS = register("death_markers", DeathMarkers.CODEC);
	/** Marks a map whose pixels live in the mod's high-resolution data (D52); the value is the side in pixels. */
	public static final DataComponentType<HiResMap> HIRES = register("hires", HiResMap.CODEC);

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

	/** One death location: {@code dimension} is the level id, {@code day} the game day of the death. */
	public record DeathMarker(UUID deathId, UUID owner, String ownerName, String dimension, int x, int y, int z,
		long day) {
		public static final Codec<DeathMarker> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			UUIDUtil.CODEC.fieldOf("death_id").forGetter(DeathMarker::deathId),
			UUIDUtil.CODEC.fieldOf("owner").forGetter(DeathMarker::owner),
			Codec.STRING.fieldOf("owner_name").forGetter(DeathMarker::ownerName),
			Codec.STRING.fieldOf("dimension").forGetter(DeathMarker::dimension),
			Codec.INT.fieldOf("x").forGetter(DeathMarker::x),
			Codec.INT.fieldOf("y").forGetter(DeathMarker::y),
			Codec.INT.fieldOf("z").forGetter(DeathMarker::z),
			Codec.LONG.fieldOf("day").forGetter(DeathMarker::day)
		).apply(instance, DeathMarker::new));
	}

	public record DeathMarkers(List<DeathMarker> markers) {
		public static final DeathMarkers EMPTY = new DeathMarkers(List.of());
		public static final Codec<DeathMarkers> CODEC = DeathMarker.CODEC.listOf()
			.xmap(DeathMarkers::new, DeathMarkers::markers);

		public DeathMarkers {
			markers = List.copyOf(markers);
		}
	}

	public record HiResMap(int resolution) {
		public static final Codec<HiResMap> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.INT.fieldOf("resolution").forGetter(HiResMap::resolution)
		).apply(instance, HiResMap::new));
	}
}
