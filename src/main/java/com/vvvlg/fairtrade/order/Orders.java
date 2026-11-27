package com.vvvlg.fairtrade.order;

import com.mojang.serialization.Codec;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.affinity.Affinity;
import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.crafting.Crafting;
import com.vvvlg.fairtrade.crafting.WorkAnimation;
import com.vvvlg.fairtrade.crafting.WorkRoutine;
import com.vvvlg.fairtrade.crafting.WorkSteps;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.leisure.Leisure;
import com.vvvlg.fairtrade.network.OrderAnswerPayload;
import com.vvvlg.fairtrade.network.OrderFormPayload;
import com.vvvlg.fairtrade.network.OrderQuotePayload;
import com.vvvlg.fairtrade.network.OrderReceivePayload;
import com.vvvlg.fairtrade.network.Signature;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.speech.Speech;
import com.vvvlg.fairtrade.speech.SpeechLines;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trader.VanillaDiscounts;
import com.vvvlg.fairtrade.version.VersionBridge;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;

import org.jspecify.annotations.Nullable;

/**
 * Special orders. A master (level 5) of a craft (a smith, a librarian, a cartographer, a fletcher, a mason) says so
 * when it gets there, and from then on its trading screen has a Special order button: the master names its figures
 * (half the price now, the rest later, so many days of work) and the player accepts or declines. A player without the
 * mod on their client gets the order as the last trade instead. The price is the configured one with the same
 * discounts and floor as any offer (see {@link OrderMath#quote}). It takes orders in a store with the key stations of
 * its trade. Accepted, the player gets a ticket, and the villager works on the order for days of its work hours at its
 * shop, going round its stations, with a break after each round. It trades only on its breaks (and out of its work
 * hours), and then only its first level's offers. Once it is done, whoever brings the ticket and the rest of the price
 * gets it: the master holds it up for everybody to see, then hands it over, and only then does the player find out
 * what it is ({@link OrderGoods}). How well it came out depends on luck, on how tired or gloomy the villager was over
 * the work, and on the stations it had.
 */
public final class Orders {
	public static final Attachment<OrderState> STATE = Platform.INSTANCE.attachment(FairTrade.id("order"), OrderState.CODEC);
	/** Not saved: when the villager last looked whether its shop has the key stations for the order, and what it found. */
	private static final Attachment<StationCheck> STATIONS = Platform.INSTANCE.attachment(FairTrade.id("order_stations"), null);
	/** Saved: the day the order has stood still since (see {@link #stalled}); gone once work on it goes on. */
	private static final Attachment<Long> STALLED_SINCE = Platform.INSTANCE.attachment(FairTrade.id("order_stalled_since"), Codec.LONG);
	/** Marks an order ticket, with the order's number and the villager it is for. */
	private static final String MARK = "fairtrade_order";
	private static final int UPDATE_INTERVAL = 20;
	/** Ticks of work in a villager's day: vanilla's work hours go from 2000 to 9000. */
	public static final int WORK_DAY = 7000;
	private static final int WORK_HOUR = 1000;
	/** How often a villager working on an order looks whether it still has the key stations. */
	private static final int STATION_CHECK_TICKS = 20 * 60;
	/** Not saved: the order the villager offered the player in the trade just opened, to accept from its screen. */
	private static final Attachment<Quote> QUOTE = Platform.INSTANCE.attachment(FairTrade.id("order_quote"), null);
	/** Not saved: the villager's level when last looked at, to see it become a master. */
	private static final Attachment<Integer> SEEN_LEVEL = Platform.INSTANCE.attachment(FairTrade.id("seen_level"), null);
	/** Not saved: the master handing an order over. Nothing is paid or given before the end of it. */
	private static final Attachment<Ceremony> CEREMONY = Platform.INSTANCE.attachment(FairTrade.id("order_ceremony"), null);
	/** The ticket's models, with the mod's content on (every client has them then). */
	private static final Identifier MODEL = FairTrade.id("order_ticket");
	private static final Identifier DONE_MODEL = FairTrade.id("order_ticket_done");
	/** Marks the copy of the order a master holds up before handing it over: only to look at. */
	private static final String SHOWN = "fairtrade_order_shown";
	/** An offer stands this long (ticks) after the trade it was made in. */
	private static final int QUOTE_TICKS = 20 * 60 * 5;
	/** Accepting needs the player this close to the master. */
	private static final double REACH = 8.0;
	/** Ticks the master holds the order up before handing it over. */
	private static final int CEREMONY_TICKS = 40;
	/** Villagers this close turn to look at an order handed over. */
	private static final double WATCH_RADIUS = 12.0;
	/** Ticks they keep looking, renewed each second of it. */
	private static final long WATCH_TICKS = 60L;

	private Orders() {
	}

	/** Loads the class, which registers the attachment types. */
	public static void init() {
	}

	public static boolean enabled() {
		FairTradeConfig config = ConfigManager.get();
		return config.enabled && config.orders.enabled;
	}

	private record StationCheck(long until, WorkSteps.@Nullable Step missing) {
	}

	/**
	 * An order ticket's data: the order's number and master, and what its form says (see {@link OrderForm}).
	 *
	 * @param profession  the master's profession (its id's path); empty on a ticket from before the forms
	 * @param name        the master's name, empty if it has none
	 * @param deposit     emeralds paid when ordering
	 * @param remainder   emeralds to pay when collecting
	 * @param days        days of work the master promised
	 * @param ordered     the in-game day it was ordered
	 * @param shopX       where the master's workshop is
	 * @param stage       as the ticket last heard: {@link OrderForm.Stage#WAITING}, {@link OrderForm.Stage#READY} or
	 *                    {@link OrderForm.Stage#DONE}
	 * @param signature   the customer's signature (see {@link Signature}); empty for an order bought as a trade
	 * @param received    the Received signature, once collected
	 */
	private record Ticket(int id, UUID villager, String profession, String name, int deposit, int remainder, int days, long ordered, int shopX,
		int shopZ, OrderForm.Stage stage, int[] signature, int[] received) {
		/** Stamped DONE or CANCELLED: only paper to read now. */
		boolean closed() {
			return this.stage == OrderForm.Stage.DONE || this.stage == OrderForm.Stage.CANCELLED;
		}

		Ticket at(OrderForm.Stage stage, int[] received) {
			return new Ticket(this.id, this.villager, this.profession, this.name, this.deposit, this.remainder, this.days, this.ordered, this.shopX,
				this.shopZ, stage, this.signature, received);
		}
	}

