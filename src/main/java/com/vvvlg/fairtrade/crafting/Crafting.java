package com.vvvlg.fairtrade.crafting;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.command.DemoBuilder;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.core.TraderFacts;
import com.vvvlg.fairtrade.market.Markets;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trader.TraderInspector;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import org.jspecify.annotations.Nullable;

/**
 * Villagers make what they sell: when an offer the villager sells runs out, it makes more at its shop, in its work
 * hours, a few minutes of work (less in a better shop), and then sells it again. Each offer is made again at most a
 * few times a day; vanilla's restocks still come as well. A villager without a shop waits for those, as in vanilla.
 * What a villager buys (sticks, wheat) goes through the village market instead.
 */
public final class Crafting {
	public static final Attachment<CraftingState> STATE = Platform.INSTANCE.attachment(FairTrade.id("crafting"), CraftingState.CODEC);
	private static final int UPDATE_INTERVAL = 20;
	private static final int TICKS_PER_MINUTE = 20 * 60;
	/** How far from its workstation a villager still works: its stations are up to 10 blocks away (WorkRoutine.REACH). */
	public static final double WORKPLACE = 12.0;

	private Crafting() {
	}

	/** Loads the classes, which register the attachment types. */
	public static void init() {
		WorkRoutine.init();
	}

	public static boolean enabled() {
		FairTradeConfig config = ConfigManager.get();
		return config.enabled && config.crafting.enabled;
	}

	/**
	 * After a trade: an offer the villager sells has just run out, so it will make more, if it has a shop and hasn't
	 * made that one too often today. Tells the trading player how long it will take.
	 */
	public static void onTrade(Villager villager, ServerLevel level, @Nullable ServerPlayer player, MerchantOffer offer) {
		if (!enabled() || !offer.isOutOfStock() || Markets.isPurchase(offer)) {
			return;
		}

		int index = villager.getOffers().indexOf(offer);
		CraftingState state = state(villager, level);
		if (index < 0 || state.making(index)) {
			return;
		}

		FairTradeConfig config = ConfigManager.get();
		Component item = offer.getResult().getHoverName();
		if (state.madeToday(index) >= config.crafting.timesPerDay) {
			tell(player, ServerText.tr("fairtrade.crafting.enough_today", item));
			return;
		}

		TraderInspector.Inspection inspection = TraderInspector.inspect(villager, level, config, false);
		int tier = inspection.shop() != null ? inspection.shop().tier() : 0;
		if (tier <= 0) {
			tell(player, ServerText.tr("fairtrade.crafting.no_shop", item));
			return;
		}

		int duration = (int) Math.round(config.crafting.minutes(tier) * TICKS_PER_MINUTE);
		STATE.set(villager, state.withJob(new CraftingState.Job(index, 0, duration)));
		tell(player, ServerText.tr("fairtrade.crafting.started", item, minutesLeft(state.jobs(), duration), verb(villager)));
	}

	/**
	 * A demo villager ({@code /fairtrade demo}) with nothing to make sells out of its first goods and makes them, as
	 * often as it likes: so the demo always shows the villagers at work. False if it has no shop or nothing to sell.
	 */
	public static boolean showOff(Villager villager, ServerLevel level) {
		MerchantOffers offers = villager.getOffers();
		TraderInspector.Inspection inspection = TraderInspector.inspect(villager, level, ConfigManager.get(), false);
		int tier = inspection.shop() != null ? inspection.shop().tier() : 0;
		for (int index = 0; index < offers.size() && tier > 0; index++) {
			MerchantOffer offer = offers.get(index);
			if (!Markets.isPurchase(offer)) {
				offer.setToOutOfStock();
				int duration = (int) Math.round(ConfigManager.get().crafting.minutes(tier) * TICKS_PER_MINUTE);
				STATE.set(villager, state(villager, level).withJob(new CraftingState.Job(index, 0, duration)));
				return true;
			}
		}

		return false;
	}

	private static boolean demo(Villager villager) {
		return villager.entityTags().contains(DemoBuilder.ENTITY_TAG);
	}

	/** When a trade opens with a villager busy making something: what, and how long it has still to go. */
	public static void onTradeOpened(Villager villager, ServerPlayer player) {
		CraftingState state = STATE.get(villager);
		if (!enabled() || state == null || state.jobs().isEmpty()) {
			return;
		}

		MerchantOffers offers = villager.getOffers();
		CraftingState.Job last = state.jobs().getLast();
		if (last.offer() < offers.size()) {
			tell(player, ServerText.tr("fairtrade.crafting.busy", offers.get(last.offer()).getResult().getHoverName(),
				minutesLeft(state.jobs(), 0)));
		}
	}

