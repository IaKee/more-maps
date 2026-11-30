package io.github.iakee.minimapmod.history;

import java.util.Arrays;

/**
 * Open-addressing map from a non-negative cell key to a map color byte.
 * Not thread-safe: each instance is owned by the history IO thread (or by a test).
 */
public final class CellColorMap {
	private static final int EMPTY = -1;
	private static final float LOAD_FACTOR = 0.6F;

	private int[] keys;
	private byte[] values;
	private int size;
	private int resizeAt;

	public CellColorMap() {
		this(16);
	}

	public CellColorMap(int expected) {
		int capacity = Integer.highestOneBit(Math.max(16, (int) (expected / LOAD_FACTOR) + 1) - 1) << 1;
		allocate(capacity);
	}

	private void allocate(int capacity) {
		keys = new int[capacity];
		Arrays.fill(keys, EMPTY);
		values = new byte[capacity];
		resizeAt = (int) (capacity * LOAD_FACTOR);
	}

	public int size() {
		return size;
	}

	public boolean isEmpty() {
		return size == 0;
	}

	public boolean containsKey(int key) {
		return indexOf(key) >= 0;
	}

	/** Returns the stored color, or {@code 0} if the key is absent. */
	public byte get(int key) {
		int index = indexOf(key);
		return index >= 0 ? values[index] : 0;
	}

	public void put(int key, byte value) {
		if (key < 0) {
			throw new IllegalArgumentException("Negative cell key " + key);
		}
		int mask = keys.length - 1;
		int index = mix(key) & mask;
		while (keys[index] != EMPTY) {
			if (keys[index] == key) {
				values[index] = value;
				return;
			}
			index = (index + 1) & mask;
		}
		keys[index] = key;
		values[index] = value;
		if (++size > resizeAt) {
			rehash(keys.length << 1);
		}
	}

	public void putAll(CellColorMap other) {
		other.forEach(this::put);
	}

	public void forEach(Visitor visitor) {
		for (int i = 0; i < keys.length; i++) {
			if (keys[i] != EMPTY) {
				visitor.accept(keys[i], values[i]);
			}
		}
	}

	/** Keys in ascending order (used by the serializer for delta encoding). */
	public int[] sortedKeys() {
		int[] result = new int[size];
		int n = 0;
		for (int key : keys) {
			if (key != EMPTY) {
				result[n++] = key;
			}
		}
		Arrays.sort(result);
		return result;
	}

	public CellColorMap copy() {
		CellColorMap copy = new CellColorMap(size);
		copy.putAll(this);
		return copy;
	}

	private int indexOf(int key) {
		if (key < 0) {
			return -1;
		}
		int mask = keys.length - 1;
		int index = mix(key) & mask;
		while (keys[index] != EMPTY) {
			if (keys[index] == key) {
				return index;
			}
			index = (index + 1) & mask;
		}
		return -1;
	}

	private void rehash(int capacity) {
		int[] oldKeys = keys;
		byte[] oldValues = values;
		allocate(capacity);
		size = 0;
		for (int i = 0; i < oldKeys.length; i++) {
			if (oldKeys[i] != EMPTY) {
				put(oldKeys[i], oldValues[i]);
			}
		}
	}

	private static int mix(int key) {
		int h = key * 0x9E3779B9;
		return h ^ (h >>> 16);
	}

	@FunctionalInterface
	public interface Visitor {
		void accept(int key, byte color);
	}
}
