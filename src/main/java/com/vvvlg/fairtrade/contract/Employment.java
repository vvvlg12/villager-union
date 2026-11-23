package com.vvvlg.fairtrade.contract;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.core.DataFormat;

import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/**
 * A signed labor contract, stored on the villager (and saved with it).
 *
 * @param employer       the player the villager follows
 * @param formerJobSite  the job site it left when hired; it won't take that one back while hired
 * @param profession     its profession when hired: a workstation it isn't allowed to take can't change it either
 * @param lastSeen       game time when the villager last saw the employer in its world; 0 until it did (old contracts)
 */
public record Employment(UUID employer, Optional<GlobalPos> formerJobSite, ResourceKey<VillagerProfession> profession, long lastSeen) {
	public static final Codec<Employment> CODEC = RecordCodecBuilder.create(i -> i.group(
		DataFormat.field(),
		UUIDUtil.CODEC.fieldOf("employer").forGetter(Employment::employer),
		GlobalPos.CODEC.optionalFieldOf("former_job_site").forGetter(Employment::formerJobSite),
		ResourceKey.codec(Registries.VILLAGER_PROFESSION).optionalFieldOf("profession", VillagerProfession.NONE).forGetter(Employment::profession),
		Codec.LONG.optionalFieldOf("last_seen", 0L).forGetter(Employment::lastSeen)
	).apply(i, (format, employer, formerJobSite, profession, lastSeen) -> new Employment(employer, formerJobSite, profession, lastSeen)));

	public Employment(UUID employer, Optional<GlobalPos> formerJobSite, ResourceKey<VillagerProfession> profession) {
		this(employer, formerJobSite, profession, 0L);
	}

	public Employment seenAt(long time) {
		return new Employment(this.employer, this.formerJobSite, this.profession, time);
	}

	public boolean lapsed(long now, int absentDays) {
		return ContractMath.lapsed(this.lastSeen, now, absentDays);
	}
}
