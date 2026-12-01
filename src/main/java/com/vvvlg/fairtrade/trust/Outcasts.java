package com.vvvlg.fairtrade.trust;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.market.MarketView;
import com.vvvlg.fairtrade.market.Markets;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.union.Union;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.jspecify.annotations.Nullable;

/**
 * Outcasts: a player whose trust with a village fell to the bottom. Its villagers don't trade with them, take no tips
 * from them and warm to them no more. The way back is a penance: goods the village lacks, brought to its elder. Then the
 * village takes them back, with a scar: for a while its villagers sell to them dear and without discounts, bonds grow
 * slower and the step stays low. Falling again during the scar asks a larger penance.
 */
public final class Outcasts {
	private Outcasts() {
	}

	private static FairTradeConfig.Outcast config() {
		return ConfigManager.get().outcast;
	}

	/** Whether the player is an outcast to the village of this bell. */
	public static boolean outcast(ServerLevel level, @Nullable BlockPos bell, Player player) {
		if (bell == null || !VillageTrust.enabled()) {
			return false;
		}

		// Counted afresh: what the village held against the player may have been forgiven a moment ago.
		VillageTrust.View view = player instanceof ServerPlayer online ? VillageTrust.refresh(level, bell, online.getUUID(), online, null)
			: VillageTrust.view(level, bell, player);
		return view != null && view.step() == TrustMath.Step.OUTCAST;
	}

	/** Whether the player is an outcast to this villager's village. */
	public static boolean outcast(Villager villager, ServerLevel level, Player player) {
		return !villager.isBaby() && outcast(level, Laws.bellOf(villager, level), player);
	}

	/** Whether the village of this bell took the player back and has not fully forgiven them yet. */
	public static boolean scarred(ServerLevel level, @Nullable BlockPos bell, UUID player) {
		if (bell == null || !VillageTrust.enabled()) {
			return false;
		}

		TrustMath.Village village = VillageTrust.memory(level, bell);
		return village != null && village.scarred(player.toString(), Days.today(level));
	}

	public static boolean scarred(Villager villager, ServerLevel level, UUID player) {
		return scarred(level, Laws.bellOf(villager, level), player);
	}

	/** Game days left of the player's scar at this bell; 0 for none. */
	public static long scarDaysLeft(ServerLevel level, BlockPos bell, UUID player) {
		TrustMath.Village village = VillageTrust.memory(level, bell);
		Long until = village != null ? village.scars().get(player.toString()) : null;
		return until != null ? Math.max(0L, until - Days.today(level)) : 0L;
	}

	/** What this villager's prices are multiplied by for the player: dearer during a scar. */
	public static double priceMultiplier(Villager villager, ServerLevel level, Player player) {
		return scarred(villager, level, player.getUUID()) ? config().scarPrice : 1.0;
	}

	/**
	 * At the start of a trade: an outcast gets nothing from this village. True if the villager refuses (it shakes its
	 * head, and the player is told who can take them back).
	 */
	public static boolean refuses(Villager villager, ServerLevel level, ServerPlayer player) {
		if (!config().refuseTrade || !outcast(villager, level, player)) {
			return false;
		}

		turnAway(villager, level);
		player.sendOverlayMessage(ServerText.tr("fairtrade.outcast.refused").withStyle(ChatFormatting.RED));
		return true;
	}

	/** The villager turns away from an outcast: a head shake, no words. */
	public static void turnAway(Villager villager, ServerLevel level) {
		villager.setUnhappyCounter(40);
		villager.makeSound(SoundEvents.VILLAGER_NO);
		level.sendParticles(ParticleTypes.SMOKE, villager.getX(), villager.getEyeY() + 0.3, villager.getZ(), 3, 0.15, 0.1, 0.15, 0.0);
	}

	/**
	 * The outcast's penance at this bell: what the village asks, made the first time it is asked for (from the goods it
	 * lacks, larger if the player fell again during a scar). Null if the player is no outcast there.
	 */
	public static TrustMath.@Nullable Penance penance(ServerLevel level, BlockPos bell, Player player) {
		if (!outcast(level, bell, player)) {
			return null;
		}

		TrustMath.Village village = VillageTrust.memory(level, bell);
		if (village == null) {
			return null;
		}

		String key = player.getUUID().toString();
		TrustMath.Penance kept = village.penances().get(key);
		if (kept != null) {
			return kept;
		}

		List<String> lacking = new ArrayList<>();
		MarketView market = Markets.viewAt(level, bell, ConfigManager.get());
		if (market != null) {
			for (MarketView.Good good : market.needs()) {
				lacking.add(BuiltInRegistries.ITEM.getKey(good.item().getItem()).toString());
			}
		}

		long today = Days.today(level);
		int factor = village.scarred(key, today) ? config().repeatFactor : 1;
		TrustMath.Penance penance = TrustMath.penance(lacking, config().penanceGoods, factor, BuiltInRegistries.ITEM.getKey(Items.EMERALD).toString());
		VillageTrust.keep(level, bell, village.withPenance(key, penance));
		FairTrade.debug("{} is an outcast at {}: the penance is {}", player.getScoreboardName(), bell, penance.need());
		return penance;
	}

