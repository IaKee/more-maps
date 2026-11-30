package io.github.iakee.minimapmod.waypoint;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Objects;

public record BannerPosKey(String dimension, int x, int y, int z) implements Comparable<BannerPosKey> {
	public static final Codec<BannerPosKey> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Codec.STRING.fieldOf("dimension").forGetter(BannerPosKey::dimension),
		Codec.INT.fieldOf("x").forGetter(BannerPosKey::x),
		Codec.INT.fieldOf("y").forGetter(BannerPosKey::y),
		Codec.INT.fieldOf("z").forGetter(BannerPosKey::z)
	).apply(instance, BannerPosKey::new));

	public BannerPosKey {
		Objects.requireNonNull(dimension, "dimension");
	}

	public String vanillaBannerId() {
		return "banner-" + this.x + "," + this.y + "," + this.z;
	}

	@Override
	public int compareTo(BannerPosKey other) {
		int dimCompare = this.dimension.compareTo(other.dimension);
		if (dimCompare != 0) {
			return dimCompare;
		}
		int xCompare = Integer.compare(this.x, other.x);
		if (xCompare != 0) {
			return xCompare;
		}
		int yCompare = Integer.compare(this.y, other.y);
		if (yCompare != 0) {
			return yCompare;
		}
		return Integer.compare(this.z, other.z);
	}
}
