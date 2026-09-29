package com.vvvlg.fairtrade.blueprint;

import com.mojang.serialization.Dynamic;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.level.block.state.BlockState;

import org.jspecify.annotations.Nullable;

/**
 * Reads the two kinds of building files: structures saved by a structure block (.nbt) and Litematica schematics
 * (.litematic). Files from an older game version are updated by the game's own data fixer. Blocks the game doesn't
 * know (from a mod that isn't installed) become void cells.
 */
public final class BlueprintReader {
	/** Plenty for a 64-block schematic, and a limit against a broken or hostile file. */
	private static final long MAX_BYTES = 64L << 20;
	/** The data version of this game: files from before it are updated. */
	private static final int CURRENT = SharedConstants.getCurrentVersion().dataVersion().version();

	private BlueprintReader() {
	}

	/**
	 * The blocks, and what the file says about itself.
	 *
	 * @param unknown  kinds of blocks the game doesn't know, left out: from a mod that isn't installed, or a newer game version
	 */
	public record Read(BlueprintShape shape, Optional<String> name, Optional<String> author, int unknown) {
	}

	public static Read read(InputStream in, boolean litematic, int maxSize) throws IOException {
		CompoundTag tag = NbtIo.readCompressed(in, NbtAccounter.create(MAX_BYTES));
		return litematic ? litematic(tag, maxSize) : structure(tag, maxSize);
	}

	/** A structure block's file: size, palette, and the blocks it saved; cells it didn't save stay void. */
	public static Read structure(CompoundTag tag, int maxSize) {
		int version = NbtUtils.getDataVersion(tag, 500);
		if (version < CURRENT) {
			tag = DataFixTypes.STRUCTURE.updateToCurrentVersion(DataFixers.getDataFixer(), tag, version);
		}

		ListTag size = tag.getListOrEmpty("size");
		int width = size.getIntOr(0, 0);
		int height = size.getIntOr(1, 0);
		int depth = size.getIntOr(2, 0);
		checkSize(width, height, depth, maxSize);

		CompoundTag structure = tag;
		ListTag paletteTag = tag.getList("palette").orElseGet(() -> structure.getListOrEmpty("palettes").getListOrEmpty(0));
		List<@Nullable BlockState> palette = palette(paletteTag, -1);
		BlueprintShape.Builder builder = new BlueprintShape.Builder(width, height, depth);
		tag.getListOrEmpty("blocks").compoundStream().forEach(block -> {
			int index = block.getIntOr("state", -1);
			ListTag pos = block.getListOrEmpty("pos");
			int x = pos.getIntOr(0, -1);
			int y = pos.getIntOr(1, -1);
			int z = pos.getIntOr(2, -1);
			BlockState state = index >= 0 && index < palette.size() ? palette.get(index) : null;
			if (state != null && x >= 0 && y >= 0 && z >= 0 && x < width && y < height && z < depth) {
				builder.set(x, y, z, state);
			}
		});

		return new Read(builder.build(), Optional.empty(), tag.getString("author").filter(author -> !author.isBlank()), unknown(palette));
	}