	/**
	 * The order a master offered a player.
	 *
	 * @param player    whom
	 * @param price     what it costs them
	 * @param duration  ticks of work it takes
	 * @param reason    why it can't take one now (no store, a key station missing); null if it can
	 * @param until     the game time the offer stands till
	 */
	private record Quote(UUID player, OrderMath.Quote price, int duration, @Nullable Component reason, long until) {
	}

	/**
	 * The master holding an order up before handing it over.
	 *
	 * @param player    to whom
	 * @param id        the order's number
	 * @param goods     what it made; empty for an order made only at the hand-over (see {@link #present})
	 * @param quality   how it came out
	 * @param until     the game time it hands it over
	 * @param received  the player's Received signature, for the ticket (empty from a client without the mod)
	 */
	private record Ceremony(UUID player, int id, List<ItemStack> goods, Quality quality, long until, int[] received) {
	}

	// ---- Taking an order ---------------------------------------------------------------------------------------------

	/** A master of a craft that takes orders, with none on hand: it has the Special order button. */
	private static boolean takesOrders(Villager villager) {
		return enabled() && villager.getVillagerData().level() >= OrderMath.MASTER && OrderGoods.takesOrders(WorkRoutine.professionOf(villager))
			&& !STATE.has(villager);
	}

	/**
	 * At the start of a trade the villager doesn't refuse: what an order would cost this player, at the prices of this
	 * trade (the mod's multiplier, the floor), for the trading screen's Special order button. A player without the mod
	 * on their client gets it as the last offer, for this trade only. Tier: the shop's, 0 away from it.
	 */
	public static void quote(Villager villager, ServerLevel level, ServerPlayer player, int tier, double multiplier, double floor) {
		removeOffers(villager);
		QUOTE.remove(villager);
		if (!takesOrders(villager)) {
			return;
		}

		FairTradeConfig.Orders config = ConfigManager.get().orders;
		WorkSteps.Step missing = tier >= 3 ? lacks(level, villager).key() : null;
		Component reason = tier < 3 ? ServerText.tr("fairtrade.order.needs_store")
			: missing != null ? ServerText.tr("fairtrade.order.needs_station", Crafting.need(missing)) : null;
		VanillaDiscounts discounts = VanillaDiscounts.of(villager, player);
		OrderMath.Quote price = OrderMath.quote(config.price, discounts.reputation(), discounts.cured(), discounts.heroAmplifier(), multiplier, floor);
		int duration = (int) Math.round(Math.max(0.01, config.workDays) * WORK_DAY);
		QUOTE.set(villager, new Quote(player.getUUID(), price, duration, reason, level.getGameTime() + QUOTE_TICKS));
		if (reason == null && !Platform.INSTANCE.canSend(player, OrderQuotePayload.TYPE)) {
			int id = 1 + villager.getRandom().nextInt(Integer.MAX_VALUE - 1);
			Ticket ticket = ticket(villager, id, price.deposit(), price.remainder(), OrderMath.days(duration / (double) WORK_DAY), level, new int[0]);
			villager.getOffers().add(new MerchantOffer(new ItemCost(Items.EMERALD, price.deposit()), item(ticket), 1, 0, 0.0F));
		}
	}

	/** Once the trading screen is open: the Special order button for a player with the mod, if the master offered one; it opens the order's form. */
	public static void sendQuote(Villager villager, ServerPlayer player, int containerId) {
		Quote quote = QUOTE.get(villager);
		if (quote == null || !quote.player().equals(player.getUUID()) || !Platform.INSTANCE.canSend(player, OrderQuotePayload.TYPE)) {
			return;
		}

		OrderMath.Quote price = quote.price();
		String profession = WorkRoutine.professionOf(villager);
		Platform.INSTANCE.send(player, OrderQuotePayload.of(containerId, villager.getId(), quote.reason() != null ? quote.reason() : Component.empty(),
			price.deposit(), price.remainder(), OrderMath.days(quote.duration() / (double) WORK_DAY), price.breakdown(),
			master(profession, name(villager)), goods(profession)));
	}

	/** The player signed the master's order form. A signature that isn't one (a client sending rubbish) is ignored. */
	public static void answer(ServerPlayer player, OrderAnswerPayload payload) {
		if (Signature.valid(payload.signature()) && player.level().getEntity(payload.villager()) instanceof Villager villager) {
			accept(player, villager, payload.signature());
		}
	}

	/**
	 * The player signs the order the master offered them: they pay the deposit and get the ticket with the terms and
	 * their signature, and it starts on it. Not if the offer is gone (another trade since, too long ago, too far away),
	 * it isn't signed or they can't pay.
	 */
	public static void accept(ServerPlayer player, Villager villager, List<Integer> signature) {
		Quote quote = QUOTE.get(villager);
		if (!Signature.valid(signature)) {
			return;
		}

		if (!(villager.level() instanceof ServerLevel level) || quote == null || !quote.player().equals(player.getUUID()) || quote.reason() != null
			|| level.getGameTime() > quote.until() || !takesOrders(villager) || !villager.isAlive() || player.distanceTo(villager) > REACH) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.order.offer_gone").withStyle(ChatFormatting.RED));
			return;
		}

