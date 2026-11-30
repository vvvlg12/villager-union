package com.vvvlg.fairtrade.compat;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.affinity.Affinity;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.PriceMath;
import com.vvvlg.fairtrade.core.TraderAssessment;
import com.vvvlg.fairtrade.core.StateResolver;
import com.vvvlg.fairtrade.laws.FatigueState;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.leisure.Leisure;
import com.vvvlg.fairtrade.trader.TradeController;
import com.vvvlg.fairtrade.trader.TraderInspector;
import com.vvvlg.fairtrade.trust.Elders;
import com.vvvlg.fairtrade.union.Union;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;

import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IServerDataProvider;

/**
 * Jade integration, server side: what the villager under the crosshair is up to, worked out on the server (where
 * shops, laws and fatigue live) and sent with Jade's own data request. Only loaded when Jade is installed.
 */
public final class JadeVillagerData implements IServerDataProvider<EntityAccessor> {
	public static final JadeVillagerData INSTANCE = new JadeVillagerData();
	public static final Identifier UID = FairTrade.id("villager");
	/** Jade's own switch for the line on how the villager treats the player who looks. */
	public static final Identifier AFFINITY_UID = FairTrade.id("villager_affinity");

	public static final String STATE = "fairtrade_state";
	public static final String TIER = "fairtrade_tier";
	public static final String PRICE = "fairtrade_price";
	public static final String FATIGUE = "fairtrade_fatigue";
	public static final String SICK_HOURS = "fairtrade_sick_hours";
	public static final String MOOD = "fairtrade_mood";
	public static final String DAYS_INDOORS = "fairtrade_days_indoors";
	public static final String STRIKING = "fairtrade_striking";
	public static final String DAY = "fairtrade_day";
	public static final String NIGHT_SHIFT = "fairtrade_night_shift";
	public static final String ON_BREAK = "fairtrade_on_break";

	private JadeVillagerData() {
	}

	@Override
	public void appendServerData(CompoundTag data, EntityAccessor accessor) {
		FairTradeConfig config = ConfigManager.get();
		if (!config.enabled || !(accessor.getEntity() instanceof Villager villager) || !(villager.level() instanceof ServerLevel level)
			|| villager.isBaby()) {
			return;
		}

		TraderInspector.Inspection inspection = TraderInspector.inspect(villager, level, config, false);
		TraderAssessment assessment = StateResolver.resolve(inspection.facts(), config.pricingSettings());
		data.putString(STATE, assessment.primary().key());
		data.putBoolean(STRIKING, Union.striking(villager, level));
		data.putInt(TIER, inspection.shop() != null ? inspection.shop().tier() : 0);
		data.putInt(PRICE, assessment.refused() ? Integer.MIN_VALUE
			: PriceMath.percent(TradeController.totalMultiplier(assessment.multiplier(), TradeController.wellbeingMultiplier(villager, level, config.laws)
				* TradeController.competitionMultiplier(villager, level, assessment, config), config.pricing)));
		if (Laws.appliesTo(villager)) {
			FatigueState fatigue = Laws.fatigue(villager);
			data.putString(FATIGUE, Laws.level(villager).key());
			data.putInt(SICK_HOURS, (int) Math.ceil(fatigue.sickHoursLeft()));
			data.putString(DAY, Laws.dayType(villager, level).key());
			data.putBoolean(NIGHT_SHIFT, Laws.nightShift(villager, level));
			data.putBoolean(ON_BREAK, Laws.onBreak(villager, level));
		}

		if (Leisure.appliesTo(villager)) {
			data.putString(MOOD, Leisure.mood(villager).key());
			data.putInt(DAYS_INDOORS, Leisure.days(villager));
		}

		// How it treats the player who looks, and nobody else: Jade asks for each viewer on their own.
		Affinity.describe(data, villager, accessor.getPlayer(), assessment);
		Elders.describe(data, villager, level);
	}

	@Override
	public Identifier getUid() {
		return UID;
	}
}
