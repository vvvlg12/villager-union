package com.vvvlg.fairtrade.market;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.TraderFacts;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.trader.TraderInspector;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A market board's comparator signal: how many shops round it are open now (0 to 15): a shop whose keeper is in its
 * working day, not locked up, not on a day off or sick leave. Counted again every market_board.signal_seconds, not
 * when a comparator asks.
 */
public final class BoardSignal {
	public static final int MAX = 15;
	/** The count each board last told its comparators. */
	private static final Map<GlobalPos, Integer> COUNTS = new HashMap<>();

	private BoardSignal() {
	}

	public static boolean enabled() {
		return ConfigManager.get().enabled && ConfigManager.get().marketBoard.signal;
	}

	/** The signal now: the last count. */
	public static int signal(Level level, BlockPos board) {
		return enabled() ? COUNTS.getOrDefault(GlobalPos.of(level.dimension(), board), 0) : 0;
	}

	/** Counts the open shops again; whether the signal changed. */
	public static boolean recount(ServerLevel level, BlockPos board) {
		int now = enabled() ? Math.min(MAX, openShops(level, board, ConfigManager.get())) : 0;
		Integer before = COUNTS.put(GlobalPos.of(level.dimension(), board.immutable()), now);
		return before == null ? now != 0 : before != now;
	}

	/** The traders round the board at work in their shops (tier 1 or more). */
	public static int openShops(ServerLevel level, BlockPos board, FairTradeConfig config) {
		int radius = config.marketBoard.radius;
		Vec3 center = Vec3.atCenterOf(board);
		int open = 0;
		for (Villager villager : level.getEntitiesOfClass(Villager.class, new AABB(board).inflate(radius), MarketBoard::isTrader)) {
			double dx = villager.getX() - center.x;
			double dz = villager.getZ() - center.z;
			if (dx * dx + dz * dz > (double) radius * radius) {
				continue;
			}

			// Open all its working day, as long as it isn't locked up: not only while it stands at its workstation, or the
			// signal would flicker as the shopkeeper walks about the shop.
			TraderFacts facts = TraderInspector.inspect(villager, level, config, false).facts();
			if (facts.hasShop() && facts.workHours() && !facts.confined() && !facts.inVehicle() && !Laws.dayOff(villager, level)
				&& Laws.level(villager) != FatigueMath.Level.COLLAPSED) {
				open++;
			}
		}

		return open;
	}

	/** Forgets the counts: a new world. */
	public static void clear() {
		COUNTS.clear();
	}
}
