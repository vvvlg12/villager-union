package com.vvvlg.fairtrade.trader;

import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.CompetitionMath;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.StateResolver;
import com.vvvlg.fairtrade.core.TraderAssessment;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.union.Union;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/**
 * Shop competition: shops of the same trade at the same bell bring each other's prices down, so a street of shops pays
 * better than a cellar. A rival counts while it is a real shop (tier 1 or more) with its keeper at work there: not
 * locked up, not in a boat, not off work or on sick leave. Each village's rivals of a trade are counted once in a while
 * (shops.rival_recount_seconds), not at every trade.
 */
public final class Competition {
	private record Key(GlobalPos bell, Holder<VillagerProfession> profession) {
	}

	/** The villagers at work in a shop of the trade, and the game time the count is good until. */
	private record Count(Set<UUID> keepers, long until) {
	}

	private static final Map<Key, Count> COUNTS = new HashMap<>();

	private Competition() {
	}

	/** How many rival shops the villager's shop has now: the others of its trade at its bell, keepers at work. */
	public static int rivals(Villager villager, ServerLevel level, FairTradeConfig config) {
		Holder<VillagerProfession> profession = villager.getVillagerData().profession();
		BlockPos bell = Laws.bellOf(villager, level);
		if (!config.shops.competition || bell == null || villager.isBaby() || profession.is(VillagerProfession.NONE)
			|| profession.is(VillagerProfession.NITWIT)) {
			return 0;
		}

		Key key = new Key(GlobalPos.of(level.dimension(), bell), profession);
		long now = level.getGameTime();
		Count count = COUNTS.get(key);
		if (count == null || now >= count.until()) {
			count = new Count(keepers(level, bell, profession, config), now + config.shops.rivalRecountSeconds * 20L);
			COUNTS.put(key, count);
		}

		return count.keepers().size() - (count.keepers().contains(villager.getUUID()) ? 1 : 0);
	}

	/** The price multiplier the rivals give the villager's shop (shops.rival_discount each, shops.max_rival_discount in all). */
	public static double multiplier(int rivals, FairTradeConfig config) {
		return CompetitionMath.multiplier(rivals, config.shops.rivalDiscount, config.shops.maxRivalDiscount);
	}

	private static Set<UUID> keepers(ServerLevel level, BlockPos bell, Holder<VillagerProfession> profession, FairTradeConfig config) {
		Set<UUID> keepers = new HashSet<>();
		for (Villager other : Union.villagersOf(level, bell)) {
			if (other.isBaby() || !other.getVillagerData().profession().equals(profession) || Laws.level(other) == FatigueMath.Level.COLLAPSED) {
				continue;
			}

			TraderAssessment assessment = StateResolver.resolve(TraderInspector.inspect(other, level, config, false).facts(), config.pricingSettings());
			if (assessment.atShop() && assessment.shopTier() >= 1) {
				keepers.add(other.getUUID());
			}
		}

		return keepers;
	}

	/** Forgets the counts: a new world, or a test that moves the villagers about. */
	public static void clear() {
		COUNTS.clear();
	}
}
