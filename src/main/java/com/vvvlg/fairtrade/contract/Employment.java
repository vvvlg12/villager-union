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
 */
public record Employment(UUID employer, Optional<GlobalPos> formerJobSite, ResourceKey<VillagerProfession> profession) {
	public static final Codec<Employment> CODEC = RecordCodecBuilder.create(i -> i.group(
		DataFormat.field(),
		UUIDUtil.CODEC.fieldOf("employer").forGetter(Employment::employer),
		GlobalPos.CODEC.optionalFieldOf("former_job_site").forGetter(Employment::formerJobSite),
		ResourceKey.codec(Registries.VILLAGER_PROFESSION).optionalFieldOf("profession", VillagerProfession.NONE).forGetter(Employment::profession)
	).apply(i, (format, employer, formerJobSite, profession) -> new Employment(employer, formerJobSite, profession)));
}
