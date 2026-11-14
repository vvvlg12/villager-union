package com.vvvlg.fairtrade.laws;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.entity.BellBlockEntity;

/**
 * A villager keeps to its village's bell. Vanilla has it remember one bell (its meeting point) and look for another
 * only once it has forgotten that one, which it does only when it walks close to where the bell stood: a bell moved
 * left the village's far villagers remembering an empty spot, so the mod saw no one round the new bell, and a new bell
 * was found only by a villager standing right by it. Here, every few seconds, a villager whose bell is gone forgets it,
 * and a villager with no bell takes the nearest one within laws.bell_search_radius. A villager whose bell still stands
 * keeps it: a second bell put up nearby doesn't lure a village away.
 */
public final class BellLink {
	/** Ticks between two looks of one villager; spread over villagers by their ids. */
	private static final int CHECK_TICKS = 100;

	private BellLink() {
	}

	public static void tick(Villager villager, ServerLevel level) {
		FairTradeConfig config = ConfigManager.get();
		if (!config.enabled || !config.laws.enabled || (level.getGameTime() + villager.getId()) % CHECK_TICKS != 0L || villager.isBaby()) {
			return;
		}

		Optional<GlobalPos> remembered = villager.getBrain().getMemory(MemoryModuleType.MEETING_POINT);
		if (remembered.isPresent()) {
			GlobalPos bell = remembered.get();
			if (!bell.dimension().equals(level.dimension()) || !level.isLoaded(bell.pos()) || level.getBlockEntity(bell.pos()) instanceof BellBlockEntity) {
				return;
			}

			villager.getBrain().eraseMemory(MemoryModuleType.MEETING_POINT);
		}

		Optional<BlockPos> nearest = level.getPoiManager().findClosest(type -> type.is(PoiTypes.MEETING), villager.blockPosition(),
			config.laws.bellSearchRadius, PoiManager.Occupancy.ANY);
		if (nearest.isPresent() && level.getBlockEntity(nearest.get()) instanceof BellBlockEntity) {
			villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), nearest.get()));
		}
	}
}
