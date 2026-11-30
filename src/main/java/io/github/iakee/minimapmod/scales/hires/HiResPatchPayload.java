package io.github.iakee.minimapmod.scales.hires;

import io.github.iakee.minimapmod.MinimapMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server → client: one 32x32 block of a high-resolution map (H4). Coordinates are VarInts, so no 255 limit. */
public record HiResPatchPayload(int mapId, int resolution, int blockX, int blockZ, byte[] pixels)
	implements CustomPacketPayload {
	public static final Type<HiResPatchPayload> TYPE =
		new Type<>(Identifier.fromNamespaceAndPath(MinimapMod.MOD_ID, "hires_patch"));
	public static final StreamCodec<RegistryFriendlyByteBuf, HiResPatchPayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, HiResPatchPayload::mapId,
		ByteBufCodecs.VAR_INT, HiResPatchPayload::resolution,
		ByteBufCodecs.VAR_INT, HiResPatchPayload::blockX,
		ByteBufCodecs.VAR_INT, HiResPatchPayload::blockZ,
		ByteBufCodecs.byteArray(HiResMapData.BLOCK * HiResMapData.BLOCK), HiResPatchPayload::pixels,
		HiResPatchPayload::new
	);

	@Override
	public Type<HiResPatchPayload> type() {
		return TYPE;
	}

	/** Copies block ({@code blockX}, {@code blockZ}) out of {@code colors}. */
	public static byte[] extract(byte[] colors, int resolution, int blockX, int blockZ) {
		int size = HiResMapData.BLOCK;
		byte[] pixels = new byte[size * size];
		for (int z = 0; z < size; z++) {
			System.arraycopy(colors, blockX * size + (blockZ * size + z) * resolution, pixels, z * size, size);
		}
		return pixels;
	}

	/** Writes a block received with {@link #extract} into {@code colors}. */
	public static void apply(byte[] colors, int resolution, int blockX, int blockZ, byte[] pixels) {
		int size = HiResMapData.BLOCK;
		if (pixels.length != size * size || (blockX + 1) * size > resolution || (blockZ + 1) * size > resolution
			|| blockX < 0 || blockZ < 0) {
			return;
		}
		for (int z = 0; z < size; z++) {
			System.arraycopy(pixels, z * size, colors, blockX * size + (blockZ * size + z) * resolution, size);
		}
	}
}
