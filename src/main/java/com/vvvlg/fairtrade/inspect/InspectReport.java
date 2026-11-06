package com.vvvlg.fairtrade.inspect;

import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.core.MarketMath;
import com.vvvlg.fairtrade.core.PriceMath;
import com.vvvlg.fairtrade.core.ShopScoring;
import com.vvvlg.fairtrade.core.TraderAssessment;
import com.vvvlg.fairtrade.core.TraderFacts;
import com.vvvlg.fairtrade.core.TraderState;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.laws.FatigueState;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.leisure.Leisure;
import com.vvvlg.fairtrade.market.Markets;
import com.vvvlg.fairtrade.market.VillageMarket;
import com.vvvlg.fairtrade.shop.ShopEvaluation;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trader.Competition;
import com.vvvlg.fairtrade.trader.TradeController;
import com.vvvlg.fairtrade.trader.TraderInspector;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.trading.MerchantOffer;

/** Builds the chat lines printed by /fairtrade inspect. */
final class InspectReport {
	private final List<Component> lines = new ArrayList<>();

	List<Component> lines() {
		return this.lines;
	}

	InspectReport header(Component title) {
		this.lines.add(Component.empty().append(Component.literal("== ")).append(title).append(Component.literal(" ==")).withStyle(ChatFormatting.GOLD));
		return this;
	}

	InspectReport line(Component line) {
		this.lines.add(line);
		return this;
	}

	/**
	 * @param xpMultiplier experience multiplier trades would get right now
	 */
	InspectReport state(TraderAssessment assessment, double xpMultiplier) {
		MutableComponent state = stateName(assessment.primary()).withStyle(assessment.atShop() ? ChatFormatting.GREEN : ChatFormatting.RED);
		Component price;
		if (assessment.refused()) {
			price = ServerText.tr("fairtrade.inspect.refused");
		} else if (assessment.atShop()) {
			price = ServerText.tr(
				"fairtrade.inspect.price_at_shop",
				tierName(assessment.shopTier()),
				PriceMath.percentText(assessment.multiplier()),
				PriceMath.percentText(xpMultiplier)
			);
		} else {
			price = ServerText.tr("fairtrade.inspect.price", PriceMath.percentText(assessment.multiplier()));
		}

		this.lines.add(ServerText.tr("fairtrade.inspect.state", state, price));
		if (assessment.villageHousePrice()) {
			this.lines.add(ServerText.tr("fairtrade.inspect.village_house_price", tierName(assessment.shopTier()), tierName(assessment.pricedTier()))
				.withStyle(ChatFormatting.DARK_AQUA));
		}

		if (assessment.penalties().size() > 1) {
			MutableComponent others = Component.empty();
			boolean first = true;
			for (TraderState penalty : assessment.penalties()) {
				if (penalty == assessment.primary()) {
					continue;
				}

				if (!first) {
					others.append(", ");
				}

				others.append(stateName(penalty));
				first = false;
			}

			this.lines.add(ServerText.tr("fairtrade.inspect.also", others).withStyle(ChatFormatting.GRAY));
		}

		return this;
	}

	/** Rival shops of the trade at the bell, and what they take off the price; only at the villager's shop. */
	InspectReport rivals(Villager villager, ServerLevel level, TraderAssessment assessment, FairTradeConfig config) {
		int rivals = assessment.atShop() ? Competition.rivals(villager, level, config) : 0;
		if (rivals > 0) {
			this.lines.add(ServerText.tr("fairtrade.inspect.rivals", rivals, PriceMath.percentText(Competition.multiplier(rivals, config)))
				.withStyle(ChatFormatting.DARK_AQUA));
		}

		return this;
	}

