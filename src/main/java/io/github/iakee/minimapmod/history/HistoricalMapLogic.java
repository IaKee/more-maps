package io.github.iakee.minimapmod.history;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Rules of the historical map creation (BACKLOG E8.4–E8.7, D20, D27, D29), without Minecraft types so they can be
 * unit tested. The server validates every request with {@link #validate}; the client only uses the same rules to
 * show the cost and grey out the button.
 */
public final class HistoricalMapLogic {
	private HistoricalMapLogic() {
	}

	/**
	 * Ink sacs needed to draw a historical map: the same rule as normal drawing (D29), one sac per
	 * {@code pixelsPerInkSac} painted pixels, rounded up, at least one. Blank pixels cost nothing.
	 */
	public static int inkCost(int paintedPixels, int pixelsPerInkSac) {
		if (paintedPixels <= 0 || pixelsPerInkSac <= 0) {
			return 1;
		}
		return Math.max(1, (int) ((paintedPixels + (long) pixelsPerInkSac - 1) / pixelsPerInkSac));
	}

	/** Days for the list (D27): only days the player was online, most recent first, without duplicates. */
	public static List<Long> daysForList(Collection<Long> daysOnline) {
		List<Long> days = new ArrayList<>(daysOnline.stream().distinct().toList());
		days.sort(Comparator.reverseOrder());
		return days;
	}

	/** What the slots and the chosen day look like at the moment of the request. */
	public record Request(
		long day,
		Collection<Long> daysOnline,
		boolean templateIsFilledMap,
		boolean templateHasData,
		int emptyMaps,
		int clocks,
		int inkSacs,
		int paintedPixels,
		int pixelsPerInkSac
	) {
	}

	public enum Result {
		OK,
		DAY_NOT_ALLOWED,
		MISSING_TEMPLATE,
		MISSING_EMPTY_MAP,
		MISSING_CLOCK,
		NOT_ENOUGH_INK;

		public boolean ok() {
			return this == OK;
		}

		/** Translation key shown on the screen when the request is refused. */
		public String translationKey() {
			return "minimapmod.history.error." + name().toLowerCase(java.util.Locale.ROOT);
		}
	}

	/** Checks, in the order the player would fix them, whether a historical map can be drawn. */
	public static Result validate(Request request) {
		if (!request.daysOnline().contains(request.day())) {
			return Result.DAY_NOT_ALLOWED;
		}
		if (!request.templateIsFilledMap() || !request.templateHasData()) {
			return Result.MISSING_TEMPLATE;
		}
		if (request.emptyMaps() < 1) {
			return Result.MISSING_EMPTY_MAP;
		}
		if (request.clocks() < 1) {
			return Result.MISSING_CLOCK;
		}
		if (request.inkSacs() < inkCost(request.paintedPixels(), request.pixelsPerInkSac())) {
			return Result.NOT_ENOUGH_INK;
		}
		return Result.OK;
	}
}
