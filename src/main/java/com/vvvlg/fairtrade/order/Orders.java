package com.vvvlg.fairtrade.order;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.crafting.Crafting;
import com.vvvlg.fairtrade.crafting.WorkRoutine;
import com.vvvlg.fairtrade.crafting.WorkSteps;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.leisure.Leisure;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;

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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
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
 * Special orders. A master (level 5) of a craft (a smith, a librarian, a cartographer, a fletcher, a mason) whose shop
 * is a store, with the key stations of its trade, offers an order as its last trade: the player pays half the price
 * and gets a ticket. The villager works on it for days of its work hours at its shop, going round its stations, and
 * sells nothing meanwhile. Once it is done, whoever brings the ticket and the rest of the price gets it, and only then
 * finds out what it is ({@link OrderGoods}): how well it came out depends on luck, on how tired or gloomy the villager
 * was over the work, and on the stations it had.
 */
public final class Orders {
	public static final Attachment<OrderState> STATE = Platform.INSTANCE.attachment(FairTrade.id("order"), OrderState.CODEC);
	/** Not saved: when the villager last looked whether its shop has the key stations for the order, and what it found. */
	private static final Attachment<StationCheck> STATIONS = Platform.INSTANCE.attachment(FairTrade.id("order_stations"), null);
	/** Marks an order ticket, with the order's number and the villager it is for. */
	private static final String MARK = "fairtrade_order";
	private static final int UPDATE_INTERVAL = 20;
	/** Ticks of work in a villager's day: vanilla's work hours go from 2000 to 9000. */
	public static final int WORK_DAY = 7000;
	private static final int WORK_HOUR = 1000;
	/** How often a villager working on an order looks whether it still has the key stations. */
	private static final int STATION_CHECK_TICKS = 20 * 60;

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

	/** An order ticket's data. */
	private record Ticket(int id, UUID villager) {
	}

	// ---- Taking an order ---------------------------------------------------------------------------------------------

	/**
	 * At the start of a trade the villager doesn't refuse: if it takes an order now, the order goes last among its
	 * offers, for this trade only. A master of a craft in a store, with no order on hand and the key stations of its
	 * trade.
	 */
	public static void offer(Villager villager, ServerLevel level, int tier) {
		removeOffers(villager);
		if (!enabled() || tier < 3 || villager.getVillagerData().level() < 5 || !OrderGoods.takesOrders(WorkRoutine.professionOf(villager))
			|| STATE.has(villager) || lacks(level, villager).key() != null) {
			return;
		}

		FairTradeConfig.Orders config = ConfigManager.get().orders;
		int id = 1 + villager.getRandom().nextInt(Integer.MAX_VALUE - 1);
		villager.getOffers().add(new MerchantOffer(new ItemCost(Items.EMERALD, config.deposit()), ticket(villager, id, config.remainder()), 1, 0, 0.0F));
	}

	/** The ticket a player gets for an order: says who makes it and what is left to pay. */
	private static ItemStack ticket(Villager villager, int id, int remainder) {
		ItemStack ticket = new ItemStack(Items.PAPER);
		CompoundTag order = new CompoundTag();
		order.putInt("id", id);
		order.putString("villager", villager.getUUID().toString());
		CompoundTag tag = new CompoundTag();
		tag.put(MARK, order);
		ticket.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		ticket.set(DataComponents.ITEM_NAME, ServerText.tr("fairtrade.order.ticket").withStyle(ChatFormatting.GOLD));
		ticket.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		BlockPos shop = shop(villager);
		ticket.set(DataComponents.LORE, new ItemLore(List.of(
			ServerText.tr("fairtrade.order.ticket.maker", villager.getVillagerData().profession().value().name(), shop.getX(), shop.getZ())
				.withStyle(ChatFormatting.GRAY),
			ServerText.tr("fairtrade.order.ticket.remainder", remainder).withStyle(ChatFormatting.GRAY),
			ServerText.tr("fairtrade.order.ticket.how").withStyle(ChatFormatting.DARK_GRAY)
		)));
		return ticket;
	}

	private static @Nullable Ticket ticket(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null || !stack.is(Items.PAPER)) {
			return null;
		}

		Optional<CompoundTag> order = data.copyTag().getCompound(MARK);
		if (order.isEmpty()) {
			return null;
		}

