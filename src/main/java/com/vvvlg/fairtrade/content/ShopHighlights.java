package com.vvvlg.fairtrade.content;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.shop.ShopEvaluation;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * Particle overlay shown to one player for a few seconds after using the ledger: where the villager has to
 * stand to count as "at the shop", how far the decoration counts, and which blocks earned points.
 * Only ticks while a highlight is active; with none active the tick handler returns immediately.
 */
public final class ShopHighlights {
	private static final int DURATION_TICKS = 100;
	private static final int EMIT_INTERVAL = 10;
	private static final int MAX_MARKED_BLOCKS = 64;
	/** Farther counted blocks (a bell 60 blocks away) would only clutter the view. */
	private static final double MAX_MARK_DISTANCE = 16.0;

	private static final ParticleOptions STAND_RING = new DustParticleOptions(0x55FF55, 1.0F);
	private static final ParticleOptions DECOR_RING = new DustParticleOptions(0x55AAFF, 1.0F);
	private static final ParticleOptions ANCHOR = new DustParticleOptions(0xFFAA00, 1.5F);

	private static final Map<UUID, Highlight> ACTIVE = new HashMap<>();

	private ShopHighlights() {
	}

	private record Highlight(ResourceKey<Level> dimension, BlockPos anchor, List<BlockPos> counted, int decorRadius, double standRadius, int[] ticksLeft) {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(ShopHighlights::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> ACTIVE.clear());
	}

	public static void start(ServerPlayer player, ShopEvaluation shop) {
		BlockPos anchor = shop.anchor();
		List<BlockPos> counted = Stream.concat(shop.required().stream(), shop.scored().stream())
			.filter(ShopEvaluation.Report::passed)
			.flatMap(report -> report.matches().stream())
			.filter(pos -> pos.closerThan(anchor, MAX_MARK_DISTANCE))
			.distinct()
			.limit(MAX_MARKED_BLOCKS)
			.toList();
		int decorRadius = Stream.concat(shop.required().stream(), shop.scored().stream())
			.mapToInt(report -> report.condition().scanRadius())
			.max()
			.orElse(0);
		ACTIVE.put(player.getUUID(), new Highlight(player.level().dimension(), anchor, counted, decorRadius,
			ConfigManager.get().detection.atShopRadius, new int[] {DURATION_TICKS}));
	}

	public static boolean isActive(ServerPlayer player) {
		return ACTIVE.containsKey(player.getUUID());
	}

	private static void tick(MinecraftServer server) {
		if (ACTIVE.isEmpty()) {
			return;
		}

		Iterator<Map.Entry<UUID, Highlight>> iterator = ACTIVE.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<UUID, Highlight> entry = iterator.next();
			Highlight highlight = entry.getValue();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			int left = --highlight.ticksLeft()[0];
			if (player == null || left <= 0 || !player.level().dimension().equals(highlight.dimension())) {
				iterator.remove();
				continue;
			}

			if (left % EMIT_INTERVAL == 0) {
				emit(player, player.level(), highlight);
			}
		}
	}

	private static void emit(ServerPlayer player, ServerLevel level, Highlight highlight) {
		double cx = highlight.anchor().getX() + 0.5;
		double cy = highlight.anchor().getY() + 0.1;
		double cz = highlight.anchor().getZ() + 0.5;
		ring(player, level, STAND_RING, cx, cy, cz, highlight.standRadius());
		if (highlight.decorRadius() > 0) {
			ring(player, level, DECOR_RING, cx, cy, cz, highlight.decorRadius());
		}

		send(player, level, ANCHOR, cx, highlight.anchor().getY() + 1.3, cz, 4, 0.15);
		for (BlockPos pos : highlight.counted()) {
			send(player, level, ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 2, 0.2);
		}
	}

	private static void ring(ServerPlayer player, ServerLevel level, ParticleOptions particle, double cx, double cy, double cz, double radius) {
		int points = Math.max(12, (int) Math.round(radius * 8));
		for (int i = 0; i < points; i++) {
			double angle = Math.PI * 2 * i / points;
			send(player, level, particle, cx + Math.cos(angle) * radius, cy, cz + Math.sin(angle) * radius, 1, 0.0);
		}
	}

	private static void send(ServerPlayer player, ServerLevel level, ParticleOptions particle, double x, double y, double z, int count, double spread) {
		level.sendParticles(player, particle, true, true, x, y, z, count, spread, spread, spread, 0.0);
	}
}