	/** Which working day the villager keeps, and how tired it is. */
	InspectReport laws(Villager villager, ServerLevel level, FairTradeConfig config) {
		if (!Laws.appliesTo(villager)) {
			return this;
		}

		Laws.Governing governing = Laws.governing(villager, level);
		WorkSchedule schedule = governing.schedule();
		if (governing.source() == Laws.Source.DEFAULT) {
			this.lines.add(ServerText.tr("fairtrade.inspect.schedule_default").withStyle(ChatFormatting.GRAY));
		} else {
			this.lines.add(ServerText.tr("fairtrade.inspect.work." + governing.source().key(), schedule.workSpans(), schedule.workHours(),
				clock(schedule.bedtime())));
			if (Laws.onBreak(villager, level)) {
				this.lines.add(ServerText.tr("fairtrade.inspect.on_break").withStyle(ChatFormatting.GREEN));
			}
		}

		if (!Laws.fatigueApplies(villager)) {
			return this;
		}

		FatigueState fatigue = Laws.fatigue(villager);
		FatigueMath.Level fatigueLevel = Laws.level(villager);
		if (fatigueLevel == FatigueMath.Level.COLLAPSED) {
			boolean cleric = Laws.hasCleric(villager, level, config.laws);
			this.lines.add(ServerText.tr(cleric ? "fairtrade.laws.sick_leave_cleric" : "fairtrade.laws.sick_leave", (int) Math.ceil(fatigue.sickHoursLeft()))
				.withStyle(ChatFormatting.RED));
		} else {
			double law = TradeController.fatigueMultiplier(villager, level, config.laws);
			this.lines.add(ServerText.tr("fairtrade.inspect.fatigue", ServerText.tr("fairtrade.fatigue." + fatigueLevel.key()), (int) Math.round(fatigue.value()),
				PriceMath.percentText(law)).withStyle(fatigueLevel == FatigueMath.Level.RESTED ? ChatFormatting.GRAY : ChatFormatting.GOLD));
		}

		return this;
	}

	/** What the village calendar does to its prices and its day: a market, a day off, a night shift. */
	InspectReport calendar(Villager villager, ServerLevel level, FairTradeConfig config) {
		if (!Laws.appliesTo(villager) || !config.calendar.enabled) {
			return this;
		}

		switch (Laws.dayType(villager, level)) {
			case DAY_OFF -> this.lines.add(ServerText.tr("fairtrade.inspect.calendar.day_off").withStyle(ChatFormatting.BLUE));
			case MARKET -> this.lines.add(ServerText.tr("fairtrade.inspect.calendar.market", PriceMath.percentText(config.calendar.marketPrice)).withStyle(ChatFormatting.GOLD));
			default -> {
			}
		}

		if (Laws.nightShift(villager, level)) {
			this.lines.add(ServerText.tr("fairtrade.inspect.calendar.night_shift", PriceMath.percentText(config.calendar.nightShiftPrice)).withStyle(ChatFormatting.GOLD));
		}

		return this;
	}

	/** Whether the villager goes out in its free time, and what boredom does to it if not. */
	InspectReport leisure(Villager villager, FairTradeConfig config) {
		if (!Leisure.appliesTo(villager)) {
			return this;
		}

		LeisureMath.Mood mood = Leisure.mood(villager);
		if (mood == LeisureMath.Mood.FINE) {
			String key = Leisure.wentOutToday(villager) ? "fairtrade.inspect.leisure.went_out" : "fairtrade.inspect.leisure.fine";
			this.lines.add(ServerText.tr(key).withStyle(ChatFormatting.GRAY));
			return this;
		}

		this.lines.add(ServerText.tr("fairtrade.inspect.leisure." + mood.key(), Leisure.days(villager), PriceMath.percentText(Leisure.priceMultiplier(villager)))
			.withStyle(mood == LeisureMath.Mood.GLOOMY ? ChatFormatting.RED : ChatFormatting.GOLD));
		this.lines.add(ServerText.tr("fairtrade.inspect.leisure.hint", config.leisure.bellRadius, config.leisure.outingDistance).withStyle(ChatFormatting.GRAY));
		return this;
	}

