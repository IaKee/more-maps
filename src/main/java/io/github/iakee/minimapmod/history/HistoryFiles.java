package io.github.iakee.minimapmod.history;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.Inflater;

/**
 * File layout and crash-safe IO of the history directory.
 *
 * <p>Every file is a container: {@code int magic, byte version, int rawLength, int crc32(raw), deflate(raw)}.
 * Writes go to {@code <name>.tmp}, are forced to disk and then atomically moved over the target, so a crash leaves
 * either the old or the new file, never a mix. A file that fails validation is renamed to
 * {@code <name>.corrupt-<millis>} and treated as missing.
 */
final class HistoryFiles {
	static final int REGION_MAGIC = 0x4D4D4852; // "MMHR"
	static final int PRESENCE_MAGIC = 0x4D4D4850; // "MMHP"
	static final int META_MAGIC = 0x4D4D484D; // "MMHM"
	static final int VERSION = 1;
	static final String REGIONS_DIR = "regions";
	static final String REGION_EXTENSION = ".mmh";
	static final String TMP_SUFFIX = ".tmp";
	private static final int HEADER_BYTES = 13;
	private static final int MAX_RAW_BYTES = 256 << 20;
	private static final Pattern REGION_FILE = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\" + REGION_EXTENSION);

	private final Path root;

	HistoryFiles(Path root) {
		this.root = root;
	}

	Path root() {
		return root;
	}

	Path presencePath() {
		return root.resolve("presence.dat");
	}

	Path metaPath() {
		return root.resolve("meta.dat");
	}

	Path regionPath(RegionKey key) {
		int colon = key.dimension().indexOf(':');
		Path dir = root.resolve(REGIONS_DIR).resolve(key.dimension().substring(0, colon));
		for (String segment : key.dimension().substring(colon + 1).split("/")) {
			dir = dir.resolve(segment);
		}
		return dir.resolve("r." + key.x() + "." + key.z() + REGION_EXTENSION);
	}

	/** Region files on disk, recovered from their paths. */
	List<RegionKey> listRegions() throws IOException {
		Path regions = root.resolve(REGIONS_DIR);
		List<RegionKey> result = new ArrayList<>();
		if (!Files.isDirectory(regions)) {
			return result;
		}
		try (Stream<Path> stream = Files.walk(regions)) {
			for (Path path : (Iterable<Path>) stream::iterator) {
				RegionKey key = regionKeyOf(regions, path);
				if (key != null) {
					result.add(key);
				}
			}
		}
		return result;
	}

	private static RegionKey regionKeyOf(Path regions, Path path) {
		Matcher matcher = REGION_FILE.matcher(path.getFileName().toString());
		if (!matcher.matches() || !Files.isRegularFile(path)) {
			return null;
		}
		Path relative = regions.relativize(path.getParent());
		if (relative.getNameCount() < 2) {
			return null;
		}
		StringBuilder dimension = new StringBuilder(relative.getName(0).toString()).append(':');
		for (int i = 1; i < relative.getNameCount(); i++) {
			if (i > 1) {
				dimension.append('/');
			}
			dimension.append(relative.getName(i));
		}
		try {
			return new RegionKey(dimension.toString(), Integer.parseInt(matcher.group(1)),
				Integer.parseInt(matcher.group(2)));
		} catch (IllegalArgumentException exception) {
			return null;
		}
	}

	/** Sizes of every history file; deletes leftover temporary files of an interrupted write. */
	Map<Path, Long> scanSizes() throws IOException {
		Map<Path, Long> sizes = new HashMap<>();
		if (!Files.isDirectory(root)) {
			return sizes;
		}
		try (Stream<Path> stream = Files.walk(root)) {
			for (Path path : (Iterable<Path>) stream::iterator) {
				if (!Files.isRegularFile(path)) {
					continue;
				}
				String name = path.getFileName().toString();
				if (name.endsWith(TMP_SUFFIX)) {
					Files.deleteIfExists(path);
				} else if (!name.contains(".corrupt-")) {
					sizes.put(path, Files.size(path));
				}
			}
		}
		return sizes;
	}

	/** File content, or {@code null} if it does not exist. */
	byte[] readIfExists(Path path) throws IOException {
		try {
			return Files.readAllBytes(path);
		} catch (NoSuchFileException exception) {
			return null;
		}
	}

