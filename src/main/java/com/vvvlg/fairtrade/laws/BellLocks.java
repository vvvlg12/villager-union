package com.vvvlg.fairtrade.laws;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.network.PlayerCooldown;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A kept bell does not give way: whoever may not take it down can hit it for ever, and the block it hangs on too. A bell
 * is kept by its owner (the owner, the council and operators may break it); one with a rally going on, by the rally
 * (operators only). A free bell anybody breaks.
 *
 * <p>The game works out how fast a block breaks on both sides, so the clients are told who keeps each bell with the
 * bell's block data ({@link KeptBell}); without that the block would seem to break and come back.
 */
public final class BellLocks {
	/** In the bell's update tag: who it gives way to, as {@link #lock} writes it. */
	public static final String KEY = "fairtrade_keepers";
	/** Nobody but operators: a rally holds the bell. */
	private static final String RALLY = "*";
	/** Why a bell holds is told this often at most while it is being hit. */
	private static final PlayerCooldown TOLD = new PlayerCooldown(40L);
	/** What the clients were last told of each bell (not saved). */
	private static final Map<GlobalPos, String> SENT = new HashMap<>();

	private BellLocks() {
	}

	public static void clear() {
		SENT.clear();
	}

	/** Who this bell gives way to: empty, anybody; {@code *}, only operators; else its keepers' ids, with commas. */
	public static String lock(ServerLevel level, BlockPos bell) {
		if (BellProtection.rallying(level, bell)) {
			return RALLY;
		}

		FairTradeConfig.Laws config = ConfigManager.get().laws;
		VillageLaws laws = Laws.villageLaws(level, bell);
		if (!config.enabled || !config.protectOwnedBells || laws == null || laws.owner().isEmpty()) {
			return "";
		}

		StringJoiner keepers = new StringJoiner(",");
		keepers.add(laws.owner().get().toString());
		laws.council().forEach(member -> keepers.add(member.id().toString()));
		return keepers.toString();
	}

	private static boolean givesWay(String lock, Player player) {
		return lock.isEmpty() || Ownership.isOperator(player) || !lock.equals(RALLY) && List.of(lock.split(",")).contains(player.getUUID().toString());
	}

	/** Whether this block won't give way to the player: a bell kept against them, or the block it hangs on. */
	public static boolean holds(Player player, BlockGetter level, BlockPos pos, BlockState state) {
		BlockPos bell = state.is(Blocks.BELL) ? pos : BellProtection.bellHeldBy(level, pos);
		if (bell == null || !(level.getBlockEntity(bell) instanceof BellBlockEntity entity)) {
			return false;
		}

		if (!(level instanceof ServerLevel server)) {
			return entity instanceof KeptBell kept && !givesWay(kept.fairtrade$keepers(), player);
		}

		// An owner away too long loses the bell here as anywhere.
		VillageLaws laws = Ownership.current(server, bell);
		String lock = lock(server, bell);
		if (givesWay(lock, player)) {
			return false;
		}

		if (player instanceof ServerPlayer online && !TOLD.busy(online)) {
			online.sendOverlayMessage((lock.equals(RALLY) ? ServerText.tr("fairtrade.laws.bell_rallying")
				: ServerText.tr("fairtrade.laws.bell_protected", laws != null ? laws.ownerName() : "?")).withStyle(ChatFormatting.RED));
		}

		return true;
	}

	/** Once a second for each villager: its bell's clients hear of a change (a rally begun or ended). */
	public static void tick(Villager villager, ServerLevel level) {
		if (villager.tickCount % 20 != 0) {
			return;
		}

		BlockPos bell = Laws.bellOf(villager, level);
		if (bell != null) {
			send(level, bell);
		}
	}

	/** Tells the clients who keeps this bell, if that changed since they were last told. */
	public static void send(ServerLevel level, BlockPos bell) {
		if (!(level.getBlockEntity(bell) instanceof BellBlockEntity)) {
			return;
		}

		String lock = lock(level, bell);
		if (!lock.equals(SENT.put(GlobalPos.of(level.dimension(), bell.immutable()), lock))) {
			BlockState state = level.getBlockState(bell);
			level.sendBlockUpdated(bell, state, state, Block.UPDATE_CLIENTS);
		}
	}
}
