package io.github.iakee.minimapmod.history;

import java.util.regex.Pattern;

/**
 * A 512×512-block region of a dimension. {@code dimension} is the dimension identifier ({@code namespace:path}).
 */
public record RegionKey(String dimension, int x, int z) {
	private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]+");
	private static final Pattern PATH = Pattern.compile("[a-z0-9_.-]+(/[a-z0-9_.-]+)*");

	public RegionKey {
		if (!isValidDimension(dimension)) {
			throw new IllegalArgumentException("Invalid dimension id " + dimension);
		}
	}

	public static boolean isValidDimension(String dimension) {
		if (dimension == null) {
			return false;
		}
		int colon = dimension.indexOf(':');
		if (colon <= 0) {
			return false;
		}
		String namespace = dimension.substring(0, colon);
		String path = dimension.substring(colon + 1);
		if (!NAMESPACE.matcher(namespace).matches() || !PATH.matcher(path).matches()) {
			return false;
		}
		for (String segment : (namespace + "/" + path).split("/")) {
			if (segment.equals(".") || segment.equals("..")) {
				return false;
			}
		}
		return true;
	}
}