	/**
	 * Whether the villager is making this offer. Vanilla's restocks leave it alone meanwhile: the player was told to
	 * come back in a few minutes, and a restock at the workstation brought the sword back seconds later.
	 */
	public static boolean beingMade(Villager villager, MerchantOffer offer) {
		CraftingState state = STATE.get(villager);
		return state != null && !state.jobs().isEmpty() && enabled() && state.making(villager.getOffers().indexOf(offer));
	}

	/** What the villager is making: the offers' indices, the one being made now first. */
	public static List<CraftingState.Job> jobs(Villager villager) {
		CraftingState state = STATE.get(villager);
		return state == null ? List.of() : state.jobs();
	}

	/** Called every server tick of every villager; does its work once a second, only for villagers making something. */
	public static void tick(Villager villager, ServerLevel level) {
		if ((villager.tickCount + villager.getId()) % UPDATE_INTERVAL != 0) {
			return;
		}

		// What it held for its work goes when the work stops (it stays if the game stopped while it worked). Only that:
		// vanilla puts things in its hands too (the trades it shows a player).
		if (!WorkRoutine.atWork(villager) && villager.getTradingPlayer() == null && WorkRoutine.isWorkItem(villager.getMainHandItem())) {
			villager.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		}

		CraftingState state = STATE.get(villager);
		if (state == null || state.jobs().isEmpty() || !enabled()) {
			if (enabled() && demo(villager) && villager.getTradingPlayer() == null && working(villager, level)) {
				showOff(villager, level);
			}

			return;
		}

		// An offer back in stock (vanilla restocked it) or gone (a new trade set) needs no making.
		MerchantOffers offers = villager.getOffers();
		List<CraftingState.Job> jobs = new ArrayList<>(state.jobs().stream()
			.filter(job -> job.offer() < offers.size() && offers.get(job.offer()).isOutOfStock())
			.toList());
		// Not while a trade is open: the trade may be showing offers sold out that aren't, and puts them back at its end.
		if (!jobs.isEmpty() && villager.getTradingPlayer() == null && working(villager, level)) {
			CraftingState.Job job = jobs.getFirst();
			CraftingState.Job worked = new CraftingState.Job(job.offer(), job.progress() + UPDATE_INTERVAL, job.duration());
			if (worked.ticksLeft() > 0) {
				jobs.set(0, worked);
			} else {
				jobs.removeFirst();
				offers.get(job.offer()).resetUses();
				state = state.on(today(level)).made(job.offer());
				finished(villager, level);
			}
		}

		STATE.set(villager, state.withJobs(jobs));
	}

	/**
	 * In its work hours, with a shop, and at it: near enough to its workstation to be at one of its stations (a forge's
	 * lava may be farther than the counter). Not in a boat, not locked in.
	 */
	static boolean working(Villager villager, ServerLevel level) {
		TraderInspector.Inspection inspection = TraderInspector.inspect(villager, level, ConfigManager.get(), false);
		TraderFacts facts = inspection.facts();
		return facts.workHours() && facts.hasShop() && !facts.inVehicle() && !facts.confined() && inspection.distance() <= WORKPLACE;
	}

	private static void finished(Villager villager, ServerLevel level) {
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, villager.getX(), villager.getY() + 1.8, villager.getZ(), 6, 0.3, 0.3, 0.3, 0.0);
		SoundEvent sound = villager.getVillagerData().profession().value().workSound();
		if (sound != null) {
			level.playSound(null, villager.blockPosition(), sound, SoundSource.NEUTRAL, 1.0F, 1.0F);
		}
	}

	private static CraftingState state(Villager villager, ServerLevel level) {
		CraftingState state = STATE.get(villager);
		long today = today(level);
		return state == null ? CraftingState.fresh(today) : state.on(today);
	}

	private static long today(ServerLevel level) {
		return LeisureMath.day(level.getOverworldClockTime());
	}

	/** Minutes until the last job is done, the jobs being made one after another; at least 1. */
	private static int minutesLeft(List<CraftingState.Job> jobs, int added) {
		int ticks = added;
		for (CraftingState.Job job : jobs) {
			ticks += job.ticksLeft();
		}

		return Math.max(1, (int) Math.ceil(ticks / (double) TICKS_PER_MINUTE));
	}

	/** "forge", "write", "catch": what this villager does to make its goods. */
	private static Component verb(Villager villager) {
		String profession = villager.getVillagerData().profession().unwrapKey().map(key -> key.identifier().getPath()).orElse("");
		String key = "fairtrade.crafting.verb." + profession;
		return ServerText.fallback(key) != null ? ServerText.tr(key) : ServerText.tr("fairtrade.crafting.verb.default");
	}

	private static void tell(@Nullable ServerPlayer player, Component message) {
		if (player != null && ConfigManager.get().messages.tradeFeedback) {
			player.sendOverlayMessage(message);
		}
	}
}
