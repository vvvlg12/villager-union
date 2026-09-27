package com.vvvlg.fairtrade.shop;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;

import org.jspecify.annotations.Nullable;

/**
 * Everything a shop condition may look at, with the block scan shared between all conditions of a rule
 * and computed at most once.
 */
public final class ShopContext {
	private final ServerLevel level;
	private final BlockPos anchor;
	private final Holder<VillagerProfession> profession;
	private final int scanRadius;
	private final int scanHeight;
	private @Nullable List<ScannedBlock> scan;
	private @Nullable Workstation workstation;
	private @Nullable List<BlockPos> neighbours;

	public ShopContext(ServerLevel level, BlockPos anchor, Holder<VillagerProfession> profession, int scanRadius, int scanHeight) {
		this.level = level;
		this.anchor = anchor.immutable();
		this.profession = profession;
		this.scanRadius = scanRadius;
		this.scanHeight = scanHeight;
	}

	public ServerLevel level() {
		return this.level;
	}

	public BlockPos anchor() {
		return this.anchor;
	}

	public Holder<VillagerProfession> profession() {
		return this.profession;
	}

	/**
	 * Whether a decoration block at pos belongs to this shop: no other claimed workstation is closer to it. Two
	 * shops side by side can't both count the same bookshelves; a block halfway between them counts for both.
	 */
	public boolean ownsDecoration(BlockPos pos) {
		if (this.neighbours == null) {
			// Anything farther than twice the scan radius can't be closer to a scanned block than the anchor.
			this.neighbours = this.level.getPoiManager()
				.getInRange(type -> type.is(PoiTypeTags.ACQUIRABLE_JOB_SITE), this.anchor, 2 * this.scanRadius + 1, PoiManager.Occupancy.IS_OCCUPIED)
				.map(PoiRecord::getPos)
				.filter(other -> !other.equals(this.anchor))
				.toList();
		}

		double own = pos.distSqr(this.anchor);
		for (BlockPos other : this.neighbours) {
			if (pos.distSqr(other) < own) {
				return false;
			}
		}

		return true;
	}

	/** Non-air blocks around the anchor (anchor excluded), within the rule's scan box. */
	public List<ScannedBlock> scan() {
		if (this.scan == null) {
			List<ScannedBlock> blocks = new ArrayList<>();
			BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
			for (int dx = -this.scanRadius; dx <= this.scanRadius; dx++) {
				for (int dz = -this.scanRadius; dz <= this.scanRadius; dz++) {
					if (dx * dx + dz * dz > this.scanRadius * this.scanRadius) {
						continue;
					}

					for (int dy = -this.scanHeight; dy <= this.scanHeight; dy++) {
						if (dx == 0 && dy == 0 && dz == 0) {
							continue;
						}

						pos.setWithOffset(this.anchor, dx, dy, dz);
						BlockState state = this.level.getBlockState(pos);
						if (!state.isAir()) {
							blocks.add(new ScannedBlock(dx, dy, dz, state));
						}
					}
				}
			}

			this.scan = blocks;
		}

		return this.scan;
	}

	/** Whether the anchor is a job site of this profession and is claimed by some villager. */
	public Workstation workstation() {
		if (this.workstation == null) {
			this.workstation = computeWorkstation();
		}

		return this.workstation;
	}

	private Workstation computeWorkstation() {
		PoiManager poiManager = this.level.getPoiManager();
		Optional<Holder<PoiType>> type = poiManager.getType(this.anchor);
		if (type.isEmpty() || !this.profession.value().heldJobSite().test(type.get())) {
			return Workstation.MISSING;
		}

		boolean claimed = poiManager.getInChunk(t -> true, ChunkPos.containing(this.anchor), PoiManager.Occupancy.IS_OCCUPIED)
			.anyMatch(record -> record.getPos().equals(this.anchor));
		return claimed ? Workstation.CLAIMED : Workstation.UNCLAIMED;
	}

	/**
	 * Light at the brightest cell next to the anchor (above or at the sides) that isn't a full block,
	 * i.e. where a customer or the villager would stand. The anchor itself may be opaque (barrel, smoker).
	 */
	public int tradeSpotLight(boolean blockLightOnly) {
		int best = 0;
		boolean foundOpenCell = false;
		for (Direction direction : Direction.values()) {
			if (direction == Direction.DOWN) {
				continue;
			}

			BlockPos pos = this.anchor.relative(direction);
			if (this.level.getBlockState(pos).isCollisionShapeFullBlock(this.level, pos)) {
				continue;
			}

			foundOpenCell = true;
			best = Math.max(best, this.light(pos, blockLightOnly));
		}

		return foundOpenCell ? best : this.light(this.anchor.above(), blockLightOnly);
	}

	private int light(BlockPos pos, boolean blockLightOnly) {
		return blockLightOnly ? this.level.getBrightness(LightLayer.BLOCK, pos) : this.level.getMaxLocalRawBrightness(pos);
	}

	public enum Workstation {
		MISSING,
		UNCLAIMED,
		CLAIMED
	}

	/** A block at an offset from the anchor. */
	public record ScannedBlock(int dx, int dy, int dz, BlockState state) {
		public boolean within(int radius, int height) {
			return dx * dx + dz * dz <= radius * radius && Math.abs(dy) <= height;
		}

		public BlockPos pos(BlockPos anchor) {
			return anchor.offset(this.dx, this.dy, this.dz);
		}
	}
}
