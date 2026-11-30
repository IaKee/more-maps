package io.github.iakee.minimapmod.history;

import io.github.iakee.minimapmod.MinimapMod;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Packets of the historical map screen (T7). The client only asks; the server checks everything again
 * ({@link HistoricalMapService}).
 */
public final class HistoryPayloads {
	private HistoryPayloads() {
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> payloadType(String path) {
		return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(MinimapMod.MOD_ID, path));
	}

	/** Client → server: switch the open cartography table to the historical map screen. */
	public record OpenHistoricalScreen() implements CustomPacketPayload {
		public static final Type<OpenHistoricalScreen> TYPE = payloadType("history_open");
		public static final StreamCodec<RegistryFriendlyByteBuf, OpenHistoricalScreen> STREAM_CODEC =
			StreamCodec.unit(new OpenHistoricalScreen());

		@Override
		public Type<OpenHistoricalScreen> type() {
			return TYPE;
		}
	}

	/** Client → server: leave the historical screen and reopen the cartography table it came from (D51). */
	public record BackToTable(int containerId) implements CustomPacketPayload {
		public static final Type<BackToTable> TYPE = payloadType("history_back");
		public static final StreamCodec<RegistryFriendlyByteBuf, BackToTable> STREAM_CODEC = StreamCodec.composite(
			net.minecraft.network.codec.ByteBufCodecs.VAR_INT, BackToTable::containerId, BackToTable::new);

		@Override
		public Type<BackToTable> type() {
			return TYPE;
		}
	}

	/** Client → server: show the preview (and cost) of {@code day} for the template in the menu. */
	public record SelectDay(int containerId, long day) implements CustomPacketPayload {
		public static final Type<SelectDay> TYPE = payloadType("history_select_day");
		public static final StreamCodec<RegistryFriendlyByteBuf, SelectDay> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, SelectDay::containerId,
			ByteBufCodecs.VAR_LONG, SelectDay::day,
			SelectDay::new
		);

		@Override
		public Type<SelectDay> type() {
			return TYPE;
		}
	}

	/** Client → server: draw the historical map of {@code day}. */
	public record CreateMap(int containerId, long day) implements CustomPacketPayload {
		public static final Type<CreateMap> TYPE = payloadType("history_create");
		public static final StreamCodec<RegistryFriendlyByteBuf, CreateMap> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, CreateMap::containerId,
			ByteBufCodecs.VAR_LONG, CreateMap::day,
			CreateMap::new
		);

		@Override
		public Type<CreateMap> type() {
			return TYPE;
		}
	}

	/** Server → client: the days the player was online, most recent first (D27). */
	public record Days(int containerId, List<Long> days) implements CustomPacketPayload {
		public static final Type<Days> TYPE = payloadType("history_days");
		public static final StreamCodec<RegistryFriendlyByteBuf, Days> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, Days::containerId,
			ByteBufCodecs.VAR_LONG.apply(ByteBufCodecs.list()), Days::days,
			Days::new
		);

		public Days {
			days = List.copyOf(days);
		}

		@Override
		public Type<Days> type() {
			return TYPE;
		}
	}

	/**
	 * Server → client: preview of a day for the current template. {@code colors} has 128×128 map colors, or is
	 * empty when there is no valid template (then {@code status} says why).
	 */
	public record Preview(
		int containerId,
		long day,
		byte[] colors,
		int paintedPixels,
		boolean approximate,
		long effectiveDay,
		int inkCost,
		String status
	) implements CustomPacketPayload {
		public static final Type<Preview> TYPE = payloadType("history_preview");
		public static final StreamCodec<RegistryFriendlyByteBuf, Preview> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, Preview::containerId,
			ByteBufCodecs.VAR_LONG, Preview::day,
			ByteBufCodecs.BYTE_ARRAY, Preview::colors,
			ByteBufCodecs.VAR_INT, Preview::paintedPixels,
			ByteBufCodecs.BOOL, Preview::approximate,
			ByteBufCodecs.VAR_LONG, Preview::effectiveDay,
			ByteBufCodecs.VAR_INT, Preview::inkCost,
			ByteBufCodecs.STRING_UTF8, Preview::status,
			Preview::new
		);

		@Override
		public Type<Preview> type() {
			return TYPE;
		}
	}

	/** Server → client: outcome of a {@link CreateMap} (translation key; empty = success). */
	public record CreateResult(int containerId, String status) implements CustomPacketPayload {
		public static final Type<CreateResult> TYPE = payloadType("history_create_result");
		public static final StreamCodec<RegistryFriendlyByteBuf, CreateResult> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, CreateResult::containerId,
			ByteBufCodecs.STRING_UTF8, CreateResult::status,
			CreateResult::new
		);

		@Override
		public Type<CreateResult> type() {
			return TYPE;
		}
	}
}
