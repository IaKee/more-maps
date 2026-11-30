package io.github.iakee.minimapmod.scales.hires;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.iakee.minimapmod.MinimapMod;
import java.nio.ByteBuffer;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.saveddata.maps.MapId;

/**
 * High-resolution pixels of one map (D52, option (c) of the design): {@code data/minimapmod/hires/<mapId>.dat}.
 * The vanilla {@code MapItemSavedData} of the same id keeps the 128x128 overview, so the map stays valid without
 * the mod. Also tracks, in memory, which 32x32 blocks changed, for the network sync.
 */
public final class HiResMapData extends SavedData {
	public static final int FORMAT_VERSION = 1;
	public static final int BLOCK = 32;

	private static final Codec<HiResMapData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Codec.INT.fieldOf("format_version").forGetter(data -> FORMAT_VERSION),
		Codec.INT.fieldOf("resolution").forGetter(HiResMapData::resolution),
		Codec.BYTE_BUFFER.fieldOf("colors").forGetter(data -> ByteBuffer.wrap(data.colors))
	).apply(instance, (format, resolution, colors) -> fromDisk(resolution, colors)));

	private final int resolution;
	private final byte[] colors;
	private final int[] blockVersions;
	private int version = 1;

	public HiResMapData(int resolution) {
		this(resolution, new byte[resolution * resolution]);
	}

	private HiResMapData(int resolution, byte[] colors) {
		this.resolution = resolution;
		this.colors = colors;
		int blocks = Math.max(1, resolution / BLOCK);
		this.blockVersions = new int[blocks * blocks];
		java.util.Arrays.fill(blockVersions, 1);
	}

	private static HiResMapData fromDisk(int resolution, ByteBuffer buffer) {
		int size = HiResLogic.isValidResolution(resolution) ? resolution : HiResLogic.VANILLA_SIZE;
		byte[] colors = new byte[size * size];
		byte[] stored = new byte[buffer.remaining()];
		buffer.get(stored);
		if (stored.length == colors.length) {
			System.arraycopy(stored, 0, colors, 0, colors.length);
		} else {
			MinimapMod.LOGGER.warn("High-resolution map data with {} bytes for resolution {}; starting blank",
				stored.length, resolution);
		}
		return new HiResMapData(size, colors);
	}

	public static SavedDataType<HiResMapData> type(MapId id, int resolution) {
		return new SavedDataType<>(
			Identifier.fromNamespaceAndPath(MinimapMod.MOD_ID, "hires/" + id.id()),
			() -> new HiResMapData(resolution),
			CODEC,
			DataFixTypes.SAVED_DATA_MAP_INDEX
		);
	}

	public static HiResMapData get(MinecraftServer server, MapId id) {
		return server.overworld().getDataStorage().get(type(id, HiResLogic.VANILLA_SIZE));
	}

	public static HiResMapData getOrCreate(MinecraftServer server, MapId id, int resolution) {
		return server.overworld().getDataStorage().computeIfAbsent(type(id, resolution));
	}

	public static void put(MinecraftServer server, MapId id, HiResMapData data) {
		server.overworld().getDataStorage().set(type(id, data.resolution), data);
	}

	public int resolution() {
		return resolution;
	}

	/** Pixels; callers that change them must call {@link #markChanged(int)}. */
	public byte[] colors() {
		return colors;
	}

	public int version() {
		return version;
	}

	public int blocksPerSide() {
		return Math.max(1, resolution / BLOCK);
	}

	public int blockVersion(int block) {
		return blockVersions[block];
	}

	public void markChanged(int pixelIndex) {
		int x = pixelIndex % resolution;
		int z = pixelIndex / resolution;
		version++;
		blockVersions[(x / BLOCK) + (z / BLOCK) * blocksPerSide()] = version;
		setDirty();
	}

	public HiResMapData copy() {
		return new HiResMapData(resolution, colors.clone());
	}
}