	/** How long the village warehouse lasts in each good the villager buys, and what it does to the price. */
	InspectReport market(Villager villager, ServerLevel level, FairTradeConfig config) {
		if (!Markets.enabled()) {
			return this;
		}

		BlockPos bell = Laws.bellOf(villager, level);
		VillageMarket market = bell != null ? Markets.at(level, bell) : null;
		if (market == null) {
			this.lines.add(ServerText.tr("fairtrade.inspect.market.no_bell").withStyle(ChatFormatting.GRAY));
			return this;
		}

		MarketMath math = config.market.math();
		MutableComponent goods = Component.empty();
		Set<Identifier> listed = new HashSet<>();
		for (MerchantOffer offer : villager.getOffers()) {
			Identifier id = Markets.good(offer);
			if (!Markets.isPurchase(offer) || !listed.add(id)) {
				continue;
			}

			VillageMarket.Good good = market.goods().get(id);
			double days = Markets.days(good, market.villagers(), math);
			int wholeDays = good != null ? MarketMath.wholeDays(good.stock(), math.dailyUse(good.unit(), market.villagers())) : 0;
			MarketMath.Level stock = math.level(days);
			Component name = offer.getBaseCostA().getHoverName();
			Component text = stock == MarketMath.Level.FULL
				? ServerText.tr("fairtrade.inspect.market.full", name).withStyle(ChatFormatting.RED)
				: ServerText.tr(market.needs(id) ? "fairtrade.inspect.market.needed" : "fairtrade.inspect.market.good", name, wholeDays,
					PriceMath.percentText(math.price(days, market.needs(id))))
					.withStyle(stock == MarketMath.Level.DEFICIT ? ChatFormatting.GREEN : stock == MarketMath.Level.SURPLUS ? ChatFormatting.GOLD : ChatFormatting.GRAY);
			if (!goods.getSiblings().isEmpty()) {
				goods.append(Component.literal("; ").withStyle(ChatFormatting.GRAY));
			}

			goods.append(text);
		}

		this.lines.add(goods.getSiblings().isEmpty()
			? ServerText.tr("fairtrade.inspect.market.buys_nothing").withStyle(ChatFormatting.GRAY)
			: ServerText.tr("fairtrade.inspect.market", goods).withStyle(ChatFormatting.GRAY));
		return this;
	}

	private static String clock(int hour) {
		return String.format(Locale.ROOT, "%02d:00", hour);
	}

	InspectReport facts(TraderInspector.Inspection inspection, FairTradeConfig config) {
		TraderFacts facts = inspection.facts();
		this.fact(ServerText.tr("fairtrade.inspect.fact.vehicle", yesNo(facts.inVehicle())), !facts.inVehicle());
		this.fact(ServerText.tr("fairtrade.inspect.fact.confined", yesNo(facts.confined()), config.detection.minFreeArea), !facts.confined());
		this.fact(ServerText.tr("fairtrade.inspect.fact.work_hours", yesNo(facts.workHours()), activityName(inspection.scheduled().getName())), facts.workHours());
		if (inspection.anchor() == null) {
			this.fact(ServerText.tr("fairtrade.inspect.fact.no_job_site"), false);
		} else {
			this.fact(
				ServerText.tr("fairtrade.inspect.fact.distance", String.format(Locale.ROOT, "%.1f", inspection.distance()), formatRadius(config.detection.atShopRadius)),
				facts.atShop()
			);
		}

		return this;
	}

	InspectReport wandererFacts(TraderFacts facts, FairTradeConfig config) {
		this.fact(ServerText.tr("fairtrade.inspect.fact.vehicle", yesNo(facts.inVehicle())), !facts.inVehicle());
		this.fact(ServerText.tr("fairtrade.inspect.fact.confined", yesNo(facts.confined()), config.detection.minFreeArea), !facts.confined());
		return this;
	}

