package com.vvvlg.fairtrade.shop;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.debug.ModProfiler;
import com.vvvlg.fairtrade.shop.rule.ShopRuleManager;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/**
 * Short-lived cache of shop evaluations keyed by anchor position. Nothing is persisted and nothing is
 * evaluated in the background: entries are created on demand and expire after the configured TTL.
 * Only touched from the server thread.
 */
public final class ShopRegistry {
	public static final ShopRegistry INSTANCE = new ShopRegistry();

	private static final int SWEEP_THRESHOLD = 256;

	private final Map<GlobalPos, ShopEvaluation> cache = new HashMap<>();

	private ShopRegistry() {
	}

	/**
	 * Cached evaluation of the shop at {@code anchor}, re-evaluated when stale, when the profession changed,
	 * when the anchor block is gone, or when {@code fresh} is requested.
	 */
	public ShopEvaluation get(ServerLevel level, BlockPos anchor, Holder<VillagerProfession> profession, boolean fresh) {
		long started = ModProfiler.start();
		try {
			return this.lookUp(level, anchor, profession, fresh);
		} finally {
			ModProfiler.stop(ModProfiler.Section.SHOP_EVALUATION, started);
		}
	}

	private ShopEvaluation lookUp(ServerLevel level, BlockPos anchor, Holder<VillagerProfession> profession, boolean fresh) {
		GlobalPos key = GlobalPos.of(level.dimension(), anchor.immutable());
		long now = level.getGameTime();
		long ttl = ConfigManager.get().detection.cacheTtlSeconds * 20L;
		boolean anchorExists = level.getPoiManager().exists(anchor, profession.value().heldJobSite());

		ShopEvaluation cached = this.cache.get(key);
		if (!fresh && anchorExists && cached != null
			&& now - cached.evaluatedAt() < ttl
			&& cached.profession().equals(ShopRuleManager.professionId(profession))) {
			return cached;
		}

		ShopEvaluation evaluation = ShopEvaluator.evaluate(level, anchor, profession);
		if (anchorExists) {
			this.cache.put(key, evaluation);
			this.sweep(now, ttl);
		} else {
			// The workstation was destroyed: drop whatever we knew about it.
			this.cache.remove(key);
		}

		return evaluation;
	}

	public void invalidate(GlobalPos anchor) {
		this.cache.remove(anchor);
	}

	public void clear() {
		this.cache.clear();
	}

	public int size() {
		return this.cache.size();
	}

	private void sweep(long now, long ttl) {
		if (this.cache.size() > SWEEP_THRESHOLD) {
			this.cache.values().removeIf(evaluation -> now - evaluation.evaluatedAt() >= ttl);
		}
	}
}