	void writeAtomic(Path target, byte[] bytes) throws IOException {
		Files.createDirectories(target.getParent());
		Path tmp = target.resolveSibling(target.getFileName() + TMP_SUFFIX);
		try (FileChannel channel = FileChannel.open(tmp, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
			StandardOpenOption.TRUNCATE_EXISTING)) {
			ByteBuffer buffer = ByteBuffer.wrap(bytes);
			while (buffer.hasRemaining()) {
				channel.write(buffer);
			}
			channel.force(true);
		}
		IOException last = null;
		for (int attempt = 0; attempt < 5; attempt++) {
			try {
				try {
					Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
				} catch (AtomicMoveNotSupportedException exception) {
					Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
				}
				return;
			} catch (IOException exception) {
				// Windows may briefly lock the target (antivirus, indexer); retry before giving up.
				last = exception;
				try {
					Thread.sleep(20L << attempt);
				} catch (InterruptedException interrupted) {
					Thread.currentThread().interrupt();
					break;
				}
			}
		}
		Files.deleteIfExists(tmp);
		throw last;
	}

	boolean exists(Path path) {
		return Files.isRegularFile(path);
	}

	void delete(Path path) throws IOException {
		Files.deleteIfExists(path);
	}

	/** Moves a damaged file aside so it is neither loaded again nor overwritten. Returns the new path. */
	Path quarantine(Path path) throws IOException {
		Path target = path.resolveSibling(path.getFileName() + ".corrupt-" + System.currentTimeMillis());
		Files.move(path, target, StandardCopyOption.REPLACE_EXISTING);
		return target;
	}

	@FunctionalInterface
	interface PayloadWriter {
		void write(DataOutputStream out) throws IOException;
	}

	static byte[] encode(int magic, PayloadWriter writer) throws IOException {
		ByteArrayOutputStream raw = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(raw)) {
			writer.write(out);
		}
		byte[] payload = raw.toByteArray();
		CRC32 crc = new CRC32();
		crc.update(payload);

		ByteArrayOutputStream file = new ByteArrayOutputStream(payload.length / 2 + HEADER_BYTES);
		DataOutputStream header = new DataOutputStream(file);
		header.writeInt(magic);
		header.writeByte(VERSION);
		header.writeInt(payload.length);
		header.writeInt((int) crc.getValue());
		header.flush();
		Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION);
		try (DeflaterOutputStream deflate = new DeflaterOutputStream(file, deflater)) {
			deflate.write(payload);
		} finally {
			deflater.end();
		}
		return file.toByteArray();
	}

	/** Validates the container and returns a stream over the raw payload. */
	static DataInputStream decode(int magic, byte[] bytes) throws IOException {
		if (bytes.length < HEADER_BYTES) {
			throw new IOException("Truncated history file (" + bytes.length + " bytes)");
		}
		ByteBuffer header = ByteBuffer.wrap(bytes, 0, HEADER_BYTES);
		int fileMagic = header.getInt();
		if (fileMagic != magic) {
			throw new IOException(String.format("Bad magic %08x (expected %08x)", fileMagic, magic));
		}
		int version = header.get() & 0xFF;
		if (version > VERSION) {
			throw new IOException("Unsupported history file version " + version);
		}
		int rawLength = header.getInt();
		int expectedCrc = header.getInt();
		if (rawLength < 0 || rawLength > MAX_RAW_BYTES) {
			throw new IOException("Invalid payload length " + rawLength);
		}
		byte[] payload = new byte[rawLength];
		Inflater inflater = new Inflater();
		try {
			inflater.setInput(bytes, HEADER_BYTES, bytes.length - HEADER_BYTES);
			int read = 0;
			while (read < rawLength) {
				int n = inflater.inflate(payload, read, rawLength - read);
				if (n == 0 && (inflater.finished() || inflater.needsInput() || inflater.needsDictionary())) {
					break;
				}
				read += n;
			}
			if (read != rawLength || !inflater.finished()) {
				throw new EOFException("Truncated or oversized history payload");
			}
		} catch (DataFormatException exception) {
			throw new IOException("Corrupt history payload", exception);
		} finally {
			inflater.end();
		}
		CRC32 crc = new CRC32();
		crc.update(payload);
		if ((int) crc.getValue() != expectedCrc) {
			throw new IOException("History file checksum mismatch");
		}
		return new DataInputStream(new ByteArrayInputStream(payload));
	}
}