	/** The goods still asked of the outcast, as stacks (the count is what is missing); empty for none. */
	public static List<ItemStack> missing(TrustMath.Penance penance) {
		List<ItemStack> goods = new ArrayList<>();
		penance.need().keySet().stream().sorted().forEach(id -> {
			int missing = penance.missing(id);
			Item item = BuiltInRegistries.ITEM.getOptional(Identifier.parse(id)).orElse(Items.AIR);
			if (missing > 0 && item != Items.AIR) {
				goods.add(new ItemStack(item, missing));
			}
		});
		return goods;
	}

	/**
	 * The outcast brings the elder goods in hand: what is on the penance is taken into the village's warehouse, nothing
	 * paid. True if the elder took something.
	 */
	public static boolean give(ServerPlayer player, ServerLevel level, Villager elder, ItemStack stack) {
		BlockPos bell = Laws.bellOf(elder, level);
		TrustMath.Penance penance = bell != null ? penance(level, bell, player) : null;
		if (penance == null || stack.isEmpty()) {
			return false;
		}

		Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
		int taken = Math.min(stack.getCount(), penance.missing(id.toString()));
		if (taken <= 0) {
			turnAway(elder, level);
			player.sendOverlayMessage(ServerText.tr("fairtrade.outcast.not_asked", stack.getHoverName()).withStyle(ChatFormatting.GRAY));
			return true;
		}

		if (!player.getAbilities().instabuild) {
			stack.shrink(taken);
		}

		if (!id.equals(BuiltInRegistries.ITEM.getKey(Items.EMERALD))) {
			Markets.deliver(level, bell, id, taken);
		}

		TrustMath.Penance after = penance.brought(id.toString(), taken);
		TrustMath.Village village = VillageTrust.memory(level, bell);
		if (village == null) {
			return true;
		}

		String key = player.getUUID().toString();
		elder.getLookControl().setLookAt(player);
		if (!after.done()) {
			VillageTrust.keep(level, bell, village.withPenance(key, after));
			elder.makeSound(SoundEvents.VILLAGER_TRADE);
			player.sendOverlayMessage(ServerText.tr("fairtrade.outcast.brought", taken, stack.getHoverName()).withStyle(ChatFormatting.GRAY));
			return true;
		}

		takeBack(level, bell, player, village.withPenance(key, null));
		elder.makeSound(SoundEvents.VILLAGER_YES);
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, elder.getX(), elder.getEyeY() + 0.5, elder.getZ(), 8, 0.4, 0.3, 0.4, 0.0);
		return true;
	}

	/**
	 * The village takes the outcast back: what it held against them is forgiven, bad deeds wiped to nothing, the step
	 * back to stranger (whatever regard they had from keeping its bell is gone), and a scar for scar_days.
	 */
	private static void takeBack(ServerLevel level, BlockPos bell, ServerPlayer player, TrustMath.Village village) {
		String key = player.getUUID().toString();
		long until = Days.today(level) + config().scarDays;
		TrustMath.Standing standing = village.standing(key);
		TrustMath.Standing back = new TrustMath.Standing(player.getScoreboardName(), Math.max(0.0, standing.deeds()), standing.bonds(), standing.bondsDay(),
			TrustMath.Step.STRANGER, Days.today(level));
		VillageTrust.keep(level, bell, village.with(key, back).withScar(key, until));
		Union.forgive(level, bell, player.getUUID());
		VillageTrust.refresh(level, bell, player.getUUID(), player, null);
		FairTradeAdvancements.award(player, FairTradeAdvancements.REDEEMED);
		player.sendSystemMessage(ServerText.tr("fairtrade.outcast.taken_back", config().scarDays).withStyle(ChatFormatting.GREEN));
		FairTrade.debug("The village at {} took {} back, scarred till day {}", bell, player.getScoreboardName(), until);
	}

	/** The step a scarred player can't rise above. */
	public static TrustMath.Step cap(TrustMath.Step step) {
		TrustMath.Step cap = config().scarStepCap;
		return step.ordinal() > cap.ordinal() ? cap : step;
	}
}
