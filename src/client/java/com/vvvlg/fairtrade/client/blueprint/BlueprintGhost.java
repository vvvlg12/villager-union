package com.vvvlg.fairtrade.client.blueprint;

import com.vvvlg.fairtrade.blueprint.BlueprintMaterials;
import com.vvvlg.fairtrade.blueprint.BlueprintPlacement;
import com.vvvlg.fairtrade.blueprint.BlueprintShape;
import com.vvvlg.fairtrade.client.platform.ClientPlatform;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.network.BuildBlueprintPayload;
import com.vvvlg.fairtrade.network.GhostDonePayload;
import com.vvvlg.fairtrade.network.SharedGhostPayload;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import org.jspecify.annotations.Nullable;

/**
 * A blueprint shown in the world as a see-through ghost of its blocks, for building it by hand. First it follows
 * the crosshair (right-click puts it down, left-click turns it, sneak + right-click puts it away); then it stays,
 * and every few ticks it is checked against the world: blocks in place disappear from the ghost, missing ones stay
 * see-through, and a wrong block in the way gets a red frame. Like Litematica it can show one layer at a time, or
 * every layer up to one (Page Up, Page Down, Home); a finished layer turns to the next by itself. It lives on this
 * client; the player may show it to others (key J, {@link GhostSharing}), and sees the ghosts others show it, and a
 * player in creative mode may have it built at once.
 */
public final class BlueprintGhost {
	/** How far the ghost can be put while it follows the crosshair. */
	private static final double REACH = 48.0;
	private static final int CHECK_TICKS = 5;
	/** What makes two blocks the same for the check: the block and the way it faces, not whether a lamp is lit. */
	private static final List<Property<?>> SHAPE_PROPERTIES = List.of(BlockStateProperties.HORIZONTAL_FACING, BlockStateProperties.FACING,
		BlockStateProperties.FACING_HOPPER, BlockStateProperties.AXIS, BlockStateProperties.HORIZONTAL_AXIS, BlockStateProperties.HALF,
		BlockStateProperties.SLAB_TYPE, BlockStateProperties.DOUBLE_BLOCK_HALF, BlockStateProperties.BED_PART, BlockStateProperties.DOOR_HINGE,
		BlockStateProperties.ATTACH_FACE, BlockStateProperties.ROTATION_16, BlockStateProperties.HANGING);

	private static @Nullable BlueprintGhost current;
	/** Other players' ghosts shown to this one, by owner: see-through and checked like the own, but theirs to move. */
	private static final Map<UUID, BlueprintGhost> SHARED = new HashMap<>();

	private final Identifier id;
	/** Whose ghost it is, if another player's. */
	private @Nullable String ownerName;
	private final Component name;
	private final BlueprintShape shape;
	private final ResourceKey<Level> dimension;
	private BlockPos origin = BlockPos.ZERO;
	private Rotation rotation = Rotation.NONE;
	private boolean following = true;
	private Layers layers = Layers.ALL;
	private Direction.@Nullable Axis moveAxis;
	/** The layer shown, 0 at the ground (all of them with {@link Layers#ALL}). */
	private int layer;
	private List<Cell> missing = List.of();
	private List<Cell> wrong = List.of();
	private final LongOpenHashSet missingSolid = new LongOpenHashSet();
	/** Blocks still to do on each layer, missing or wrong, as of the last check. */
	private int[] left = new int[0];
	private int done;
	private int total;
	private boolean finishedSaid;
	private int ticks;

	private BlueprintGhost(Identifier id, Component name, BlueprintShape shape, ResourceKey<Level> dimension) {
		this.id = id;
		this.name = name;
		this.shape = shape;
		this.dimension = dimension;
	}

	/** Which layers the ghost shows. */
	public enum Layers {
		ALL,
		/** Only the current layer. */
		ONLY,
		/** Every layer up to the current one. */
		UP_TO;

