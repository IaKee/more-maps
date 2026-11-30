package io.github.iakee.minimapmod.history;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/** LEB128 variable-length integers (unsigned and zig-zag signed) for the compact history files. */
final class VarCodec {
	private VarCodec() {
	}

	static void writeVarInt(DataOutput out, int value) throws IOException {
		while ((value & ~0x7F) != 0) {
			out.writeByte((value & 0x7F) | 0x80);
			value >>>= 7;
		}
		out.writeByte(value);
	}

	static int readVarInt(DataInput in) throws IOException {
		int result = 0;
		for (int shift = 0; shift < 35; shift += 7) {
			int b = in.readUnsignedByte();
			result |= (b & 0x7F) << shift;
			if ((b & 0x80) == 0) {
				return result;
			}
		}
		throw new IOException("VarInt too long");
	}

	static void writeVarLong(DataOutput out, long value) throws IOException {
		while ((value & ~0x7FL) != 0) {
			out.writeByte((int) (value & 0x7F) | 0x80);
			value >>>= 7;
		}
		out.writeByte((int) value);
	}

	static long readVarLong(DataInput in) throws IOException {
		long result = 0;
		for (int shift = 0; shift < 70; shift += 7) {
			int b = in.readUnsignedByte();
			result |= (long) (b & 0x7F) << shift;
			if ((b & 0x80) == 0) {
				return result;
			}
		}
		throw new IOException("VarLong too long");
	}

	static void writeSignedVarLong(DataOutput out, long value) throws IOException {
		writeVarLong(out, (value << 1) ^ (value >> 63));
	}

	static long readSignedVarLong(DataInput in) throws IOException {
		long raw = readVarLong(in);
		return (raw >>> 1) ^ -(raw & 1);
	}

	/** Reads a non-negative count and rejects absurd values so a damaged file cannot trigger a huge allocation. */
	static int readCount(DataInput in, int max) throws IOException {
		int count = readVarInt(in);
		if (count < 0 || count > max) {
			throw new IOException("Invalid count " + count + " (max " + max + ")");
		}
		return count;
	}
}