		// Paid in creative mode too, as any trade.
		int deposit = quote.price().deposit();
		if (emeralds(player.getInventory()) < deposit) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.order.pay_deposit", deposit).withStyle(ChatFormatting.RED));
			villager.makeSound(SoundEvents.VILLAGER_NO);
			return;
		}

		takeEmeralds(player.getInventory(), deposit);

		QUOTE.remove(villager);
		int id = 1 + villager.getRandom().nextInt(Integer.MAX_VALUE - 1);
		int days = OrderMath.days(quote.duration() / (double) WORK_DAY);
		give(player, level, item(ticket(villager, id, deposit, quote.price().remainder(), days, level, Signature.stored(signature))));
		start(villager, player, id, deposit, quote.price().remainder(), quote.duration());
		villager.makeSound(SoundEvents.VILLAGER_YES);
	}

	private static void start(Villager villager, @Nullable ServerPlayer player, int id, int deposit, int remainder, int duration) {
		STATE.set(villager, OrderState.taken(id, player == null ? new UUID(0, 0) : player.getUUID(), deposit, remainder, duration));
		STALLED_SINCE.remove(villager);
		if (player != null) {
			player.sendSystemMessage(ServerText.tr("fairtrade.order.taken", villager.getDisplayName(), timeLeft(duration), remainder));
			FairTradeAdvancements.award(player, FairTradeAdvancements.SPECIAL_ORDER);
		}
	}

	/** The ticket for an order the villager takes now, with the terms and the customer's signature. */
	private static Ticket ticket(Villager villager, int id, int deposit, int remainder, int days, ServerLevel level, int[] signature) {
		BlockPos shop = shop(villager);
		return new Ticket(id, villager.getUUID(), WorkRoutine.professionOf(villager), name(villager), deposit, remainder, days,
			Days.today(level), shop.getX(), shop.getZ(), OrderForm.Stage.WAITING, signature, new int[0]);
	}

	/** The ticket as an item: paper that says who makes the order and what is left to pay, and opens its form. */
	private static ItemStack item(Ticket ticket) {
		CompoundTag order = new CompoundTag();
		order.putInt("id", ticket.id());
		order.putString("villager", ticket.villager().toString());
		order.putString("profession", ticket.profession());
		order.putString("name", ticket.name());
		order.putInt("deposit", ticket.deposit());
		order.putInt("remainder", ticket.remainder());
		order.putInt("days", ticket.days());
		order.putInt("ordered", (int) Math.clamp(ticket.ordered(), 0L, (long) Integer.MAX_VALUE));
		order.putIntArray("shop", new int[] {ticket.shopX(), ticket.shopZ()});
		order.putString("stage", ticket.stage().key());
		order.putIntArray("signature", ticket.signature());
		order.putIntArray("received", ticket.received());
		CompoundTag tag = new CompoundTag();
		tag.put(MARK, order);

		ItemStack stack = new ItemStack(Items.PAPER);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		stack.set(DataComponents.MAX_STACK_SIZE, 1);
		boolean done = ticket.closed();
		boolean cancelled = ticket.stage() == OrderForm.Stage.CANCELLED;
		stack.set(DataComponents.ITEM_NAME, ServerText.tr(cancelled ? "fairtrade.order.ticket.cancelled" : done ? "fairtrade.order.ticket.done" : "fairtrade.order.ticket")
			.withStyle(cancelled ? ChatFormatting.RED : done ? ChatFormatting.GREEN : ChatFormatting.GOLD));
		if (!done) {
			stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		}

		if (FairTradeContent.isRegistered()) {
			VersionBridge.itemModel(stack, done ? DONE_MODEL : MODEL);
		}

		Component state = switch (ticket.stage()) {
			case DONE -> ServerText.tr("fairtrade.order.ticket.collected").withStyle(ChatFormatting.DARK_GREEN);
			case CANCELLED -> ServerText.tr("fairtrade.order.ticket.cancelled_lore", ticket.deposit()).withStyle(ChatFormatting.DARK_RED);
			case READY -> ServerText.tr("fairtrade.order.ticket.ready").withStyle(ChatFormatting.GREEN);
			default -> ServerText.tr("fairtrade.order.ticket.remainder", ticket.remainder()).withStyle(ChatFormatting.GRAY);
		};
		stack.set(DataComponents.LORE, new ItemLore(List.of(
			ServerText.tr("fairtrade.order.ticket.maker", master(ticket.profession(), ticket.name()), ticket.shopX(), ticket.shopZ())
				.withStyle(ChatFormatting.GRAY),
			state,
			ServerText.tr(done ? "fairtrade.order.ticket.how_done" : "fairtrade.order.ticket.how").withStyle(ChatFormatting.DARK_GRAY)
		)));
		return stack;
	}

	private static @Nullable Ticket ticket(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null || !stack.is(Items.PAPER)) {
			return null;
		}

		Optional<CompoundTag> found = data.copyTag().getCompound(MARK);
		if (found.isEmpty()) {
			return null;
		}

		// A ticket from before the forms has only the number and the villager: the rest reads as nothing known.
		CompoundTag order = found.get();
		try {
			int[] shop = order.getIntArray("shop").orElse(new int[0]);
			return new Ticket(order.getIntOr("id", 0), UUID.fromString(order.getStringOr("villager", "")), order.getStringOr("profession", ""),
				order.getStringOr("name", ""), order.getIntOr("deposit", 0), order.getIntOr("remainder", 0), order.getIntOr("days", 0),
				order.getIntOr("ordered", 0), shop.length == 2 ? shop[0] : 0, shop.length == 2 ? shop[1] : 0,
				OrderForm.Stage.byKey(order.getStringOr("stage", "")), Signature.stored(Signature.read(order.getIntArray("signature").orElse(new int[0]))),
				Signature.stored(Signature.read(order.getIntArray("received").orElse(new int[0]))));
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	/** Whether the stack is a special order's ticket. */
	public static boolean isTicket(ItemStack stack) {
		return ticket(stack) != null;
	}

	/** Whether the stack is a cancelled order's ticket, stamped CANCELLED. */
	public static boolean isCancelled(ItemStack stack) {
		Ticket ticket = ticket(stack);
		return ticket != null && ticket.stage() == OrderForm.Stage.CANCELLED;
	}

	/** Whether the stack is a collected order's ticket, stamped DONE. */
	public static boolean isDone(ItemStack stack) {
		Ticket ticket = ticket(stack);
		return ticket != null && ticket.stage() == OrderForm.Stage.DONE;
	}

	/** The signatures on a ticket: the customer's, then the Received one; for tests. */
	public static List<List<Integer>> signatures(ItemStack stack) {
		Ticket ticket = ticket(stack);
		return ticket == null ? List.of() : List.of(Signature.read(ticket.signature()), Signature.read(ticket.received()));
	}

	/** "Weaponsmith" or "Weaponsmith Bob": the master on a form or ticket. */
	private static Component master(String profession, String name) {
		MutableComponent trade = profession.isEmpty() ? ServerText.tr("fairtrade.order.form.someone")
			: Component.translatable("entity.minecraft.villager." + profession);
		return name.isEmpty() ? trade : ServerText.tr("fairtrade.order.form.named", trade, name);
	}

	/** What a master of the profession makes on order. */
	private static Component goods(String profession) {
		return OrderGoods.takesOrders(profession) ? ServerText.tr("fairtrade.order.form.goods." + profession) : ServerText.tr("fairtrade.order.form.goods.any");
	}

	/** The villager's name if it was given one, else empty. */
	private static String name(Villager villager) {
		return villager.hasCustomName() && villager.getCustomName() != null ? villager.getCustomName().getString() : "";
	}

	/** Whether the offer is a special order's, which only lives while a trade is open. */
	public static boolean isOrderOffer(MerchantOffer offer) {
		return ticket(offer.getResult()) != null;
	}

	private static void removeOffers(Villager villager) {
		villager.getOffers().removeIf(Orders::isOrderOffer);
	}

	/**
	 * After a trade: if the order offer was taken, the villager starts on the order. True if it was the order offer,
	 * which is no business of crafting or the market.
	 */
	public static boolean onTrade(Villager villager, @Nullable ServerPlayer player, MerchantOffer offer) {
		Ticket ticket = ticket(offer.getResult());
		if (ticket == null) {
			return false;
		}

		if (!STATE.has(villager)) {
			// Bought as the last offer, by a player without the mod on their client.
			FairTradeConfig.Orders config = ConfigManager.get().orders;
			Quote quote = QUOTE.get(villager);
			QUOTE.remove(villager);
			start(villager, player, ticket.id(), offer.getCostA().getCount(), quote != null ? quote.price().remainder() : config.remainder(),
				quote != null ? quote.duration() : (int) Math.round(Math.max(0.01, config.workDays) * WORK_DAY));
		}

		return true;
	}

	// ---- Working on it -------------------------------------------------------------------------------------------------

	/**
	 * At the start of a trade: a villager working on an order sells nothing till it is done, but on its breaks. True if
	 * it refuses; a finished order waiting to be collected doesn't keep it from trading.
	 */
	public static boolean busy(Villager villager, ServerPlayer player) {
		OrderState order = inProgress(villager);
		if (order == null || onBreak(villager, order) || stalled(villager)) {
			return false;
		}

		villager.setUnhappyCounter(40);
		villager.makeSound(SoundEvents.VILLAGER_NO);
		Speech.sayTo(player, Speech.line(villager, Speech.pick(SpeechLines.BUSY, villager.getRandom(), timeLeft(order.ticksLeft()))).overlay());
		return true;
	}

	/**
	 * The order can't go on now (the shop is gone or lacks a key station, the villager is away from it): the villager
	 * trades as on a break rather than turn everybody away while nothing gets done.
	 */
	private static boolean stalled(Villager villager) {
		return villager.level() instanceof ServerLevel level && (!Crafting.working(villager, level) || missingStation(villager, level) != null);
	}

	/** The order the villager is working on, null if none (or orders are off). */
	public static @Nullable OrderState inProgress(Villager villager) {
		OrderState order = STATE.get(villager);
		return order != null && !order.ready() && enabled() ? order : null;
	}

	/** The order the villager works at now: in progress and not on a break; null if none. */
	public static @Nullable OrderState working(Villager villager) {
		OrderState order = inProgress(villager);
		return order != null && !onBreak(villager, order) ? order : null;
	}

	/** A villager working on an order is on a break: after a round of the work, or out of its work hours (see {@link OrderMath#onBreak}). */
	private static boolean onBreak(Villager villager, OrderState order) {
		if (!(villager.level() instanceof ServerLevel level)) {
			return false;
		}

		WorkSchedule.Slot slot = Laws.slot(villager, level);
		return OrderMath.onBreak(level.getGameTime(), order.breakUntil(), slot);
	}

	/**
	 * How many of its offers (the first ones) the villager sells in a trade now: all of them, or on a break from an
	 * order only its first level's. With the order stalled it sells all: nothing gets done meanwhile anyway.
	 */
	public static int offersOnSale(Villager villager) {
		return inProgress(villager) != null && !stalled(villager) ? OrderMath.offersOnBreak(villager.getOffers().size()) : Integer.MAX_VALUE;
	}

	/** Ticks of a break after each round of work on an order. */
	private static int breakTicks() {
		return (int) Math.round(Math.max(0.0, ConfigManager.get().orders.breakMinutes) * 20 * 60);
	}

	/** Ticks of work on an order the villager's round of stations takes: as long as making something again in a store. */
	public static int roundTicks() {
		return Math.max(20 * 30, (int) Math.round(ConfigManager.get().crafting.storeMinutes * 20 * 60));
	}

	/** Called every server tick of every villager; does its work once a second. */
	public static void tick(Villager villager, ServerLevel level) {
		if ((villager.tickCount + villager.getId()) % UPDATE_INTERVAL != 0) {
			return;
		}

		// The order offer is for the trade it was put in; gone afterwards, also if the game was saved meanwhile.
		if (villager.getTradingPlayer() == null && villager.getOffers().stream().anyMatch(Orders::isOrderOffer)) {
			removeOffers(villager);
		}

		watchLevel(villager, level);
		Ceremony ceremony = CEREMONY.get(villager);
		if (ceremony != null) {
			ceremony(villager, level, ceremony);
			return;
		}

		// A copy left in its hand by a handing over the game stopped in.
		if (isShown(villager.getMainHandItem())) {
			villager.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		}

		OrderState order = STATE.get(villager);
		if (order == null) {
			return;
		}

		long today = Days.today(level);
		if (order.ready()) {
			// Not collected for too long: given up, deposit and all.
			if (today - order.readyDay() > ConfigManager.get().orders.keepDays) {
				STATE.remove(villager);
			}

			return;
		}

		if (!enabled()) {
			return;
		}

		// Back to work: the trade on its break ends, it sells nothing more till the next one.
		// A stalled order (see stalled) leaves the villager trading as on a break: its trade goes on.
		boolean onBreak = onBreak(villager, order);
		boolean stalled = !onBreak && stalled(villager);
		if (!onBreak && !stalled && villager.getTradingPlayer() instanceof ServerPlayer player) {
			player.closeContainer();
			Speech.sayTo(player, Speech.line(villager, Speech.pick(SpeechLines.BREAK_OVER, villager.getRandom())).overlay());
		}

		// Counted from the first day it stood still in its work hours (asleep, nothing is amiss); its customer may cancel
		// it after orders.cancel_after_days. A day still to come (saved before the mod kept its own count of days) starts
		// the count anew.
		Long since = STALLED_SINCE.get(villager);
		if (stalled && (since == null || since > today) && Laws.slot(villager, level) == WorkSchedule.Slot.WORK) {
			STALLED_SINCE.set(villager, today);
		}

		if (onBreak || stalled) {
			return;
		}

		STALLED_SINCE.remove(villager);

		int before = order.progress();
		order = order.worked(UPDATE_INTERVAL, strain(villager));
		if (OrderMath.breakAfter(before, order.progress(), roundTicks(), order.duration()) && breakTicks() > 0) {
			order = order.breakTill(level.getGameTime() + breakTicks());
		}

		if (order.ticksLeft() <= 0 && villager.onGround()) {
			Crafting.Lacks lacks = lacks(level, villager);
			if (lacks.key() == null) {
				List<String> flaws = lacks.flaws().stream().map(WorkSteps.Step::flaw).toList();
				Quality quality = Quality.roll(villager.getRandom().nextDouble(), order.strained(), flaws.size());
				order = order.finished(quality, flaws, villager.getRandom().nextLong(), today);
				finished(villager, level, order);
			}
		}

		STATE.set(villager, order);
	}

	/** How tired or gloomy the villager is: 0 (neither), 1 (tired or bored), 2 (exhausted or gloomy). */
	private static int strain(Villager villager) {
		FatigueMath.Level fatigue = Laws.level(villager);
		int tired = fatigue == FatigueMath.Level.RESTED ? 0 : fatigue == FatigueMath.Level.TIRED ? 1 : 2;
		LeisureMath.Mood mood = Leisure.mood(villager);
		int gloomy = mood == LeisureMath.Mood.FINE ? 0 : mood == LeisureMath.Mood.BORED ? 1 : 2;
		return Math.max(tired, gloomy);
	}

	/**
	 * A key station the shop lacks for the order (no anvil), looked at once a minute: work on the order waits until it
	 * is back. Null if it has them all.
	 */
	private static WorkSteps.@Nullable Step missingStation(Villager villager, ServerLevel level) {
		StationCheck check = STATIONS.get(villager);
		long now = level.getGameTime();
		if (check == null || now >= check.until()) {
			check = new StationCheck(now + STATION_CHECK_TICKS, villager.onGround() ? lacks(level, villager).key() : null);
			STATIONS.set(villager, check);
		}

		return check.missing();
	}

	/**
	 * What the shop lacks for the order, whatever it turns out to be: the key steps and flaws of every round the
	 * profession's orders take (a fletcher's bow and arrows).
	 */
	private static Crafting.Lacks lacks(ServerLevel level, Villager villager) {
		String profession = WorkRoutine.professionOf(villager);
		Set<List<WorkSteps.Step>> rounds = new HashSet<>();
		WorkSteps.Step key = null;
		List<WorkSteps.Step> flaws = new ArrayList<>();
		for (Item item : OrderGoods.kinds(profession)) {
			if (!rounds.add(WorkSteps.of(profession, item))) {
				continue;
			}

			Crafting.Lacks lacks = Crafting.lacks(level, villager, item);
			if (key == null) {
				key = lacks.key();
			}

			for (WorkSteps.Step flaw : lacks.flaws()) {
				if (flaws.stream().noneMatch(other -> other.flaw().equals(flaw.flaw()))) {
					flaws.add(flaw);
				}
			}
		}

		return new Crafting.Lacks(key, flaws);
	}

	/** The villager became a master of a craft that takes orders: it says so over the hotbar of the players near it. */
	private static void watchLevel(Villager villager, ServerLevel level) {
		int now = villager.getVillagerData().level();
		Integer seen = SEEN_LEVEL.get(villager);
		if (seen != null && seen == now) {
			return;
		}

		SEEN_LEVEL.set(villager, now);
		if (seen == null || !OrderMath.mastered(seen, now) || !enabled() || !OrderGoods.takesOrders(WorkRoutine.professionOf(villager))) {
			return;
		}

		Speech.say(Speech.line(villager, Speech.pick(SpeechLines.MASTERED, villager.getRandom())).overlay().tone(ChatFormatting.GOLD));

		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, villager.getX(), villager.getY() + 1.8, villager.getZ(), 16, 0.5, 0.5, 0.5, 0.0);
		level.sendParticles(ParticleTypes.ENCHANT, villager.getX(), villager.getY() + 1.4, villager.getZ(), 40, 0.6, 0.6, 0.6, 0.6);
		level.playSound(null, villager.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.8F, 1.2F);
		villager.makeSound(SoundEvents.VILLAGER_CELEBRATE);
	}

	/**
	 * A debug tool (/fairtrade debug order finish): the villager's special order made now, as if its last round of work
	 * had just ended; false without one in progress.
	 */
	public static boolean finishNow(Villager villager, ServerLevel level) {
		OrderState order = STATE.get(villager);
		if (order == null || order.ready()) {
			return false;
		}

		List<String> flaws = lacks(level, villager).flaws().stream().map(WorkSteps.Step::flaw).toList();
		Quality quality = Quality.roll(villager.getRandom().nextDouble(), order.strained(), flaws.size());
		order = order.finished(quality, flaws, villager.getRandom().nextLong(), Days.today(level));
		STATE.set(villager, order);
		finished(villager, level, order);
		return true;
	}

	/** Done: a cheer, and the one who ordered it hears of it; the ticket in their pocket says it is ready. */
	private static void finished(Villager villager, ServerLevel level, OrderState order) {
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, villager.getX(), villager.getY() + 1.8, villager.getZ(), 12, 0.4, 0.4, 0.4, 0.0);
		level.playSound(null, villager.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 1.0F, 1.0F);
		order.orderer().map(level.getServer().getPlayerList()::getPlayer).ifPresent(player -> {
			player.sendSystemMessage(ServerText.tr("fairtrade.order.ready_news", villager.getDisplayName(), shop(villager).getX(), shop(villager).getZ())
				.withStyle(ChatFormatting.GREEN));
			mark(player.getInventory(), order.id(), villager.getUUID(), OrderForm.Stage.READY);
		});
	}

	// ---- Reading the ticket ----------------------------------------------------------------------------------------

	/**
	 * Right-click in the air with an order ticket: its form opens to read (the terms, the signatures, the days left or
	 * "ready"), or, for a player without the mod on their client, is read out in chat.
	 */
	public static InteractionResult onUseItem(Player player, Level level, InteractionHand hand) {
		Ticket ticket = player.isSpectator() ? null : ticket(player.getItemInHand(hand));
		if (ticket == null) {
			return InteractionResult.PASS;
		}

		if (player instanceof ServerPlayer serverPlayer) {
			OrderFormPayload form = form(serverPlayer, ticket, OrderForm.Mode.READ);
			if (Platform.INSTANCE.canSend(serverPlayer, OrderFormPayload.TYPE)) {
				Platform.INSTANCE.send(serverPlayer, form);
			} else {
				readOut(serverPlayer, form);
			}

			level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 1.0F);
		}

		return InteractionResult.SUCCESS;
	}

	/**
	 * The ticket's form as things stand: asked of its master if it is about (in any dimension, loaded), else as the
	 * ticket last heard, the days left reckoned from the days promised.
	 */
	private static OrderFormPayload form(ServerPlayer player, Ticket ticket, OrderForm.Mode mode) {
		boolean collected = ticket.stage() == OrderForm.Stage.DONE;
		Villager master = ticket.closed() ? null : findMaster(player.level().getServer(), ticket.villager());
		OrderForm.Stage stage;
		int daysLeft;
		if (ticket.stage() == OrderForm.Stage.CANCELLED) {
			stage = OrderForm.Stage.CANCELLED;
			daysLeft = 0;
		} else if (master != null) {
			OrderState order = STATE.get(master);
			boolean exists = order != null && order.id() == ticket.id();
			stage = OrderForm.ofOrder(false, exists, exists && order.ready());
			daysLeft = exists ? OrderForm.daysLeft(order.ticksLeft(), WORK_DAY) : 0;
			if (stage == OrderForm.Stage.READY && ticket.stage() != OrderForm.Stage.READY) {
				mark(player.getInventory(), ticket.id(), ticket.villager(), OrderForm.Stage.READY);
			}
		} else {
			stage = OrderForm.ofTicket(collected, ticket.stage() == OrderForm.Stage.READY);
			daysLeft = stage == OrderForm.Stage.WAITING
				? OrderForm.estimatedDaysLeft(ticket.days(), ticket.ordered(), Days.today(player.level())) : 0;
		}

		return OrderFormPayload.of(master != null ? master.getId() : -1, ticket.id(), master(ticket.profession(), ticket.name()), goods(ticket.profession()),
			stage, mode, ticket.deposit(), ticket.remainder(), ticket.days(), daysLeft, Signature.read(ticket.signature()), Signature.read(ticket.received()));
	}

	/** The villager with this id, if it is about in any dimension. */
	private static @Nullable Villager findMaster(MinecraftServer server, UUID id) {
		for (ServerLevel level : server.getAllLevels()) {
			if (level.getEntity(id) instanceof Villager villager && villager.isAlive()) {
				return villager;
			}
		}

		return null;
	}

	/** A player without the mod on their client: the form in chat. */
	private static void readOut(ServerPlayer player, OrderFormPayload form) {
		player.sendSystemMessage(ServerText.tr("fairtrade.order.form.title_number", OrderForm.number(form.id())).withStyle(ChatFormatting.GOLD,
			ChatFormatting.BOLD));
		player.sendSystemMessage(ServerText.tr("fairtrade.order.form.master", form.master()));
		player.sendSystemMessage(ServerText.tr("fairtrade.order.form.goods", form.goods()));
		player.sendSystemMessage(ServerText.tr("fairtrade.order.form.price", form.deposit() + form.remainder(), form.deposit(), form.remainder()));
		player.sendSystemMessage(ServerText.tr("fairtrade.order.form.term", form.days()));
		player.sendSystemMessage(status(form.stage(), form.daysLeft()));
	}

	/** How the order stands, for its form: days left, ready, collected, gone. */
	public static Component status(OrderForm.Stage stage, int daysLeft) {
		return switch (stage) {
			case WAITING -> ServerText.tr("fairtrade.order.form.status.waiting", daysLeft);
			case READY -> ServerText.tr("fairtrade.order.form.status.ready").withStyle(ChatFormatting.DARK_GREEN);
			case DONE -> ServerText.tr("fairtrade.order.form.status.done").withStyle(ChatFormatting.DARK_GREEN);
			case GONE -> ServerText.tr("fairtrade.order.form.status.gone").withStyle(ChatFormatting.DARK_RED);
			case CANCELLED -> ServerText.tr("fairtrade.order.form.status.cancelled").withStyle(ChatFormatting.DARK_RED);
			case DRAFT -> ServerText.tr("fairtrade.order.form.status.draft");
		};
	}

	// ---- Collecting it -------------------------------------------------------------------------------------------------

	/**
	 * Right-clicking a villager with an order ticket: the form opens to sign for the order (a player without the mod
	 * gets it at once), or a word on why not. The trade doesn't open. A ticket already stamped DONE is just paper to it.
	 */
	public static InteractionResult onUseEntity(Player player, Level level, InteractionHand hand, Entity entity, @Nullable EntityHitResult hit) {
		ItemStack held = player.getItemInHand(hand);
		Ticket ticket = ticket(held);
		if (player.isSpectator() || ticket == null || ticket.closed() || !(entity instanceof Villager villager)) {
			return InteractionResult.PASS;
		}

		if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
			if (cancel(serverPlayer, serverLevel, villager, ticket, held)) {
				return InteractionResult.SUCCESS;
			}

			OrderState order = collectable(serverPlayer, villager, ticket);
			if (order != null) {
				if (Platform.INSTANCE.canSend(serverPlayer, OrderFormPayload.TYPE)) {
					Platform.INSTANCE.send(serverPlayer, form(serverPlayer, ticket, OrderForm.Mode.SIGN_RECEIPT));
					serverLevel.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 1.0F);
				} else {
					// Nothing to sign with: the order is handed over as it was before the forms.
					present(serverPlayer, serverLevel, villager, order, new int[0]);
				}
			}
		}

		return InteractionResult.SUCCESS;
	}

	/**
	 * The ticket brought to its master while the order stands still: once it has for orders.cancel_after_days, the
	 * order is cancelled, the deposit comes back and the ticket is stamped CANCELLED; before that the player hears how
	 * long. True if this was such a ticket (nothing else to do with it then).
	 */
	private static boolean cancel(ServerPlayer player, ServerLevel level, Villager villager, Ticket ticket, ItemStack held) {
		OrderState order = STATE.get(villager);
		Long since = STALLED_SINCE.get(villager);
		if (!villager.getUUID().equals(ticket.villager()) || order == null || order.id() != ticket.id() || order.ready() || since == null
			|| CEREMONY.has(villager)) {
			return false;
		}

		long stood = Math.max(0L, Days.today(level) - since);
		int after = ConfigManager.get().orders.cancelAfterDays;
		if (stood < after) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.order.stalled", after - stood));
			return true;
		}

		STATE.remove(villager);
		STALLED_SINCE.remove(villager);
		replace(player.getInventory(), held, item(ticket.at(OrderForm.Stage.CANCELLED, ticket.received())));
		give(player, level, new ItemStack(Items.EMERALD, order.deposit()));
		villager.makeSound(SoundEvents.VILLAGER_NO);
		player.sendSystemMessage(ServerText.tr("fairtrade.order.cancelled", order.deposit()).withStyle(ChatFormatting.GOLD));
		return true;
	}

	/** The player signed for the order on its form. A signature that isn't one (a client sending rubbish) is ignored. */
	public static void receive(ServerPlayer player, OrderReceivePayload payload) {
		if (Signature.valid(payload.signature()) && player.level().getEntity(payload.villager()) instanceof Villager villager) {
			receive(player, villager, payload.id(), payload.signature());
		}
	}

	/**
	 * The player signed for the order: the master hands it over, if it is still theirs to collect (this master, ready,
	 * the ticket and the rest of the price on them, close by).
	 */
	public static void receive(ServerPlayer player, Villager villager, int id, List<Integer> signature) {
		if (!Signature.valid(signature) || !(player.level() instanceof ServerLevel level) || villager.level() != level
			|| player.distanceTo(villager) > REACH) {
			return;
		}

		Ticket ticket = ticket(findTicket(player.getInventory(), id, villager.getUUID()));
		OrderState order = ticket != null ? collectable(player, villager, ticket) : null;
		if (order != null) {
			present(player, level, villager, order, Signature.stored(signature));
		}
	}

	/** The order on the ticket, if this master has it ready for the player now; else null, and they hear why not. */
	private static @Nullable OrderState collectable(ServerPlayer player, Villager villager, Ticket ticket) {
		if (!villager.getUUID().equals(ticket.villager())) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.order.not_this_master"));
			return null;
		}

		OrderState order = STATE.get(villager);
		if (order == null || order.id() != ticket.id()) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.order.gone").withStyle(ChatFormatting.RED));
			return null;
		}

		if (!order.ready()) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.order.not_ready", timeLeft(order.ticksLeft())));
			return null;
		}

		if (emeralds(player.getInventory()) < order.remainder()) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.order.pay", order.remainder()).withStyle(ChatFormatting.RED));
			villager.makeSound(SoundEvents.VILLAGER_NO);
			return null;
		}

		return CEREMONY.has(villager) ? null : order;
	}

	/**
	 * The master makes the order and holds it up for everybody to see; it hands it over a moment later (see
	 * {@link #ceremony}). An order that searches the world (a cartographer's maps, each a search of a hundred chunks and a
	 * new map saved) is made only at the hand-over: a hand-over that comes to nothing (the player walked off) would
	 * otherwise make it again and again. Meanwhile the master holds up a blank map.
	 */
	private static void present(ServerPlayer player, ServerLevel level, Villager villager, OrderState order, int[] received) {
		Quality quality = order.qualityOf();
		String profession = WorkRoutine.professionOf(villager);
		List<ItemStack> goods = OrderGoods.searchesTheWorld(profession) ? List.of()
			: OrderGoods.make(level, villager.blockPosition(), profession, quality, order.flaws(), order.seed(), maker(villager));
		ItemStack shown = goods.isEmpty() ? new ItemStack(Items.MAP) : goods.getFirst();
		CEREMONY.set(villager, new Ceremony(player.getUUID(), order.id(), List.copyOf(goods), quality, level.getGameTime() + CEREMONY_TICKS, received));
		villager.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
		villager.setItemSlot(EquipmentSlot.MAINHAND, shown(shown));
		villager.getNavigation().stop();
		villager.getLookControl().setLookAt(player);
		WorkAnimation.swing(level, villager);
		level.playSound(null, villager.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.NEUTRAL, 1.0F, 1.0F);
		level.sendParticles(ParticleTypes.ENCHANT, villager.getX(), villager.getY() + 1.6, villager.getZ(), 40, 0.6, 0.6, 0.6, 0.6);
		player.sendOverlayMessage(ServerText.tr("fairtrade.order.presenting", villager.getDisplayName(), shown.getHoverName())
			.withStyle(ChatFormatting.GOLD));
		watch(level, villager);
	}

	/** The copy of the order the master holds up. */
	private static ItemStack shown(ItemStack goods) {
		ItemStack shown = goods.copyWithCount(1);
		CompoundTag tag = new CompoundTag();
		tag.putBoolean(SHOWN, true);
		shown.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		return shown;
	}

	/** The master holds this up as the order being handed over (and not a tool of its work). */
	public static boolean isShown(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return data != null && data.copyTag().contains(SHOWN);
	}

	/** The villagers about turn to look at the master. */
	private static void watch(ServerLevel level, Villager master) {
		for (Villager villager : level.getEntitiesOfClass(Villager.class, master.getBoundingBox().inflate(WATCH_RADIUS),
			other -> other != master && other.isAlive() && !other.isSleeping())) {
			villager.getBrain().setMemoryWithExpiry(MemoryModuleType.LOOK_TARGET, new EntityTracker(master, true), WATCH_TICKS);
			villager.getLookControl().setLookAt(master);
		}
	}

	/**
	 * The handing over, a second at a time: the master holds the order up, and at the end gives it to the player, if
	 * they are still there with the ticket and the rest of the price; the ticket stays with them, stamped DONE, with
	 * both signatures. Else it lowers it again, and the order waits.
	 */
	private static void ceremony(Villager villager, ServerLevel level, Ceremony ceremony) {
		ServerPlayer player = level.getServer().getPlayerList().getPlayer(ceremony.player());
		if (level.getGameTime() < ceremony.until() && player != null && player.level() == level) {
			villager.getLookControl().setLookAt(player);
			level.sendParticles(ParticleTypes.ENCHANT, villager.getX(), villager.getY() + 1.6, villager.getZ(), 20, 0.5, 0.5, 0.5, 0.6);
			watch(level, villager);
			return;
		}

		CEREMONY.remove(villager);
		if (isShown(villager.getMainHandItem())) {
			villager.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		}

		OrderState order = STATE.get(villager);
		if (player == null || player.level() != level || player.distanceTo(villager) > REACH || order == null || order.id() != ceremony.id()) {
			return;
		}

		if (emeralds(player.getInventory()) < order.remainder()) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.order.pay", order.remainder()).withStyle(ChatFormatting.RED));
			villager.makeSound(SoundEvents.VILLAGER_NO);
			return;
		}

		ItemStack ticket = findTicket(player.getInventory(), ceremony.id(), villager.getUUID());
		if (ticket.isEmpty()) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.order.no_ticket").withStyle(ChatFormatting.RED));
			villager.makeSound(SoundEvents.VILLAGER_NO);
			return;
		}

		List<ItemStack> goods = ceremony.goods().isEmpty() ? OrderGoods.make(level, villager.blockPosition(), WorkRoutine.professionOf(villager),
			ceremony.quality(), order.flaws(), order.seed(), maker(villager)) : ceremony.goods();
		if (goods.isEmpty()) {
			// Nothing could be made of it (a cartographer found nothing to draw a map to): the deposit comes back.
			ticket.shrink(1);
			STATE.remove(villager);
			give(player, level, new ItemStack(Items.EMERALD, order.deposit()));
			player.sendSystemMessage(ServerText.tr("fairtrade.order.nothing", villager.getDisplayName()));
			return;
		}

		stamp(player.getInventory(), ceremony.id(), villager.getUUID(), ceremony.received());
		STATE.remove(villager);
		takeEmeralds(player.getInventory(), order.remainder());
		for (ItemStack stack : goods) {
			give(player, level, stack.copy());
		}

		handedOver(villager, level, player, goods, ceremony.quality());
		Affinity.onOrder(villager, level, player);
	}

	/** The ticket for this order in the inventory, not yet stamped DONE; EMPTY if it isn't there. */
	private static ItemStack findTicket(Inventory inventory, int id, UUID villager) {
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			Ticket ticket = ticket(stack);
			if (ticket != null && ticket.id() == id && ticket.villager().equals(villager) && !ticket.closed()) {
				return stack;
			}
		}

		return ItemStack.EMPTY;
	}

	/** The ticket for this order stamped DONE, with the Received signature; false if it isn't in the inventory. */
	private static boolean stamp(Inventory inventory, int id, UUID villager, int[] received) {
		ItemStack stack = findTicket(inventory, id, villager);
		Ticket ticket = ticket(stack);
		if (ticket == null) {
			return false;
		}

		replace(inventory, stack, item(ticket.at(OrderForm.Stage.DONE, received)));
		return true;
	}

	/** The tickets for this order in the inventory say it is at this stage now (ready). */
	private static void mark(Inventory inventory, int id, UUID villager, OrderForm.Stage stage) {
		ItemStack stack = findTicket(inventory, id, villager);
		Ticket ticket = ticket(stack);
		if (ticket != null && ticket.stage() != stage) {
			replace(inventory, stack, item(ticket.at(stage, ticket.received())));
		}
	}

	private static void replace(Inventory inventory, ItemStack old, ItemStack updated) {
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			if (inventory.getItem(slot) == old) {
				inventory.setItem(slot, updated);
				return;
			}
		}
	}

	/** The order given: a cheer, and the news. */
	private static void handedOver(Villager villager, ServerLevel level, ServerPlayer player, List<ItemStack> goods, Quality quality) {
		WorkAnimation.swing(level, villager);
		watch(level, villager);
		villager.makeSound(SoundEvents.VILLAGER_YES);
		level.playSound(null, villager.blockPosition(), quality == Quality.MASTERWORK ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP,
			SoundSource.PLAYERS, 0.8F, 1.0F);
		level.sendParticles(quality == Quality.MASTERWORK ? ParticleTypes.TOTEM_OF_UNDYING : ParticleTypes.HAPPY_VILLAGER,
			villager.getX(), villager.getY() + 1.2, villager.getZ(), quality == Quality.MASTERWORK ? 40 : 12, 0.5, 0.6, 0.5, 0.1);
		player.sendSystemMessage(ServerText.tr("fairtrade.order.collected", goods.getFirst().getHoverName(),
			ServerText.tr("fairtrade.order.quality." + quality.getName()).withStyle(quality.color())));
		if (quality == Quality.MASTERWORK) {
			FairTradeAdvancements.award(player, FairTradeAdvancements.MASTERPIECE);
		}
	}

	private static int emeralds(Inventory inventory) {
		int count = 0;
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.is(Items.EMERALD)) {
				count += stack.getCount();
			}
		}

		return count;
	}

	private static void takeEmeralds(Inventory inventory, int count) {
		for (int slot = 0; slot < inventory.getContainerSize() && count > 0; slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.is(Items.EMERALD)) {
				int taken = Math.min(count, stack.getCount());
				stack.shrink(taken);
				count -= taken;
			}
		}

		inventory.setChanged();
	}

	private static void give(ServerPlayer player, ServerLevel level, ItemStack stack) {
		if (!player.getInventory().add(stack) && !stack.isEmpty()) {
			player.spawnAtLocation(level, stack);
		}
	}

	/** A villager with an order dies (or turns into a zombie villager or a witch): the deposit falls where it was. */
	public static void gone(Entity entity) {
		if (entity instanceof Villager villager && entity.level() instanceof ServerLevel level) {
			OrderState order = STATE.get(villager);
			if (order != null) {
				STATE.remove(villager);
				villager.spawnAtLocation(level, new ItemStack(Items.EMERALD, order.deposit()));
			}
		}
	}

	// ---- What to say ---------------------------------------------------------------------------------------------------

	/** "about 2 work days", "3 work hours". */
	public static Component timeLeft(int ticks) {
		return ticks >= WORK_DAY ? ServerText.tr("fairtrade.order.days_left", (int) Math.ceil(ticks / (double) WORK_DAY))
			: ServerText.tr("fairtrade.order.hours_left", Math.max(1, (int) Math.ceil(ticks / (double) WORK_HOUR)));
	}

	/** "Made by a weaponsmith, workshop at 120, -40", for the order's description. */
	private static Component maker(Villager villager) {
		BlockPos shop = shop(villager);
		return ServerText.tr("fairtrade.order.maker", villager.getVillagerData().profession().value().name(), shop.getX(), shop.getZ());
	}

	/** The villager's workstation, or where it stands without one. */
	private static BlockPos shop(Villager villager) {
		return villager.getBrain().getMemory(MemoryModuleType.JOB_SITE).map(GlobalPos::pos).orElse(villager.blockPosition());
	}

	/** For /fairtrade inspect and the ledger's villager page: the order the villager works on, or one waiting to be collected. */
	public static @Nullable Component report(ServerLevel level, Villager villager) {
		OrderState order = STATE.get(villager);
		if (order == null || !enabled()) {
			return null;
		}

		if (order.ready()) {
			return ServerText.tr("fairtrade.inspect.order.ready").withStyle(ChatFormatting.GREEN);
		}

		WorkSteps.Step missing = villager.onGround() ? lacks(level, villager).key() : null;
		return missing != null
			? ServerText.tr("fairtrade.inspect.order.stuck", Crafting.need(missing)).withStyle(ChatFormatting.RED)
			: ServerText.tr("fairtrade.inspect.order.working", timeLeft(order.ticksLeft())).withStyle(ChatFormatting.GOLD);
	}
}
