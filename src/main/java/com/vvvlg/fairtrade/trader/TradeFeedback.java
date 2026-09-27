package com.vvvlg.fairtrade.trader;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.core.PriceMath;
import com.vvvlg.fairtrade.core.TraderAssessment;
import com.vvvlg.fairtrade.text.ServerText;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;

/** Action bar messages (and the head shake on refusal) when a trade starts in a non-ideal state. */
public final class TradeFeedback {
	/** Number of message variants per state in the lang files: fairtrade.state.&lt;state&gt;.1 .. 4. */
	public static final int VARIANTS = 4;

	private TradeFeedback() {
	}

	public static void onTradeStart(AbstractVillager trader, ServerPlayer player, TraderAssessment assessment) {
		if (assessment.refused()) {
			// Same reaction as vanilla gives when a villager has nothing to sell.
			trader.setUnhappyCounter(40);
			trader.makeSound(trader instanceof WanderingTrader ? SoundEvents.WANDERING_TRADER_NO : SoundEvents.VILLAGER_NO);
		}

		// A refusal is always explained; the other penalties only while trade feedback is on.
		if (!assessment.atShop() && (assessment.refused() || ConfigManager.get().messages.tradeFeedback)) {
			player.sendOverlayMessage(message(assessment, trader.getRandom()));
		}
	}

	public static Component message(TraderAssessment assessment, RandomSource random) {
		int variant = 1 + random.nextInt(VARIANTS);
		Component text = ServerText.tr("fairtrade.state." + assessment.primary().key() + "." + variant).withStyle(ChatFormatting.GOLD);
		Component suffix = assessment.refused()
			? ServerText.tr("fairtrade.feedback.refused")
			: ServerText.tr("fairtrade.feedback.price", PriceMath.percentText(assessment.multiplier()));
		return Component.empty().append(text).append(" ").append(suffix.copy().withStyle(ChatFormatting.RED));
	}
}
