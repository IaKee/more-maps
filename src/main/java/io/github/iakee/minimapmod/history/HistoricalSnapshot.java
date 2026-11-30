package io.github.iakee.minimapmod.history;

import java.util.Arrays;

/**
 * Map content at the end of a game day.
 *
 * @param colors        128×128 map color bytes, row-major ({@code x + z * 128}), same encoding as
 *                      {@code MapItemSavedData.colors}; {@code 0} means never drawn
 * @param paintedPixels number of non-zero entries in {@code colors}
 * @param approximate   {@code true} if the requested day was compacted, so the content is the end of its week or
 *                      month ({@code effectiveDay}) and not the end of the requested day
 * @param requestedDay  day passed to the query
 * @param effectiveDay  day whose end-of-day state the colors represent
 */
public record HistoricalSnapshot(
	byte[] colors,
	int paintedPixels,
	boolean approximate,
	long requestedDay,
	long effectiveDay
) {
	public HistoricalSnapshot {
		if (colors.length != HistoryGeometry.MAP_PIXELS) {
			throw new IllegalArgumentException("Expected " + HistoryGeometry.MAP_PIXELS + " colors");
		}
	}

	public static HistoricalSnapshot empty(long day) {
		return new HistoricalSnapshot(new byte[HistoryGeometry.MAP_PIXELS], 0, false, day, day);
	}

	public byte color(int x, int z) {
		return colors[x + z * HistoryGeometry.MAP_SIZE];
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof HistoricalSnapshot that
			&& paintedPixels == that.paintedPixels
			&& approximate == that.approximate
			&& requestedDay == that.requestedDay
			&& effectiveDay == that.effectiveDay
			&& Arrays.equals(colors, that.colors);
	}

	@Override
	public int hashCode() {
		return Arrays.hashCode(colors) * 31 + Long.hashCode(effectiveDay);
	}

	@Override
	public String toString() {
		return "HistoricalSnapshot[painted=" + paintedPixels + ", approximate=" + approximate
			+ ", requestedDay=" + requestedDay + ", effectiveDay=" + effectiveDay + "]";
	}
}
