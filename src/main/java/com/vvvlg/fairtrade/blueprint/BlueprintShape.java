package com.vvvlg.fairtrade.blueprint;

import io.netty.buffer.ByteBuf;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import org.jspecify.annotations.Nullable;

/**
 * The blocks of a blueprint: a box of cells, each one a block of the palette or {@link #VOID}, a cell the blueprint
 * says nothing about (outside every region of a .litematic, or left out of a structure: structures of 26.x leave all
 * air out). Air in a .litematic is a block like any other. Cells go x first, then z, then y.
 */
public final class BlueprintShape {
	public static final int VOID = -1;

	/** Sizes, palette, then the cells as runs of the same value: much of a building is air. */
	public static final StreamCodec<RegistryFriendlyByteBuf, BlueprintShape> STREAM_CODEC = StreamCodec.of(BlueprintShape::write, BlueprintShape::read);
	private static final StreamCodec<ByteBuf, BlockState> STATE_CODEC = ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY);

	private final int width;
	private final int height;
	private final int depth;
	private final List<BlockState> palette;
	private final int[] cells;

	private BlueprintShape(int width, int height, int depth, List<BlockState> palette, int[] cells) {
		this.width = width;
		this.height = height;
		this.depth = depth;
		this.palette = List.copyOf(palette);
		this.cells = cells;
	}

	public int width() {
		return this.width;
	}

	public int height() {
		return this.height;
	}

	public int depth() {
		return this.depth;
	}

	public Vec3i size() {
		return new Vec3i(this.width, this.height, this.depth);
	}

	public boolean contains(int x, int y, int z) {
		return x >= 0 && y >= 0 && z >= 0 && x < this.width && y < this.height && z < this.depth;
	}

	/** The block at (x, y, z), null for a void cell or outside the box. */
	public @Nullable BlockState get(int x, int y, int z) {
		if (!this.contains(x, y, z)) {
			return null;
		}

		int value = this.cells[(y * this.depth + z) * this.width + x];
		return value == VOID ? null : this.palette.get(value);
	}

	/** Blocks that aren't air. */
	public int blockCount() {
		int count = 0;
		for (int value : this.cells) {
			if (value != VOID && !this.palette.get(value).isAir()) {
				count++;
			}
		}

		return count;
	}

	/** How many cells hold each block, air and void left out. */
	public Map<BlockState, Integer> counts() {
		int[] perPalette = new int[this.palette.size()];
		for (int value : this.cells) {
			if (value != VOID) {
				perPalette[value]++;
			}
		}

		Map<BlockState, Integer> counts = new HashMap<>();
		for (int i = 0; i < perPalette.length; i++) {
			BlockState state = this.palette.get(i);
			if (perPalette[i] > 0 && !state.isAir()) {
				counts.merge(state, perPalette[i], Integer::sum);
			}
		}

		return counts;
	}

	/** The first cell (lowest layer first) whose block matches. */
	public Optional<BlockPos> find(Predicate<BlockState> test) {
		for (int y = 0; y < this.height; y++) {
			for (int z = 0; z < this.depth; z++) {
				for (int x = 0; x < this.width; x++) {
					BlockState state = this.get(x, y, z);
					if (state != null && test.test(state)) {
						return Optional.of(new BlockPos(x, y, z));
					}
				}
			}
		}

		return Optional.empty();
	}

	/** Every distinct block, air included, for looking through it. */
	public List<BlockState> palette() {
		return this.palette;
	}

	private static void write(RegistryFriendlyByteBuf buf, BlueprintShape shape) {
		buf.writeVarInt(shape.width);
		buf.writeVarInt(shape.height);
		buf.writeVarInt(shape.depth);
		buf.writeVarInt(shape.palette.size());
		for (BlockState state : shape.palette) {
			STATE_CODEC.encode(buf, state);
		}

		int i = 0;
		while (i < shape.cells.length) {
			int value = shape.cells[i];
			int run = 1;
			while (i + run < shape.cells.length && shape.cells[i + run] == value) {
				run++;
			}

			buf.writeVarInt(value + 1);
			buf.writeVarInt(run);
			i += run;
		}
	}

	private static BlueprintShape read(RegistryFriendlyByteBuf buf) {
		int width = buf.readVarInt();
		int height = buf.readVarInt();
		int depth = buf.readVarInt();
		long volume = (long) width * height * depth;
		if (width <= 0 || height <= 0 || depth <= 0 || volume > Builder.MAX_VOLUME) {
			throw new IllegalArgumentException("Blueprint of " + width + "x" + height + "x" + depth);
		}

		int paletteSize = buf.readVarInt();
		List<BlockState> palette = new ArrayList<>(paletteSize);
		for (int i = 0; i < paletteSize; i++) {
			palette.add(STATE_CODEC.decode(buf));
		}

		int[] cells = new int[(int) volume];
		int i = 0;
		while (i < cells.length) {
			int value = readCell(buf, paletteSize);
			int run = buf.readVarInt();
			if (run <= 0 || i + run > cells.length) {
				throw new IllegalArgumentException("Blueprint cells overrun");
			}

			Arrays.fill(cells, i, i + run, value);
			i += run;
		}

		return new BlueprintShape(width, height, depth, palette, cells);
	}

	private static int readCell(FriendlyByteBuf buf, int paletteSize) {
		int value = buf.readVarInt() - 1;
		if (value < VOID || value >= paletteSize) {
			throw new IllegalArgumentException("Blueprint cell " + value + " outside a palette of " + paletteSize);
		}

		return value;
	}

	/** Collects blocks into a shape; cells never set stay void. */
	public static final class Builder {
		/** No blueprint is bigger than 64 blocks each way. */
		public static final long MAX_VOLUME = 64L * 64L * 64L;

		private final int width;
		private final int height;
		private final int depth;
		private final List<BlockState> palette = new ArrayList<>();
		private final Map<BlockState, Integer> indices = new HashMap<>();
		private final int[] cells;

		public Builder(int width, int height, int depth) {
			if (width <= 0 || height <= 0 || depth <= 0 || (long) width * height * depth > MAX_VOLUME) {
				throw new IllegalArgumentException("Blueprint of " + width + "x" + height + "x" + depth);
			}

			this.width = width;
			this.height = height;
			this.depth = depth;
			this.cells = new int[width * height * depth];
			Arrays.fill(this.cells, VOID);
		}

		public void set(int x, int y, int z, BlockState state) {
			if (x < 0 || y < 0 || z < 0 || x >= this.width || y >= this.height || z >= this.depth) {
				throw new IllegalArgumentException("Block at " + x + "," + y + "," + z + " outside " + this.width + "x" + this.height + "x" + this.depth);
			}

			int index = this.indices.computeIfAbsent(state, added -> {
				this.palette.add(added);
				return this.palette.size() - 1;
			});
			this.cells[(y * this.depth + z) * this.width + x] = index;
		}

		/** Nothing set here yet. */
		public boolean isVoid(int x, int y, int z) {
			return this.cells[(y * this.depth + z) * this.width + x] == VOID;
		}

		public BlueprintShape build() {
			return new BlueprintShape(this.width, this.height, this.depth, this.palette, this.cells);
		}
	}
}
