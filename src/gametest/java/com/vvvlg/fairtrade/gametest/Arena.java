package com.vvvlg.fairtrade.gametest;

import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.Blocks;

/** Helpers for building test areas high above the terrain and placing villagers in them. */
final class Arena {
	private Arena() {
	}

	/** Stone floor at base.y - 1 with empty air above; optionally a two-block glass fence around the edge. */
	static void build(ServerLevel level, BlockPos base, int half, boolean fence) {
		for (int x = -half; x <= half; x++) {
			for (int z = -half; z <= half; z++) {
				level.setBlockAndUpdate(base.offset(x, -1, z), Blocks.STONE.defaultBlockState());
				boolean edge = Math.abs(x) == half || Math.abs(z) == half;
				for (int y = 0; y <= 6; y++) {
					boolean glass = fence && edge && y <= 1;
					level.setBlockAndUpdate(base.offset(x, y, z), glass ? Blocks.GLASS.defaultBlockState() : Blocks.AIR.defaultBlockState());
				}
			}
		}
	}

	/**
	 * A villager of the given profession that has already claimed {@code jobSite}.
	 * Level 2 with some experience, so vanilla never resets its profession.
	 */
	static Villager spawnVillager(ServerLevel level, double x, double y, double z, ResourceKey<VillagerProfession> profession,
		BlockPos jobSite, ResourceKey<PoiType> poiType, boolean noAi) {
		Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
		require(villager != null, "villager not created");
		villager.snapTo(x, y, z);
		villager.setVillagerData(villager.getVillagerData().withProfession(level.registryAccess(), profession).withLevel(1));
		villager.setVillagerXp(1);
		villager.setNoAi(noAi);
		level.addFreshEntity(villager);
		villager.refreshBrain(level);
		villager.getBrain().setMemory(MemoryModuleType.JOB_SITE, GlobalPos.of(level.dimension(), jobSite));
		require(level.getPoiManager().take(type -> type.is(poiType), (type, pos) -> pos.equals(jobSite), jobSite, 1).isPresent(),
			"could not claim " + jobSite);
		require(!villager.getOffers().isEmpty(), "villager has no offers");
		return villager;
	}

	static Villager villager(MinecraftServer server, UUID id) {
		if (server.overworld().getEntity(id) instanceof Villager villager) {
			return villager;
		}

		throw new AssertionError("test villager " + id + " is gone");
	}

	static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	static void require(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
