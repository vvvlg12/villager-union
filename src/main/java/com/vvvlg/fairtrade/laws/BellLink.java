package com.vvvlg.fairtrade.laws;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.trust.VillageTrust;
import com.vvvlg.fairtrade.union.Union;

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
 *
 * <p>The villager also remembers the bell it had ({@link #FORMER_BELL}): once it has another, what the union held
 * against players at the old one and the village's trust in them go along to the new one ({@link Union#carry},
 * {@link VillageTrust#carry}), so breaking the bell and putting up a new one doesn't wipe the slate.
 */
public final class BellLink {
	/** Ticks between two looks of one villager; spread over villagers by their ids. */
	private static final int CHECK_TICKS = 100;
	/** On a villager: the bell it last had (saved), to bring its union along to the next one. */
	private static final Attachment<GlobalPos> FORMER_BELL = Platform.INSTANCE.attachment(FairTrade.id("former_bell"), GlobalPos.CODEC);

	private BellLink() {
	}

	/** Loads the class, so its attachment is known while the game starts (see FairTrade.init). */
	public static void init() {
	}

	public static void tick(Villager villager, ServerLevel level) {
		FairTradeConfig config = ConfigManager.get();
		if (!config.enabled || !config.laws.enabled || (level.getGameTime() + villager.getId()) % CHECK_TICKS != 0L || villager.isBaby()) {
			return;
		}

		Optional<GlobalPos> remembered = villager.getBrain().getMemory(MemoryModuleType.MEETING_POINT);
		if (remembered.isPresent()) {
			GlobalPos bell = remembered.get();
			if (!bell.dimension().equals(level.dimension()) || !level.isLoaded(bell.pos())) {
				return;
			}

			if (level.getBlockEntity(bell.pos()) instanceof BellBlockEntity) {
				settled(villager, level, bell);
				return;
			}

			villager.getBrain().eraseMemory(MemoryModuleType.MEETING_POINT);
		}

		Optional<BlockPos> nearest = level.getPoiManager().findClosest(type -> type.is(PoiTypes.MEETING), villager.blockPosition(),
			config.laws.bellSearchRadius, PoiManager.Occupancy.ANY);
		if (nearest.isPresent() && level.getBlockEntity(nearest.get()) instanceof BellBlockEntity) {
			GlobalPos bell = GlobalPos.of(level.dimension(), nearest.get());
			villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, bell);
			settled(villager, level, bell);
		}
	}

	/**
	 * The villager has this bell (it took it here, or vanilla gave it): a different bell than before brings the union of
	 * the old one along, if that bell is gone. The old one is kept in mind while its spot isn't loaded, to try again.
	 */
	private static void settled(Villager villager, ServerLevel level, GlobalPos bell) {
		GlobalPos former = FORMER_BELL.get(villager);
		if (bell.equals(former)) {
			return;
		}

		// Trust goes first: it counts the patrons the union still keeps at the old bell.
		if (former == null || VillageTrust.carry(level, former, bell.pos()) && Union.carry(level, former, bell.pos())) {
			FORMER_BELL.set(villager, bell);
		}
	}
}