	InspectReport shop(ShopEvaluation shop) {
		ShopScoring.Score score = shop.score();
		BlockPos pos = shop.anchor();
		this.lines.add(ServerText.tr(
			"fairtrade.inspect.shop",
			pos.getX() + " " + pos.getY() + " " + pos.getZ(),
			tierName(score.tier()).withStyle(tierColor(score.tier())),
			score.points(),
			score.maxPoints(),
			shop.ruleId().toString()
		).withStyle(ChatFormatting.YELLOW));

		if (!shop.required().isEmpty()) {
			this.lines.add(ServerText.tr("fairtrade.inspect.required"));
			shop.required().forEach(this::report);
		}

		if (!shop.scored().isEmpty()) {
			this.lines.add(ServerText.tr("fairtrade.inspect.scored"));
			shop.scored().forEach(this::report);
		}

		if (score.tier() == 0) {
			this.lines.add(ServerText.tr("fairtrade.inspect.not_a_shop").withStyle(ChatFormatting.RED));
		} else if (score.atCeiling() && score.tier() < ShopScoring.MAX_TIER) {
			this.lines.add(ServerText.tr("fairtrade.inspect.house_ceiling", tierName(score.ceilingTier()), tierName(ShopScoring.MAX_TIER)).withStyle(ChatFormatting.DARK_AQUA));
		} else if (score.nextTier() < 0) {
			this.lines.add(ServerText.tr("fairtrade.inspect.max_tier").withStyle(ChatFormatting.GREEN));
		} else if (!score.nextTierReachable()) {
			this.lines.add(ServerText.tr("fairtrade.inspect.next_tier_unreachable", tierName(score.nextTier()), score.maxPoints()).withStyle(ChatFormatting.GRAY));
		} else {
			if (score.pointsToNextTier() > 0) {
				this.lines.add(ServerText.tr("fairtrade.inspect.next_tier", tierName(score.nextTier()), score.pointsToNextTier()).withStyle(ChatFormatting.AQUA));
			}

			if (score.nextTierLocked()) {
				this.lines.add(ServerText.tr("fairtrade.inspect.next_tier_locked", tierName(score.nextTier())).withStyle(ChatFormatting.GOLD));
			}
		}

		return this;
	}

	private void report(ShopEvaluation.Report report) {
		MutableComponent line = Component.literal(report.passed() ? "  [+] " : "  [-] ")
			.withStyle(report.passed() ? ChatFormatting.GREEN : ChatFormatting.RED);
		if (report.points() > 0) {
			line.append(Component.literal("+" + report.points() + " ").withStyle(ChatFormatting.AQUA));
		}

		line.append(report.condition().describe().copy().withStyle(ChatFormatting.WHITE));
		if (report.detail() != null) {
			line.append(Component.literal(" - ").withStyle(ChatFormatting.DARK_GRAY));
			line.append(report.detail().copy().withStyle(ChatFormatting.GRAY));
		}

		if (report.requiredFor() > 0) {
			line.append(ServerText.tr("fairtrade.inspect.must_for", tierName(report.requiredFor())).withStyle(ChatFormatting.GOLD));
		} else if (report.fromTier() > 2) {
			line.append(ServerText.tr("fairtrade.inspect.points_for", tierName(report.fromTier())).withStyle(ChatFormatting.DARK_AQUA));
		} else if (report.grantsTier() > 0) {
			line.append(ServerText.tr("fairtrade.inspect.grants", tierName(report.grantsTier())).withStyle(ChatFormatting.DARK_AQUA));
		}

		this.lines.add(line);
	}

	/** Stall, shop or store: what the tier is called. */
	static MutableComponent tierName(int tier) {
		return ServerText.tr("fairtrade.tier." + Math.clamp(tier, 0, ShopScoring.MAX_TIER));
	}

	private void fact(Component text, boolean good) {
		this.lines.add(Component.literal(good ? "  [+] " : "  [-] ").withStyle(good ? ChatFormatting.GREEN : ChatFormatting.RED)
			.append(text.copy().withStyle(ChatFormatting.WHITE)));
	}

	static MutableComponent stateName(TraderState state) {
		return ServerText.tr("fairtrade.state." + state.key());
	}

	private static Component activityName(String activity) {
		String key = "fairtrade.activity." + activity;
		String fallback = ServerText.fallback(key);
		return Component.translatableWithFallback(key, fallback != null ? fallback : activity);
	}

	private static Component yesNo(boolean value) {
		return ServerText.tr(value ? "fairtrade.inspect.yes" : "fairtrade.inspect.no");
	}

	private static String formatRadius(double radius) {
		return radius == Math.rint(radius) ? String.valueOf((int) radius) : String.format(Locale.ROOT, "%.1f", radius);
	}

	private static ChatFormatting tierColor(int tier) {
		return switch (tier) {
			case 0 -> ChatFormatting.RED;
			case 1 -> ChatFormatting.WHITE;
			case 2 -> ChatFormatting.AQUA;
			default -> ChatFormatting.LIGHT_PURPLE;
		};
	}
}
