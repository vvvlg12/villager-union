package com.vvvlg.fairtrade.content;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.StateResolver;
import com.vvvlg.fairtrade.debug.ModProfiler;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.trader.TraderInspector;
import com.vvvlg.fairtrade.trader.Workstations;

import java.util.Comparator;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Works out what a shop sign should show. */
public final class ShopSigns {
	private ShopSigns() {
	}

	/**
	 * Starts the round of updates of the shop signs round a workstation that have none: a sign the world put up (a
	 * rich village's shop) was never placed, so it never started one. Called now and then by a villager at work there.
	 */
	public static void wake(ServerLevel level, BlockPos workstation) {
		Block sign = FairTradeContent.shopSign();
		if (sign == null) {
			return;
		}

		int radius = ConfigManager.get().shops.signRadius;
		for (BlockPos pos : BlockPos.betweenClosed(workstation.offset(-radius, -radius, -radius), workstation.offset(radius, radius, radius))) {
			if (level.getBlockState(pos).is(sign) && !level.getBlockTicks().hasScheduledTick(pos, sign)) {
				level.scheduleTick(pos.immutable(), sign, 2);
			}
		}
	}

	public static BlockState refresh(BlockState state, ServerLevel level, BlockPos pos) {
		long started = ModProfiler.start();
		try {
			return compute(state, level, pos);
		} finally {
			ModProfiler.stop(ModProfiler.Section.SHOP_SIGNS, started);
		}
	}

	private static BlockState compute(BlockState state, ServerLevel level, BlockPos pos) {
		FairTradeConfig config = ConfigManager.get();
		if (!config.enabled || !config.features.shopSign) {
			return closed(state, 0);
		}

		Optional<BlockPos> anchor = linkedWorkstation(level, pos);
		if (anchor.isEmpty()) {
			return closed(state, 0);
		}

		Villager owner = Workstations.findOwner(level, anchor.get());
		if (owner == null) {
			return closed(state, 0);
		}

		TraderInspector.Inspection inspection = TraderInspector.inspect(owner, level, config, false);
		int tier = inspection.shop() != null ? inspection.shop().tier() : 0;
		boolean open = StateResolver.resolve(inspection.facts(), config.pricingSettings()).atShop();
		return state.setValue(ShopSignBlock.OPEN, open).setValue(ShopSignBlock.TIER, tier).setValue(ShopSignBlock.DAY, day(owner, level));
	}

	/** The owner's day: OFF all day off, BUY in the market hours of a market day (it sells at the bell then), bread in a break. */
	private static ShopSignDay day(Villager owner, ServerLevel level) {
		if (Laws.dayOff(owner, level)) {
			return ShopSignDay.DAY_OFF;
		}

		if (Laws.onBreak(owner, level)) {
			return ShopSignDay.LUNCH;
		}

		return Laws.marketHours(owner, level) ? ShopSignDay.MARKET : ShopSignDay.WORK;
	}

	/** The nearest claimed job site within shops.sign_radius of the sign. */
	public static Optional<BlockPos> linkedWorkstation(ServerLevel level, BlockPos sign) {
		return level.getPoiManager()
			.getInRange(type -> type.is(PoiTypeTags.ACQUIRABLE_JOB_SITE), sign, ConfigManager.get().shops.signRadius, PoiManager.Occupancy.IS_OCCUPIED)
			.map(PoiRecord::getPos)
			.min(Comparator.comparingDouble(pos -> pos.distSqr(sign)));
	}

	private static BlockState closed(BlockState state, int tier) {
		return state.setValue(ShopSignBlock.OPEN, false).setValue(ShopSignBlock.TIER, tier).setValue(ShopSignBlock.DAY, ShopSignDay.WORK);
	}
}