	/**
	 * A Litematica schematic: one or more regions, each a box with its own palette and packed blocks, placed relative
	 * to the schematic's origin. Cells outside every region stay void.
	 */
	public static Read litematic(CompoundTag root, int maxSize) {
		int version = root.getIntOr("MinecraftDataVersion", CURRENT);
		CompoundTag regions = root.getCompoundOrEmpty("Regions");
		List<Region> boxes = new ArrayList<>();
		for (String name : regions.keySet()) {
			CompoundTag region = regions.getCompoundOrEmpty(name);
			CompoundTag position = region.getCompoundOrEmpty("Position");
			CompoundTag size = region.getCompoundOrEmpty("Size");
			int sizeX = size.getIntOr("x", 0);
			int sizeY = size.getIntOr("y", 0);
			int sizeZ = size.getIntOr("z", 0);
			if (sizeX == 0 || sizeY == 0 || sizeZ == 0) {
				continue;
			}

			boxes.add(new Region(name, region,
				LitematicMath.min(position.getIntOr("x", 0), sizeX), LitematicMath.min(position.getIntOr("y", 0), sizeY),
				LitematicMath.min(position.getIntOr("z", 0), sizeZ), Math.abs(sizeX), Math.abs(sizeY), Math.abs(sizeZ)));
		}

		if (boxes.isEmpty()) {
			throw new IllegalArgumentException("The schematic has no regions");
		}

		int minX = boxes.stream().mapToInt(Region::x).min().orElse(0);
		int minY = boxes.stream().mapToInt(Region::y).min().orElse(0);
		int minZ = boxes.stream().mapToInt(Region::z).min().orElse(0);
		int width = boxes.stream().mapToInt(box -> box.x() + box.sizeX()).max().orElse(0) - minX;
		int height = boxes.stream().mapToInt(box -> box.y() + box.sizeY()).max().orElse(0) - minY;
		int depth = boxes.stream().mapToInt(box -> box.z() + box.sizeZ()).max().orElse(0) - minZ;
		checkSize(width, height, depth, maxSize);

		int unknown = 0;
		BlueprintShape.Builder builder = new BlueprintShape.Builder(width, height, depth);
		for (Region box : boxes) {
			List<@Nullable BlockState> palette = palette(box.tag().getListOrEmpty("BlockStatePalette"), version);
			unknown += unknown(palette);
			long[] data = box.tag().getLongArray("BlockStates").orElse(new long[0]);
			int bits = LitematicMath.bits(palette.size());
			long volume = (long) box.sizeX() * box.sizeY() * box.sizeZ();
			if (data.length < LitematicMath.longs(volume, bits)) {
				throw new IllegalArgumentException("Region " + box.name() + " is cut short");
			}

			for (int y = 0; y < box.sizeY(); y++) {
				for (int z = 0; z < box.sizeZ(); z++) {
					for (int x = 0; x < box.sizeX(); x++) {
						int index = LitematicMath.get(data, bits, LitematicMath.index(x, y, z, box.sizeX(), box.sizeZ()));
						BlockState state = index < palette.size() ? palette.get(index) : null;
						// Regions shouldn't overlap; where they do, the air of one doesn't erase a block of another.
						if (state != null && (!state.isAir() || builder.isVoid(box.x() - minX + x, box.y() - minY + y, box.z() - minZ + z))) {
							builder.set(box.x() - minX + x, box.y() - minY + y, box.z() - minZ + z, state);
						}
					}
				}
			}
		}

		CompoundTag metadata = root.getCompoundOrEmpty("Metadata");
		return new Read(builder.build(), metadata.getString("Name").filter(name -> !name.isBlank()),
			metadata.getString("Author").filter(author -> !author.isBlank()), unknown);
	}

	private record Region(String name, CompoundTag tag, int x, int y, int z, int sizeX, int sizeY, int sizeZ) {
	}

	private static void checkSize(int width, int height, int depth, int maxSize) {
		if (width <= 0 || height <= 0 || depth <= 0) {
			throw new IllegalArgumentException("The building is empty");
		}

		if (width > maxSize || height > maxSize || depth > maxSize) {
			throw new IllegalArgumentException("The building is " + width + "x" + height + "x" + depth + ", the limit is " + maxSize
				+ " each way (blueprints.max_size)");
		}
	}

	/**
	 * Block states of a palette, null for blocks the game doesn't know.
	 *
	 * @param version  data version of a .litematic, whose entries are updated one by one; -1 when already current
	 */
	private static List<@Nullable BlockState> palette(ListTag entries, int version) {
		List<@Nullable BlockState> states = new ArrayList<>(entries.size());
		for (int i = 0; i < entries.size(); i++) {
			CompoundTag entry = updated(entries.getCompoundOrEmpty(i), version);
			BlockState state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK, entry);
			// 26.x writes "id"; files from before, and their data fixer, "Name".
			String name = entry.getString("id").or(() -> entry.getString("Name")).orElse("");
			// An unknown block reads as air: keep real air, leave the unknown one out.
			states.add(state.isAir() && !name.endsWith("air") ? null : state);
		}

		return states;
	}

	private static int unknown(List<@Nullable BlockState> palette) {
		return (int) palette.stream().filter(Objects::isNull).count();
	}

	/** A block state of an older game version, as this one writes it. */
	private static CompoundTag updated(CompoundTag entry, int version) {
		if (version < 0 || version >= CURRENT) {
			return entry;
		}

		Tag updated = DataFixers.getDataFixer().update(References.BLOCK_STATE, new Dynamic<>(NbtOps.INSTANCE, (Tag) entry), version, CURRENT).getValue();
		return updated instanceof CompoundTag compound ? compound : entry;
	}
}