		try {
			return new Ticket(order.get().getIntOr("id", 0), UUID.fromString(order.get().getStringOr("villager", "")));
		} catch (IllegalArgumentException e) {
			return null;
		}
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
			FairTradeConfig.Orders config = ConfigManager.get().orders;
			int duration = (int) Math.round(Math.max(0.01, config.workDays) * WORK_DAY);
			STATE.set(villager, OrderState.taken(ticket.id(), player == null ? new UUID(0, 0) : player.getUUID(), offer.getCostA().getCount(),
				config.remainder(), duration));
			if (player != null) {
				player.sendSystemMessage(ServerText.tr("fairtrade.order.taken", villager.getDisplayName(), timeLeft(duration), config.remainder()));
			}
		}

		return true;
	}

	// ---- Working on it -------------------------------------------------------------------------------------------------

	/**
	 * At the start of a trade: a villager working on an order sells nothing till it is done. True if it refuses; a
	 * finished order waiting to be collected doesn't keep it from trading.
	 */
	public static boolean busy(Villager villager, ServerPlayer player) {
		OrderState order = inProgress(villager);
		if (order == null) {
			return false;
		}

		villager.setUnhappyCounter(40);
		villager.makeSound(SoundEvents.VILLAGER_NO);
		player.sendOverlayMessage(ServerText.tr("fairtrade.order.busy", villager.getDisplayName(), timeLeft(order.ticksLeft())));
		return true;
	}

	/** The order the villager is working on, null if none (or orders are off). */
	public static @Nullable OrderState inProgress(Villager villager) {
		OrderState order = STATE.get(villager);
		return order != null && !order.ready() && enabled() ? order : null;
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

		OrderState order = STATE.get(villager);
		if (order == null) {
			return;
		}

		long today = LeisureMath.day(level.getOverworldClockTime());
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

		// The trade the order was taken in ends: it sells nothing more till the order is done.
		if (villager.getTradingPlayer() instanceof ServerPlayer player) {
			player.closeContainer();
		}

		if (!Crafting.working(villager, level) || missingStation(villager, level) != null) {
			return;
		}

		order = order.worked(UPDATE_INTERVAL, strain(villager));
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

	/** Done: a cheer, and the one who ordered it hears of it. */
	private static void finished(Villager villager, ServerLevel level, OrderState order) {
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, villager.getX(), villager.getY() + 1.8, villager.getZ(), 12, 0.4, 0.4, 0.4, 0.0);
		level.playSound(null, villager.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 1.0F, 1.0F);
		order.orderer().map(level.getServer().getPlayerList()::getPlayer).ifPresent(player ->
			player.sendSystemMessage(ServerText.tr("fairtrade.order.ready_news", villager.getDisplayName(), shop(villager).getX(), shop(villager).getZ())
				.withStyle(ChatFormatting.GREEN)));
	}

	// ---- Collecting it -------------------------------------------------------------------------------------------------

	/** Right-clicking a villager with an order ticket: collects the order, or says why not. The trade doesn't open. */
	public static InteractionResult onUseEntity(Player player, Level level, InteractionHand hand, Entity entity, @Nullable EntityHitResult hit) {
		ItemStack held = player.getItemInHand(hand);
		Ticket ticket = ticket(held);
		if (player.isSpectator() || ticket == null || !(entity instanceof Villager villager)) {
			return InteractionResult.PASS;
		}

		if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
			collect(serverPlayer, serverLevel, villager, held, ticket);
		}

		return InteractionResult.SUCCESS;
	}

	private static void collect(ServerPlayer player, ServerLevel level, Villager villager, ItemStack held, Ticket ticket) {
		if (!villager.getUUID().equals(ticket.villager())) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.order.not_this_master"));
			return;
		}

		OrderState order = STATE.get(villager);
		if (order == null || order.id() != ticket.id()) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.order.gone").withStyle(ChatFormatting.RED));
			return;
		}

		if (!order.ready()) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.order.not_ready", timeLeft(order.ticksLeft())));
			return;
		}

		if (emeralds(player.getInventory()) < order.remainder()) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.order.pay", order.remainder()).withStyle(ChatFormatting.RED));
			villager.makeSound(SoundEvents.VILLAGER_NO);
			return;
		}

		Quality quality = order.qualityOf();
		List<ItemStack> goods = OrderGoods.make(level, villager.blockPosition(), WorkRoutine.professionOf(villager), quality, order.flaws(), order.seed(),
			maker(villager));
		held.shrink(1);
		STATE.remove(villager);
		if (goods.isEmpty()) {
			// Nothing could be made of it (a cartographer found nothing to draw a map to): the deposit comes back.
			give(player, level, new ItemStack(Items.EMERALD, order.deposit()));
			player.sendSystemMessage(ServerText.tr("fairtrade.order.nothing", villager.getDisplayName()));
			return;
		}

		takeEmeralds(player.getInventory(), order.remainder());
		for (ItemStack stack : goods) {
			give(player, level, stack);
		}

		villager.makeSound(SoundEvents.VILLAGER_YES);
		level.playSound(null, villager.blockPosition(), quality == Quality.MASTERWORK ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP,
			SoundSource.PLAYERS, 0.8F, 1.0F);
		level.sendParticles(quality == Quality.MASTERWORK ? ParticleTypes.TOTEM_OF_UNDYING : ParticleTypes.HAPPY_VILLAGER,
			villager.getX(), villager.getY() + 1.2, villager.getZ(), quality == Quality.MASTERWORK ? 40 : 12, 0.5, 0.6, 0.5, 0.1);
		player.sendSystemMessage(ServerText.tr("fairtrade.order.collected", goods.getFirst().getHoverName(),
			ServerText.tr("fairtrade.order.quality." + quality.getName()).withStyle(quality.color())));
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
