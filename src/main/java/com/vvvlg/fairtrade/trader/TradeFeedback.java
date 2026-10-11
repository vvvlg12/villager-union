package com.vvvlg.fairtrade.trader;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.core.PriceMath;
import com.vvvlg.fairtrade.core.TraderAssessment;
import com.vvvlg.fairtrade.speech.Speech;
import com.vvvlg.fairtrade.speech.SpeechLines;
import com.vvvlg.fairtrade.text.ServerText;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;

/**
 * When a trade starts in a non-ideal state, the villager says why (over its head, or over the hotbar), the price after
 * it; and shakes its head on a refusal.
 */
public final class TradeFeedback {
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
			Component words = Speech.pick(SpeechLines.state(assessment.primary().key()), trader.getRandom());
			Component price = assessment.refused()
				? ServerText.tr("fairtrade.feedback.refused")
				: ServerText.tr("fairtrade.feedback.price", PriceMath.percentText(assessment.multiplier()));
			Speech.sayTo(player, Speech.line(trader, words).overlay().tone(ChatFormatting.GOLD).note(price.copy().withStyle(ChatFormatting.RED)));
		}
	}
}