		public String key() {
			return this.name().toLowerCase(Locale.ROOT);
		}

		Layers next() {
			return values()[(this.ordinal() + 1) % values().length];
		}
	}

	/** A block the ghost still wants somewhere. */
	record Cell(BlockPos pos, BlockState state, int layer) {
	}

	// ---- Showing -------------------------------------------------------------------------------------------------

	/** Shows a blueprint in the world, following the crosshair until it is put down. Replaces the one shown before. */
	public static void show(Identifier id, Component name, BlueprintShape shape) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level == null) {
			return;
		}

		current = new BlueprintGhost(id, name, shape, minecraft.level.dimension());
		current.rotation = rotationFacing(minecraft);
	}

	public static @Nullable BlueprintGhost current() {
		return current;
	}

	/** The ghost of this blueprint, if it is the one shown. */
	public static Optional<BlueprintGhost> of(Identifier id) {
		return Optional.ofNullable(current).filter(ghost -> ghost.id.equals(id));
	}

	public static void hide() {
		current = null;
	}

	/** Forgets the ghost, and the others shown to the player: it left the world. */
	public static void clear() {
		current = null;
		SHARED.clear();
		GhostSharing.clear();
	}

	/** Another player's ghost shown to this one, the same moved, or gone. */
	public static void receive(SharedGhostPayload payload) {
		if (!payload.shown()) {
			SHARED.remove(payload.owner());
			return;
		}

		BlueprintGhost before = SHARED.get(payload.owner());
		BlueprintShape shape = payload.shape().orElse(before != null && before.id.equals(payload.id()) ? before.shape : null);
		if (shape == null) {
			return;
		}

		BlueprintGhost ghost = before != null && before.id.equals(payload.id()) ? before : new BlueprintGhost(payload.id(),
			Component.translatable("fairtrade.ghost.shared_name", Component.translatableWithFallback(payload.name(), payload.name()), payload.ownerName()),
			shape, ResourceKey.create(Registries.DIMENSION, payload.dimension()));
		ghost.ownerName = payload.ownerName();
		ghost.layers = Layers.values()[Math.clamp(payload.layers(), 0, Layers.values().length - 1)];
		ghost.setLayer(payload.layer());
		ghost.placeAt(payload.origin(), payload.rotation());
		if (before != ghost) {
			SHARED.put(payload.owner(), ghost);
			Minecraft.getInstance().gui.hud.setOverlayMessage(Component.translatable("fairtrade.ghost.shared_by", payload.ownerName(),
				Component.translatableWithFallback(payload.name(), payload.name())), false);
		}
	}

	/** Other players' ghosts shown to this one, for tests. */
	public static Map<UUID, BlueprintGhost> shared() {
		return Map.copyOf(SHARED);
	}

	public Identifier id() {
		return this.id;
	}

	/** Still following the crosshair. */
	public boolean following() {
		return this.following;
	}

	/** Follows the crosshair again, to be put down somewhere else. */
	public void move() {
		this.following = true;
	}

	/** Puts the ghost down at a spot, turned: for tests, and where the player right-clicks. */
	public void placeAt(BlockPos origin, Rotation rotation) {
		this.origin = origin.immutable();
		this.rotation = rotation;
		this.following = false;
		this.check();
	}

	public BlockPos origin() {
		return this.origin;
	}

	public Rotation rotation() {
		return this.rotation;
	}

	public BlueprintPlacement placement() {
		return BlueprintPlacement.of(this.origin, this.rotation, this.shape);
	}

	/** Where a cell of the blueprint lands in the world, turned. */
	public BlockPos world(int x, int y, int z) {
		return this.placement().world(x, y, z);
	}

	/** Blocks in place, and how many the building has. */
	public int done() {
		return this.done;
	}

	public int total() {
		return this.total;
	}

	/** Blocks where the building wants another one. */
	public int wrong() {
		return this.wrong.size();
	}

	public Layers layers() {
		return this.layers;
	}

	/** The layer shown, 0 at the ground; with every layer shown, the one the plan in the book shows. */
	public int layer() {
		return this.layer;
	}

	public int height() {
		return this.shape.height();
	}

	/** Blocks still to do on a layer. */
	public int left(int layer) {
		return layer >= 0 && layer < this.left.length ? this.left[layer] : 0;
	}

	public void setLayer(int layer) {
		this.layer = Math.clamp(layer, 0, this.shape.height() - 1);
	}

	/**
	 * Shows these layers. Showing one layer or those up to one starts at the lowest layer that isn't finished, so the
	 * building goes on where it stopped.
	 */
	public void setLayers(Layers layers) {
		if (this.layers == Layers.ALL && layers != Layers.ALL) {
			for (int y = 0; y < this.left.length; y++) {
				if (this.left[y] > 0) {
					this.layer = y;
					break;
				}
			}
		}

		this.layers = layers;
	}

	/** All, only this layer, up to this layer, all again. */
	public void nextLayers() {
		this.setLayers(this.layers.next());
	}

	private boolean shows(int layer) {
		return switch (this.layers) {
			case ALL -> true;
			case ONLY -> layer == this.layer;
			case UP_TO -> layer <= this.layer;
		};
	}

	/** "all layers", "only layer 3 of 6", "layers 1 to 3 of 6". */
	public Component layersText() {
		return Component.translatable("fairtrade.ghost.layers." + this.layers.key(), this.layer + 1, this.shape.height());
	}

	/** Has the server build the blueprint where the ghost stands; it checks that the player may. */
	public void buildNow() {
		if (!this.following && ClientPlatform.INSTANCE.canSend(BuildBlueprintPayload.TYPE)) {
			ClientPlatform.INSTANCE.send(new BuildBlueprintPayload(this.id, this.origin, this.rotation, ConfigManager.get().client.animatedBuild));
		}
	}

	/** Turned so that its north side, usually the front in a blueprint, faces the player. */
	private static Rotation rotationFacing(Minecraft minecraft) {
		if (minecraft.player == null) {
			return Rotation.NONE;
		}

		return switch (minecraft.player.getDirection()) {
			case SOUTH -> Rotation.CLOCKWISE_180;
			case WEST -> Rotation.CLOCKWISE_90;
			case EAST -> Rotation.COUNTERCLOCKWISE_90;
			default -> Rotation.NONE;
		};
	}

	// ---- Every tick ----------------------------------------------------------------------------------------------

	/** Runs at the start of each client tick, before the game handles the mouse and keys. */
	public static void tick(Minecraft minecraft) {
		Map<GhostKeys.Key, Integer> presses = GhostKeys.presses();
		MaterialsPanel.tick(minecraft);
		for (BlueprintGhost shared : SHARED.values()) {
			if (minecraft.level != null && minecraft.level.dimension().equals(shared.dimension) && ++shared.ticks % CHECK_TICKS == 0) {
				shared.check();
			}
		}

		if (presses.getOrDefault(GhostKeys.Key.SHARE, 0) > 0) {
			openSharing(minecraft);
		}

		try {
			tickOwn(minecraft, presses);
		} finally {
			// Whatever happened to it, the players it is shown to see it as it is now.
			GhostSharing.sync(current);
		}
	}

	/** Key J: who sees the ghost, once it is put down. */
	private static void openSharing(Minecraft minecraft) {
		Component refusal = current == null ? Component.translatable("fairtrade.ghost.share.no_ghost")
			: current.following ? Component.translatable("fairtrade.ghost.share.not_placed")
			: !GhostSharing.available() ? Component.translatable("fairtrade.ghost.share.off") : null;
		if (refusal != null) {
			minecraft.gui.hud.setOverlayMessage(refusal, false);
		} else if (minecraft.gui.screen() == null) {
			minecraft.gui.setScreen(new ShareGhostScreen());
		}
	}

	private static void tickOwn(Minecraft minecraft, Map<GhostKeys.Key, Integer> presses) {
		BlueprintGhost ghost = current;
		if (ghost == null) {
			return;
		}

		if (minecraft.level == null || minecraft.player == null || !minecraft.level.dimension().equals(ghost.dimension)) {
			current = null;
			return;
		}

		ghost.keys(minecraft, presses);
		if (ghost.following) {
			ghost.follow(minecraft);
			if (current == null) {
				return;
			}
		}

		if (ghost.following || ++ghost.ticks % CHECK_TICKS == 0) {
			ghost.check();
		}

		if (!ghost.following && !ghost.finishedSaid && ghost.total > 0 && ghost.done == ghost.total) {
			ghost.finishedSaid = true;
			minecraft.gui.hud.setOverlayMessage(Component.translatable("fairtrade.ghost.done", ghost.name), false);
			minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F, 0.6F));
			if (ClientPlatform.INSTANCE.canSend(GhostDonePayload.TYPE)) {
				// For the advancement: the server looks at the blocks itself.
				ClientPlatform.INSTANCE.send(new GhostDonePayload(ghost.id, ghost.origin, ghost.rotation));
			}

			if (ConfigManager.get().client.hideFinishedGhost) {
				// Its work is done: the building stands.
				current = null;
			}
		}
	}

	/** The ghost's keys: layers, the next layer to build, moving it along an axis, the materials panel. */
	private void keys(Minecraft minecraft, Map<GhostKeys.Key, Integer> presses) {
		if (presses.getOrDefault(GhostKeys.Key.MATERIALS, 0) % 2 == 1) {
			MaterialsPanel.toggle();
		}

		int modes = presses.getOrDefault(GhostKeys.Key.LAYERS, 0);
		int steps = presses.getOrDefault(GhostKeys.Key.LAYER_UP, 0) - presses.getOrDefault(GhostKeys.Key.LAYER_DOWN, 0);
		boolean next = presses.getOrDefault(GhostKeys.Key.NEXT_LAYER, 0) > 0;
		for (int i = 0; i < modes; i++) {
			this.nextLayers();
		}

		if (steps != 0) {
			if (this.layers == Layers.ALL) {
				// A layer key while everything shows: one layer at a time from now on.
				this.setLayers(Layers.ONLY);
			}

			this.setLayer(this.layer + steps);
		}

		if (next) {
			this.nextLayerToBuild(minecraft);
		} else if (modes > 0 || steps != 0) {
			minecraft.gui.hud.setOverlayMessage(Component.translatable("fairtrade.ghost.layers", this.layersText()), false);
		}

		this.moveKeys(minecraft, presses);
	}

	/** Straight to the next layer still to build above this one (or the lowest, from the top), one layer shown. */
	public void nextLayerToBuild(Minecraft minecraft) {
		if (this.layers == Layers.ALL) {
			this.layers = Layers.ONLY;
		}

		int height = this.shape.height();
		for (int step = 1; step <= height; step++) {
			int candidate = (this.layer + step) % height;
			if (this.left(candidate) > 0) {
				this.layer = candidate;
				MaterialsPanel.restart();
				minecraft.gui.hud.setOverlayMessage(Component.translatable("fairtrade.ghost.layers", this.layersText()), false);
				return;
			}
		}

		minecraft.gui.hud.setOverlayMessage(Component.translatable("fairtrade.ghost.all_layers_done"), false);
	}

	/** N picks the axis (X, Y, Z, none), the arrows move the ghost along it a block at a time. */
	private void moveKeys(Minecraft minecraft, Map<GhostKeys.Key, Integer> presses) {
		int axes = presses.getOrDefault(GhostKeys.Key.MOVE_AXIS, 0);
		for (int i = 0; i < axes; i++) {
			this.moveAxis = this.moveAxis == null ? Direction.Axis.X : switch (this.moveAxis) {
				case X -> Direction.Axis.Y;
				case Y -> Direction.Axis.Z;
				case Z -> null;
			};
		}

		int moves = presses.getOrDefault(GhostKeys.Key.MOVE_PLUS, 0) + presses.getOrDefault(GhostKeys.Key.MOVE_PLUS_2, 0)
			- presses.getOrDefault(GhostKeys.Key.MOVE_MINUS, 0) - presses.getOrDefault(GhostKeys.Key.MOVE_MINUS_2, 0);
		if (moves != 0 && this.moveAxis != null && !this.following) {
			this.origin = this.origin.relative(this.moveAxis, moves);
			this.check();
		}

		if (axes > 0 || moves != 0) {
			minecraft.gui.hud.setOverlayMessage(this.moveAxis == null ? Component.translatable("fairtrade.ghost.move_off")
				: Component.translatable("fairtrade.ghost.move", this.moveAxis.getName().toUpperCase(Locale.ROOT)), false);
		}
	}

	/** Items still needed for the layers shown: what is missing there and what is in the way, the most first. */
	public List<BlueprintMaterials.Material> stillNeeded() {
		Map<Item, Integer> needed = new HashMap<>();
		for (List<Cell> cells : List.of(this.missing, this.wrong)) {
			for (Cell cell : cells) {
				if (this.shows(cell.layer())) {
					for (ItemStack stack : BlueprintMaterials.items(cell.state())) {
						needed.merge(stack.getItem(), stack.getCount(), Integer::sum);
					}
				}
			}
		}

		List<BlueprintMaterials.Material> list = new ArrayList<>();
		needed.forEach((item, count) -> list.add(new BlueprintMaterials.Material(item, count)));
		list.sort(Comparator.comparingInt(BlueprintMaterials.Material::count).reversed()
			.thenComparing(material -> material.item().getDescriptionId()));
		return list;
	}

	/** Changes when the panel should count its rows again: another blueprint, other layers. */
	String panelKey() {
		return this.id + "/" + this.layers + "/" + (this.layers == Layers.ALL ? -1 : this.layer);
	}

	public Component name() {
		return this.name;
	}

	/** The axis the arrow keys move the ghost along, null for none. */
	public Direction.@Nullable Axis moveAxis() {
		return this.moveAxis;
	}

	/** Moves with the crosshair; the use and attack buttons put it down and turn it instead of what they usually do. */
	private void follow(Minecraft minecraft) {
		HitResult hit = minecraft.player.pick(REACH, 1.0F, false);
		BlockPos target = hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK
			? block.getBlockPos().relative(block.getDirection())
			: BlockPos.containing(hit.getLocation());
		BlueprintPlacement placement = this.placement();
		this.origin = target.offset(-placement.turnedWidth() / 2, 0, -placement.turnedDepth() / 2);

		if (minecraft.gui.screen() != null) {
			return;
		}

		Options options = minecraft.options;
		while (options.keyAttack.consumeClick()) {
			this.rotation = this.rotation.getRotated(Rotation.CLOCKWISE_90);
		}

		options.keyAttack.setDown(false);
		while (options.keyUse.consumeClick()) {
			if (minecraft.player.isShiftKeyDown()) {
				current = null;
				minecraft.gui.hud.setOverlayMessage(Component.translatable("fairtrade.ghost.cancelled"), false);
				options.keyUse.setDown(false);
				return;
			}

			this.following = false;
			minecraft.gui.hud.setOverlayMessage(Component.translatable("fairtrade.ghost.placed"), false);
		}

		options.keyUse.setDown(false);
		if (this.following && this.ticks++ % 20 == 0) {
			minecraft.gui.hud.setOverlayMessage(Component.translatable("fairtrade.ghost.following"), false);
		}
	}

	/**
	 * Compares the blueprint with the world: what is in place, what is missing, what is in the way. A layer shown on
	 * its own that has just been finished gives way to the next one to do.
	 */
	private void check() {
		Minecraft minecraft = Minecraft.getInstance();
		Level level = minecraft.level;
		if (level == null) {
			return;
		}

		BlueprintPlacement placement = this.placement();
		List<Cell> missingNow = new ArrayList<>();
		List<Cell> wrongNow = new ArrayList<>();
		int[] leftNow = new int[this.shape.height()];
		this.missingSolid.clear();
		int doneNow = 0;
		int totalNow = 0;
		for (int y = 0; y < this.shape.height(); y++) {
			for (int z = 0; z < this.shape.depth(); z++) {
				for (int x = 0; x < this.shape.width(); x++) {
					BlockState state = this.shape.get(x, y, z);
					if (state == null || state.isAir()) {
						continue;
					}

					totalNow++;
					BlockState wanted = state.rotate(this.rotation);
					BlockPos pos = placement.world(x, y, z);
					BlockState there = level.getBlockState(pos);
					if (same(wanted, there)) {
						doneNow++;
						continue;
					}

					leftNow[y]++;
					if (there.isAir() || there.canBeReplaced()) {
						missingNow.add(new Cell(pos, wanted, y));
						if (wanted.isSolidRender()) {
							this.missingSolid.add(pos.asLong());
						}
					} else {
						wrongNow.add(new Cell(pos, wanted, y));
					}
				}
			}
		}

		// Another player's ghost shows the layers its owner picks.
		boolean layerFinished = !this.following && this.ownerName == null && this.layers != Layers.ALL && this.left(this.layer) > 0
			&& leftNow[this.layer] == 0;
		this.missing = missingNow;
		this.wrong = wrongNow;
		this.left = leftNow;
		this.done = doneNow;
		this.total = totalNow;
		if (layerFinished) {
			for (int y = this.layer + 1; y < leftNow.length; y++) {
				if (leftNow[y] > 0) {
					int finished = this.layer;
					this.layer = y;
					minecraft.gui.hud.setOverlayMessage(Component.translatable("fairtrade.ghost.layer_done", finished + 1, y + 1, leftNow.length), false);
					break;
				}
			}
		}
	}

	private static boolean same(BlockState wanted, BlockState there) {
		if (!there.is(wanted.getBlock())) {
			return false;
		}

		for (Property<?> property : SHAPE_PROPERTIES) {
			if (wanted.hasProperty(property) && there.hasProperty(property) && !wanted.getValue(property).equals(there.getValue(property))) {
				return false;
			}
		}

		return true;
	}

	// ---- For the drawing (GhostDrawing, which 1.21.1 has its own file of) ----------------------------------------

	/** The ghosts to draw in this level: the player's own, and those others show it here. */
	static List<BlueprintGhost> drawn(Level level) {
		List<BlueprintGhost> drawn = new ArrayList<>();
		if (current != null) {
			drawn.add(current);
		}

		for (BlueprintGhost shared : SHARED.values()) {
			if (shared.dimension.equals(level.dimension())) {
				drawn.add(shared);
			}
		}

		return drawn;
	}

	/** The lowest layer shown, and the one above the highest. */
	int shownBottom() {
		return this.layers == Layers.ONLY ? this.layer : 0;
	}

	int shownTop() {
		return this.layers == Layers.ALL ? this.shape.height() : this.layer + 1;
	}

	/** Missing blocks on the layers shown, to draw see-through. */
	List<Cell> missingShown() {
		return this.missing.stream().filter(cell -> this.shows(cell.layer())).toList();
	}

	/** Wrong blocks in the way on the layers shown, to frame in red. */
	List<Cell> wrongShown() {
		return this.wrong.stream().filter(cell -> this.shows(cell.layer())).toList();
	}

	/** A face towards this spot is hidden: a missing solid block of the ghost is drawn there. */
	boolean hidesFace(BlockPos next, int layer) {
		return this.missingSolid.contains(next.asLong()) && this.shows(layer);
	}
}
