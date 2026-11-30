package com.vvvlg.fairtrade.tips;

import com.mojang.serialization.Codec;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.affinity.Affinity;
import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.TipMath;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trust.Outcasts;
import com.vvvlg.fairtrade.union.Union;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import org.jspecify.annotations.Nullable;

/**
 * Tips: shift + right-click a villager with an emerald. The villager takes it (a few a day), the emeralds soften what
 * its village holds against the player, and the first tip of a day may win a small discount from that villager the next
 * day. What a player has given is kept on the villager, so it is per villager and per player.
 */
public final class Tips {
	/** What each player has given this villager. */
	private static final Attachment<Map<UUID, TipMath.Tip>> GIVEN = Platform.INSTANCE.attachment(FairTrade.id("tips"),
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, TipMath.Tip.CODEC));

	private Tips() {
	}

	/** Loads the class, which registers the attachment type. */
	public static void init() {
	}

	/**
	 * A player right-clicks an entity: with an emerald in the main hand while sneaking, a villager is tipped.
	 *
	 * @return PASS if this is no tip
	 */
	public static InteractionResult onUseEntity(Player player, net.minecraft.world.level.Level level, InteractionHand hand, Entity entity,
		@Nullable EntityHitResult hit) {
		FairTradeConfig config = ConfigManager.get();
		if (!config.enabled || !config.tips.enabled || hand != InteractionHand.MAIN_HAND || !player.isShiftKeyDown() || player.isSpectator()
			|| !(entity instanceof Villager villager) || villager.isBaby() || !villager.isAlive() || !player.getItemInHand(hand).is(Items.EMERALD)) {
			return InteractionResult.PASS;
		}

		if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
			tip(serverPlayer, serverLevel, villager, config);
		}

		return InteractionResult.SUCCESS;
	}

	private static void tip(ServerPlayer player, ServerLevel level, Villager villager, FairTradeConfig config) {
		FairTradeConfig.Tips tips = config.tips;
		// An outcast's emeralds are not taken.
		if (Outcasts.outcast(villager, level, player)) {
			Outcasts.turnAway(villager, level);
			player.sendOverlayMessage(ServerText.tr("fairtrade.outcast.refused").withStyle(ChatFormatting.RED));
			return;
		}

		long today = Days.today(level);
		Map<UUID, TipMath.Tip> all = new HashMap<>(GIVEN.getOrElse(villager, Map.of()));
		TipMath.Tip old = all.getOrDefault(player.getUUID(), TipMath.Tip.NONE);
		TipMath.Outcome outcome = TipMath.tip(old, today, tips.emeraldsPerDay, tips.emeraldsPerPoint, tips.discountChance, villager.getRandom().nextDouble());
		if (!outcome.accepted()) {
			villager.makeSound(SoundEvents.VILLAGER_NO);
			player.sendOverlayMessage(ServerText.tr("fairtrade.tips.enough", villager.getDisplayName()).withStyle(ChatFormatting.GRAY));
			return;
		}

		ItemStack stack = player.getItemInHand(InteractionHand.MAIN_HAND);
		if (!player.getAbilities().instabuild) {
			stack.shrink(1);
		}

		all.put(player.getUUID(), outcome.tip());
		all.values().removeIf(tip -> tip.stale(today));
		GIVEN.set(villager, all.isEmpty() ? null : all);
		Affinity.onTip(villager, level, player);
		if (outcome.points() > 0) {
			BlockPos bell = Laws.bellOf(villager, level);
			if (bell != null) {
				Union.soften(level, bell, player.getUUID(), outcome.points());
			}
		}

		FairTradeAdvancements.award(player, FairTradeAdvancements.GENEROUS);
		if (outcome.lucky()) {
			level.sendParticles(ParticleTypes.HEART, villager.getX(), villager.getEyeY() + 0.5, villager.getZ(), 3, 0.3, 0.2, 0.3, 0.0);
		}

		villager.makeSound(SoundEvents.VILLAGER_YES);
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, villager.getX(), villager.getY() + 1.6, villager.getZ(), 5, 0.3, 0.3, 0.3, 0.0);
		player.sendOverlayMessage(ServerText.tr(outcome.lucky() ? "fairtrade.tips.lucky" : "fairtrade.tips.thanks", villager.getDisplayName(),
			outcome.tip().given(), tips.emeraldsPerDay).withStyle(ChatFormatting.GREEN));
	}

	/**
	 * What the villager's prices are multiplied by for this player today: a little less if a tip yesterday won a
	 * discount. The price floor still holds (the factor is part of the mod's change, not of the vanilla discounts).
	 */
	public static double priceMultiplier(Villager villager, Player player, ServerLevel level, FairTradeConfig config) {
		if (!config.enabled || !config.tips.enabled) {
			return 1.0;
		}

		TipMath.Tip tip = GIVEN.getOrElse(villager, Map.<UUID, TipMath.Tip>of()).get(player.getUUID());
		if (tip == null || !tip.discounted(Days.today(level))) {
			return 1.0;
		}

		return 1.0 - config.tips.discountPercent / 100.0;
	}

	/** What a player has given a villager: for tests. */
	public static TipMath.Tip given(Villager villager, UUID player) {
		return GIVEN.getOrElse(villager, Map.<UUID, TipMath.Tip>of()).getOrDefault(player, TipMath.Tip.NONE);
	}

	/** Sets what a player has given a villager: for tests. */
	public static void setGiven(Villager villager, UUID player, TipMath.Tip tip) {
		Map<UUID, TipMath.Tip> all = new HashMap<>(GIVEN.getOrElse(villager, Map.of()));
		all.put(player, tip);
		GIVEN.set(villager, all);
	}
}
