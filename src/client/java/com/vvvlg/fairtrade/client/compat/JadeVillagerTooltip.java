package com.vvvlg.fairtrade.client.compat;

import com.vvvlg.fairtrade.affinity.Affinity;
import com.vvvlg.fairtrade.trust.Elders;
import com.vvvlg.fairtrade.compat.JadeVillagerData;
import com.vvvlg.fairtrade.core.AffinityMath;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.core.TraderState;
import com.vvvlg.fairtrade.core.VillageCalendar;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/** Jade tooltip lines for a villager, from what {@link JadeVillagerData} sent. Nothing without the server part. */
public final class JadeVillagerTooltip implements IEntityComponentProvider {
	public static final JadeVillagerTooltip INSTANCE = new JadeVillagerTooltip();

	private JadeVillagerTooltip() {
	}

	@Override
	public void appendTooltip(ITooltip tooltip, EntityAccessor accessor, IPluginConfig config) {
		CompoundTag data = accessor.getServerData();
		String state = data.getStringOr(JadeVillagerData.STATE, "");
		if (state.isEmpty()) {
			return;
		}

		int price = data.getIntOr(JadeVillagerData.PRICE, 0);
		int tier = data.getIntOr(JadeVillagerData.TIER, 0);
		Component priceText = price == Integer.MIN_VALUE
			? Component.translatable("fairtrade.jade.refuses")
			: Component.literal((price > 0 ? "+" : "") + price + "%");
		Component line = state.equals(TraderState.AT_SHOP.key())
			? Component.translatable("fairtrade.jade.at_shop", Component.translatable("fairtrade.tier." + tier), priceText)
			: Component.translatable("fairtrade.jade.state", Component.translatable("fairtrade.state." + state), priceText);
		tooltip.add(line.copy().withStyle(state.equals(TraderState.AT_SHOP.key()) ? ChatFormatting.GREEN : ChatFormatting.GOLD));
		if (data.getBooleanOr(JadeVillagerData.STRIKING, false)) {
			tooltip.add(Component.translatable("fairtrade.board.striking").withStyle(ChatFormatting.RED));
		}

		// A market day or a day off at its village.
		String day = data.getStringOr(JadeVillagerData.DAY, VillageCalendar.DayType.WORK.key());
		if (!day.equals(VillageCalendar.DayType.WORK.key())) {
			tooltip.add(Component.translatable("fairtrade.calendar.day_type." + day).withStyle(day.equals(VillageCalendar.DayType.MARKET.key()) ? ChatFormatting.GOLD : ChatFormatting.BLUE));
		}

		if (data.getBooleanOr(JadeVillagerData.NIGHT_SHIFT, false)) {
			tooltip.add(Component.translatable("fairtrade.state.night_shift").withStyle(ChatFormatting.YELLOW));
		}

		if (data.getBooleanOr(JadeVillagerData.ON_BREAK, false)) {
			tooltip.add(Component.translatable("fairtrade.inspect.on_break").withStyle(ChatFormatting.GREEN));
		}

		String fatigue = data.getStringOr(JadeVillagerData.FATIGUE, FatigueMath.Level.RESTED.key());
		if (fatigue.equals(FatigueMath.Level.COLLAPSED.key())) {
			tooltip.add(Component.translatable("fairtrade.laws.sick_leave", data.getIntOr(JadeVillagerData.SICK_HOURS, 0)).withStyle(ChatFormatting.RED));
		} else if (!fatigue.equals(FatigueMath.Level.RESTED.key())) {
			tooltip.add(Component.translatable("fairtrade.fatigue." + fatigue).withStyle(ChatFormatting.YELLOW));
		}

		String mood = data.getStringOr(JadeVillagerData.MOOD, LeisureMath.Mood.FINE.key());
		if (!mood.equals(LeisureMath.Mood.FINE.key())) {
			tooltip.add(Component.translatable("fairtrade.jade.mood." + mood, data.getIntOr(JadeVillagerData.DAYS_INDOORS, 0))
				.withStyle(mood.equals(LeisureMath.Mood.GLOOMY.key()) ? ChatFormatting.RED : ChatFormatting.YELLOW));
		}

		if (data.getBooleanOr(Elders.JADE_ELDER, false)) {
			tooltip.add(Component.translatable("fairtrade.jade.elder").withStyle(ChatFormatting.GOLD));
		}

		// How this villager treats the player who looks; the server sends the points in creative mode only.
		String affinity = data.getStringOr(Affinity.BAND, "");
		if (!affinity.isEmpty() && config.get(JadeVillagerData.AFFINITY_UID)) {
			Component band = Component.translatable("fairtrade.affinity.band." + affinity);
			int points = data.getIntOr(Affinity.POINTS, -1);
			int discount = data.getIntOr(Affinity.DISCOUNT, 0);
			Component bond = points < 0 ? Component.translatable("fairtrade.jade.affinity", band) : Component.translatable("fairtrade.jade.affinity.points", band, points);
			// What the bond takes off this villager's prices for the player who looks.
			tooltip.add((discount > 0 ? bond.copy().append(Component.translatable("fairtrade.jade.affinity.discount", AffinityMath.discountText(discount))) : bond.copy())
				.withStyle(ChatFormatting.LIGHT_PURPLE));
			// A friend that gives no discount now says why: a tired villager sells at the full price.
			String reasons = data.getStringOr(Affinity.REASONS, "");
			if (!reasons.isEmpty()) {
				Component why = Component.empty();
				String[] keys = reasons.split(",");
				for (int i = 0; i < keys.length; i++) {
					why = why.copy().append(i == 0 ? "" : ", ").append(Component.translatable("fairtrade.affinity.reason." + keys[i]));
				}

				tooltip.add(Component.translatable("fairtrade.jade.affinity.no_discount", why).withStyle(ChatFormatting.GRAY));
			}
		}
	}

	@Override
	public Identifier getUid() {
		return JadeVillagerData.UID;
	}
}
