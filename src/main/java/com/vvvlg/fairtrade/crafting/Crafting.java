package com.vvvlg.fairtrade.crafting;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.command.DemoBuilder;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.core.TraderFacts;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.market.Markets;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.speech.Speech;
import com.vvvlg.fairtrade.speech.SpeechLines;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trader.TraderInspector;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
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
		Restocks.init();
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
			tell(villager, player, ServerText.tr("fairtrade.crafting.enough_today", item));
			return;
		}

		TraderInspector.Inspection inspection = TraderInspector.inspect(villager, level, config, false);
		int tier = inspection.shop() != null ? inspection.shop().tier() : 0;
		if (tier <= 0) {
			tell(villager, player, ServerText.tr("fairtrade.crafting.no_shop", item));
			return;
		}

		Lacks lacks = lacks(level, villager, offer.getResult().getItem());
		if (lacks.key() != null) {
			tell(villager, player, ServerText.tr("fairtrade.crafting.cannot", item, need(lacks.key())));
			return;
		}

		int duration = (int) Math.round(config.crafting.minutes(tier) * TICKS_PER_MINUTE);
		STATE.set(villager, state.withJob(new CraftingState.Job(index, 0, duration)));
		int minutes = minutesLeft(state.jobs(), duration);
		tell(villager, player, lacks.flaws().isEmpty() ? Speech.pick(SpeechLines.CRAFTING_STARTED, villager.getRandom(), item, minutes, verb(villager))
			: ServerText.tr("fairtrade.crafting.started_worse", item, minutes, verb(villager)));
	}

	/**
	 * What the villager's shop lacks for making the item, as it stands: a key step it can't do (no forge it can get
	 * to for an iron sword), and the steps whose lack makes it come out worse (no grindstone to sharpen it).
	 */
	public record Lacks(WorkSteps.@Nullable Step key, List<WorkSteps.Step> flaws) {
		static final Lacks NOTHING = new Lacks(null, List.of());
	}

	public static Lacks lacks(ServerLevel level, Villager villager, Item made) {
		if (!ConfigManager.get().crafting.stationsMatter) {
			return Lacks.NOTHING;
		}

		WorkSteps.Step key = null;
		List<WorkSteps.Step> flaws = new ArrayList<>();
		for (WorkSteps.Step step : WorkRoutine.missingSteps(level, villager, made)) {
			if (step.need() == WorkSteps.Need.KEY && key == null) {
				key = step;
			} else if (step.need() == WorkSteps.Need.QUALITY && flaws.stream().noneMatch(flaw -> step.flaw().equals(flaw.flaw()))) {
				flaws.add(step);
			}
		}

		return new Lacks(key, flaws);
	}

	/** "no forge I can get to": what a key step needs, for the villager to say. */
	public static Component need(WorkSteps.Step step) {
		String key = "fairtrade.crafting.need." + (step.station() == null ? "workstation" : step.station().name());
		return ServerText.fallback(key) != null ? ServerText.tr(key) : ServerText.tr("fairtrade.crafting.need.default");
	}

	/**
	 * The offer's goods as made this time: as they should be, or worse for each step the villager couldn't do. Tools,
	 * weapons and armor wear a quarter of their durability for each, with a line saying why (not sharpened); goods
	 * by the stack come fewer, a third less for each. What they were is kept, and they are given back their quality
	 * when made properly again or restocked.
	 */
	private static CraftingState quality(Villager villager, CraftingState state, int index, List<WorkSteps.Step> flaws) {
		CraftingState restored = restore(villager, state, index);
		if (flaws.isEmpty()) {
			return restored;
		}

		ItemStack goods = villager.getOffers().get(index).getResult();
		ItemLore lore = goods.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
		CraftingState.Worn worn = new CraftingState.Worn(index, goods.getCount(), goods.getDamageValue(), lore.lines().size());
		if (goods.isDamageableItem()) {
			int max = goods.getMaxDamage();
			goods.setDamageValue(Math.min(max - 1, worn.damage() + max * flaws.size() / 4));
			for (WorkSteps.Step flaw : flaws) {
				lore = lore.withLineAdded(ServerText.tr("fairtrade.crafting.flaw." + flaw.flaw()).withStyle(ChatFormatting.RED));
			}

			goods.set(DataComponents.LORE, lore);
		} else if (worn.count() > 1) {
			goods.setCount(Math.max(1, Math.round(worn.count() * (1.0F - flaws.size() / 3.0F))));
		} else {
			return restored;
		}

		return restored.withWorn(worn);
	}

	/** The offer's goods as they were before they were made worse. */
	private static CraftingState restore(Villager villager, CraftingState state, int index) {
		Optional<CraftingState.Worn> worn = state.worn(index);
		if (worn.isEmpty() || index >= villager.getOffers().size()) {
			return worn.isEmpty() ? state : state.withoutWorn(index);
		}

		ItemStack goods = villager.getOffers().get(index).getResult();
		goods.setCount(worn.get().count());
		goods.setDamageValue(worn.get().damage());
		ItemLore lore = goods.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
		if (worn.get().loreLines() == 0) {
			goods.remove(DataComponents.LORE);
		} else if (lore.lines().size() > worn.get().loreLines()) {
			goods.set(DataComponents.LORE, new ItemLore(lore.lines().subList(0, worn.get().loreLines())));
		}

		return state.withoutWorn(index);
	}

	/** Vanilla restocked the offer: its goods are as they should be again. */
	public static void restocked(Villager villager, MerchantOffer offer) {
		CraftingState state = STATE.get(villager);
		int index = villager.getOffers().indexOf(offer);
		if (state != null && index >= 0 && state.worn(index).isPresent()) {
			STATE.set(villager, restore(villager, state, index));
		}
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
			if (!Markets.isPurchase(offer) && lacks(level, villager, offer.getResult().getItem()).key() == null) {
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
			tell(villager, player, Speech.pick(SpeechLines.CRAFTING_BUSY, villager.getRandom(), offers.get(last.offer()).getResult().getHoverName(),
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

		// The same for an oven it lit: it goes out if the game stopped while it worked there.
		WorkRoutine.putOutLeftLit(villager, level);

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
			if (worked.ticksLeft() > 0 || !villager.onGround()) {
				// Done once it stands on the ground: what its shop lacks is found with its pathfinder, which plans
				// from there.
				jobs.set(0, worked);
			} else {
				jobs.removeFirst();
				Lacks lacks = lacks(level, villager, offers.get(job.offer()).getResult().getItem());
				// A key station gone while it worked (the forge's lava taken away): nothing comes of it, the offer
				// waits for a restock.
				if (lacks.key() == null) {
					// As a vanilla restock does it: the demand from the sold-out offer first, then its uses.
					offers.get(job.offer()).updateDemand();
					offers.get(job.offer()).resetUses();
					state = quality(villager, state.on(today(level)).made(job.offer()), job.offer(), lacks.flaws());
					finished(villager, level);
				}
			}
		}

		STATE.set(villager, state.withJobs(jobs));
	}

	/**
	 * In its work hours, with a shop, and at it: near enough to its workstation to be at one of its stations (a forge's
	 * lava may be farther than the counter). Not in a boat, not locked in.
	 */
	public static boolean working(Villager villager, ServerLevel level) {
		TraderInspector.Inspection inspection = TraderInspector.inspect(villager, level, ConfigManager.get(), false);
		TraderFacts facts = inspection.facts();
		// At the market a villager sells, it doesn't make anything.
		return facts.workHours() && facts.hasShop() && !facts.inVehicle() && !facts.confined() && inspection.distance() <= WORKPLACE
			&& !Laws.marketHours(villager, level);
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

	/** The villager tells the trading player (over its head, or over the hotbar). */
	private static void tell(Villager villager, @Nullable ServerPlayer player, Component words) {
		if (player != null && ConfigManager.get().messages.tradeFeedback) {
			Speech.sayTo(player, Speech.line(villager, words).overlay());
		}
	}
}
