package io.github.iakee.minimapmod.waypoint;

import io.github.iakee.minimapmod.MinimapMod;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.saveddata.maps.MapBanner;

public record WaypointSyncPayload(List<MapEntry> maps) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<WaypointSyncPayload> TYPE = new CustomPacketPayload.Type<>(
		Identifier.fromNamespaceAndPath(MinimapMod.MOD_ID, "waypoint_sync")
	);

	public static final StreamCodec<RegistryFriendlyByteBuf, MapBanner> MAP_BANNER_STREAM_CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC,
		MapBanner::pos,
		DyeColor.STREAM_CODEC,
		MapBanner::color,
		ComponentSerialization.OPTIONAL_STREAM_CODEC,
		MapBanner::name,
		MapBanner::new
	);

	public static final StreamCodec<RegistryFriendlyByteBuf, MapEntry> MAP_ENTRY_STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT,
		MapEntry::mapId,
		ByteBufCodecs.STRING_UTF8,
		MapEntry::dimension,
		ByteBufCodecs.VAR_INT,
		MapEntry::centerX,
		ByteBufCodecs.VAR_INT,
		MapEntry::centerZ,
		ByteBufCodecs.BYTE,
		MapEntry::scale,
		MAP_BANNER_STREAM_CODEC.apply(ByteBufCodecs.list()),
		MapEntry::banners,
		MapEntry::new
	);

	public static final StreamCodec<RegistryFriendlyByteBuf, WaypointSyncPayload> STREAM_CODEC = StreamCodec.composite(
		MAP_ENTRY_STREAM_CODEC.apply(ByteBufCodecs.list()),
		WaypointSyncPayload::maps,
		WaypointSyncPayload::new
	);

	public WaypointSyncPayload {
		maps = List.copyOf(maps);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public record MapEntry(
		int mapId,
		String dimension,
		int centerX,
		int centerZ,
		byte scale,
		List<MapBanner> banners
	) {
		public MapEntry {
			banners = List.copyOf(banners);
		}
	}
}
