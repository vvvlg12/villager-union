package com.vvvlg.fairtrade.jobsite;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.core.DataFormat;

import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;

/**
 * What the mod knows about one workstation. Tied to the block that was there when it was written: another block at
 * the same spot (the workstation was broken and something else put there) makes the record void.
 *
 * @param owner     the player who placed it, who owns the shop around it; empty for a village's own workstations
 * @param ownerName their name at the time, for messages while they are offline
 * @param bound     the villager sent here with the ledger; no other villager takes this workstation
 */
public record JobSite(BlockPos pos, Identifier block, Optional<UUID> owner, String ownerName, Optional<UUID> bound) {
	public static final Codec<JobSite> CODEC = RecordCodecBuilder.create(i -> i.group(
		BlockPos.CODEC.fieldOf("pos").forGetter(JobSite::pos),
		Identifier.CODEC.fieldOf("block").forGetter(JobSite::block),
		UUIDUtil.CODEC.optionalFieldOf("owner").forGetter(JobSite::owner),
		Codec.STRING.optionalFieldOf("owner_name", "").forGetter(JobSite::ownerName),
		UUIDUtil.CODEC.optionalFieldOf("bound").forGetter(JobSite::bound),
		DataFormat.field()
	).apply(i, (pos, block, owner, ownerName, bound, format) -> new JobSite(pos, block, owner, ownerName, bound)));

	public JobSite {
		pos = pos.immutable();
	}

	public boolean isOwner(UUID player) {
		return this.owner.map(player::equals).orElse(false);
	}

	public boolean isBoundTo(UUID villager) {
		return this.bound.map(villager::equals).orElse(false);
	}

	public JobSite withBound(Optional<UUID> villager) {
		return new JobSite(this.pos, this.block, this.owner, this.ownerName, villager);
	}

	/** Nothing left worth keeping. */
	public boolean isEmpty() {
		return this.owner.isEmpty() && this.bound.isEmpty();
	}
}
