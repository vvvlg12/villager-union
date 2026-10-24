import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * A small reader and writer of gzipped NBT (structure .nbt files) for the tools, without the game. Every tag keeps its
 * type, so a file read and written back is the same file. Used by the other tools in this folder (launched together:
 * `java tools/DowngradeBlueprint.java ...` finds this class next to it).
 */
public final class Nbt {
	public static final byte END = 0, BYTE = 1, SHORT = 2, INT = 3, LONG = 4, FLOAT = 5, DOUBLE = 6, BYTE_ARRAY = 7,
		STRING = 8, LIST = 9, COMPOUND = 10, INT_ARRAY = 11, LONG_ARRAY = 12;

	/** A tag: its type and value (a Map for a compound, a ListTag for a list, the boxed value or array otherwise). */
	public record Tag(byte type, Object value) {
		@SuppressWarnings("unchecked")
		public Map<String, Tag> compound() {
			return (Map<String, Tag>) this.value;
		}

		public ListTag list() {
			return (ListTag) this.value;
		}

		public String string() {
			return (String) this.value;
		}

		public static Tag of(String value) {
			return new Tag(STRING, value);
		}

		public static Tag of(int value) {
			return new Tag(INT, value);
		}
	}

	public record ListTag(byte elementType, List<Tag> items) {
	}

	private Nbt() {
	}

	/** Reads a gzipped file; the root compound's name is dropped (structures leave it empty). */
	public static Map<String, Tag> read(Path file) throws IOException {
		try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(file))))) {
			byte type = in.readByte();
			if (type != COMPOUND) {
				throw new IOException(file + ": the root is not a compound");
			}
			in.readUTF();
			return readCompound(in);
		}
	}

	public static void write(Path file, Map<String, Tag> root) throws IOException {
		try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(file))))) {
			out.writeByte(COMPOUND);
			out.writeUTF("");
			writeCompound(out, root);
		}
	}

	private static Map<String, Tag> readCompound(DataInputStream in) throws IOException {
		Map<String, Tag> map = new LinkedHashMap<>();
		while (true) {
			byte type = in.readByte();
			if (type == END) {
				return map;
			}
			String name = in.readUTF();
			map.put(name, new Tag(type, readPayload(type, in)));
		}
	}

	private static Object readPayload(byte type, DataInputStream in) throws IOException {
		switch (type) {
			case BYTE: return in.readByte();
			case SHORT: return in.readShort();
			case INT: return in.readInt();
			case LONG: return in.readLong();
			case FLOAT: return in.readFloat();
			case DOUBLE: return in.readDouble();
			case BYTE_ARRAY: {
				byte[] bytes = new byte[in.readInt()];
				in.readFully(bytes);
				return bytes;
			}
			case STRING: return in.readUTF();
			case LIST: {
				byte elementType = in.readByte();
				int size = in.readInt();
				List<Tag> items = new ArrayList<>(size);
				for (int i = 0; i < size; i++) {
					items.add(new Tag(elementType, readPayload(elementType, in)));
				}
				return new ListTag(elementType, items);
			}
			case COMPOUND: return readCompound(in);
			case INT_ARRAY: {
				int[] ints = new int[in.readInt()];
				for (int i = 0; i < ints.length; i++) {
					ints[i] = in.readInt();
				}
				return ints;
			}
			case LONG_ARRAY: {
				long[] longs = new long[in.readInt()];
				for (int i = 0; i < longs.length; i++) {
					longs[i] = in.readLong();
				}
				return longs;
			}
			default: throw new IOException("Unknown NBT tag type " + type);
		}
	}

	private static void writeCompound(DataOutputStream out, Map<String, Tag> map) throws IOException {
		for (Map.Entry<String, Tag> entry : map.entrySet()) {
			out.writeByte(entry.getValue().type());
			out.writeUTF(entry.getKey());
			writePayload(out, entry.getValue());
		}
		out.writeByte(END);
	}

	@SuppressWarnings("unchecked")
	private static void writePayload(DataOutputStream out, Tag tag) throws IOException {
		switch (tag.type()) {
			case BYTE -> out.writeByte((Byte) tag.value());
			case SHORT -> out.writeShort((Short) tag.value());
			case INT -> out.writeInt((Integer) tag.value());
			case LONG -> out.writeLong((Long) tag.value());
			case FLOAT -> out.writeFloat((Float) tag.value());
			case DOUBLE -> out.writeDouble((Double) tag.value());
			case BYTE_ARRAY -> {
				byte[] bytes = (byte[]) tag.value();
				out.writeInt(bytes.length);
				out.write(bytes);
			}
			case STRING -> out.writeUTF((String) tag.value());
			case LIST -> {
				ListTag list = tag.list();
				out.writeByte(list.items().isEmpty() ? END : list.elementType());
				out.writeInt(list.items().size());
				for (Tag item : list.items()) {
					writePayload(out, item);
				}
			}
			case COMPOUND -> writeCompound(out, (Map<String, Tag>) tag.value());
			case INT_ARRAY -> {
				int[] ints = (int[]) tag.value();
				out.writeInt(ints.length);
				for (int i : ints) {
					out.writeInt(i);
				}
			}
			case LONG_ARRAY -> {
				long[] longs = (long[]) tag.value();
				out.writeInt(longs.length);
				for (long l : longs) {
					out.writeLong(l);
				}
			}
			default -> throw new IOException("Unknown NBT tag type " + tag.type());
		}
	}

	/** The block name of a palette entry: "Name" before 26.3, "id" from it. */
	public static String blockName(Map<String, Tag> entry) {
		Tag name = entry.containsKey("Name") ? entry.get("Name") : entry.get("id");
		return name == null ? "" : name.string();
	}

	/** The properties of a palette entry ("Properties" or "properties"), empty when it has none. */
	public static Map<String, String> properties(Map<String, Tag> entry) {
		Tag tag = entry.containsKey("Properties") ? entry.get("Properties") : entry.get("properties");
		Map<String, String> result = new LinkedHashMap<>();
		if (tag != null) {
			tag.compound().forEach((key, value) -> result.put(key, value.string()));
		}
		return result;
	}
}
