package com.vvvlg.fairtrade.trader;

import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.phys.AABB;

import org.jspecify.annotations.Nullable;

/** Lookups between job site blocks, professions and the villagers that own them. */
public final class Workstations {
	/** Villagers keep their job site within ~48 blocks (AcquirePoi scan range). */
	private static final double OWNER_SEARCH_RADIUS = 48.0;

	private Workstations() {
	}

	/** The profession whose job site this POI type is, e.g. lectern -> librarian. */
	public static Optional<Holder<VillagerProfession>> professionFor(Holder<PoiType> poiType) {
		return BuiltInRegistries.VILLAGER_PROFESSION.listElements()
			.filter(profession -> !profession.is(VillagerProfession.NONE) && !profession.is(VillagerProfession.NITWIT))
			.filter(profession -> profession.value().heldJobSite().test(poiType))
			.<Holder<VillagerProfession>>map(profession -> profession)
			.findFirst();
	}

	/** The loaded villager whose JOB_SITE memory points at this block, if any. */
	public static @Nullable Villager findOwner(ServerLevel level, BlockPos pos) {
		GlobalPos target = GlobalPos.of(level.dimension(), pos);
		List<Villager> owners = level.getEntitiesOfClass(
			Villager.class,
			new AABB(pos).inflate(OWNER_SEARCH_RADIUS),
			villager -> villager.getBrain().getMemory(MemoryModuleType.JOB_SITE).map(target::equals).orElse(false)
		);
		return owners.isEmpty() ? null : owners.getFirst();
	}
}
