package com.vvvlg.fairtrade.union;

import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.laws.FatigueState;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.network.PlayerCooldown;
import com.vvvlg.fairtrade.network.UnionJournalPayload;
import com.vvvlg.fairtrade.network.UnionJournalRequestPayload;
import com.vvvlg.fairtrade.network.UnionTabletPayload;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trust.VillageTrust;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;

/**
 * The union tablet (fairtrade:union_tablet): a cartographer of level 2 sells it, and a right-click shows the player the
 * village at the nearest bell. "My affairs": what the village holds against them by cause, how far it is from
 * grumbling openly and from a rally, the petition, rallies ignored and a boycott. "Villagers": each villager of the
 * village, its profession, how tired it is, locked up or in a boat, on sick leave. "Villages": every village that knows
 * the player, the step there and how far the next one is. In survival in words ({@link TabletWords}), in creative in
 * numbers.
 */
public final class UnionTablet {
	/** When each player last asked for the journal (game time); not saved. */
	private static final Map<UUID, Long> JOURNAL_ASKED = new HashMap<>();
	/** The tablet opens twice a second at most: each opening looks over the village. */
	private static final PlayerCooldown OPENED = new PlayerCooldown(10L);
	private static final long JOURNAL_COOLDOWN = 20L;

	/** Forgets who asked when: the server stopped. */
	static void clear() {
		JOURNAL_ASKED.clear();
	}

	/** The level a cartographer sells the tablet from. */
	private static final int SELLER_LEVEL = 2;
	/** As a level-2 trade of vanilla's: twelve times before a restock, a little experience, a little dearer with demand. */
	private static final int USES = 12;
	private static final int XP = 5;
	private static final float PRICE_MULTIPLIER = 0.05F;
	/** The tablet is about the bell this close to the player. */
	private static final int BELL_RADIUS = 64;

	private UnionTablet() {
	}

	/** The tablet is there: registered (register_content), the union and the tablet on. */
	public static boolean enabled() {
		return FairTradeContent.unionTablet() != null && Union.enabled() && ConfigManager.get().rallies.tablet;
	}

	private static boolean isOffer(MerchantOffer offer) {
		return FairTradeContent.isUnionTablet(offer.getResult());
	}

	/**
	 * At the start of a trade: a cartographer of level 2 or more sells the tablet, as one of its own trades (saved with
	 * them, restocked by vanilla). Gone again when the tablet is off; the price follows the config.
	 */
	public static void offer(Villager villager) {
		Item tablet = FairTradeContent.unionTablet();
		if (tablet == null) {
			return;
		}

		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		MerchantOffers offers = villager.getOffers();
		boolean sells = enabled() && villager.getVillagerData().profession().is(VillagerProfession.CARTOGRAPHER)
			&& villager.getVillagerData().level() >= SELLER_LEVEL;
		if (!sells) {
			offers.removeIf(UnionTablet::isOffer);
			return;
		}

		for (MerchantOffer offer : offers) {
			if (isOffer(offer) && offer.getBaseCostA().getCount() == config.tabletPrice) {
				return;
			}
		}

		offers.removeIf(UnionTablet::isOffer);
		offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, config.tabletPrice), new ItemStack(tablet), USES, XP, PRICE_MULTIPLIER));
	}

	/** A right-click with the tablet in hand opens it. */
	public static InteractionResult onUseItem(Player player, Level level, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (!FairTradeContent.isUnionTablet(stack) || player.isSpectator()) {
			return InteractionResult.PASS;
		}

		if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
			open(serverPlayer, serverLevel);
		}

		return InteractionResult.SUCCESS;
	}

	/** Shows the player the tablet for the nearest bell: its screen with the mod on the client, else lines in the chat. */
	public static void open(ServerPlayer player, ServerLevel level) {
		if (OPENED.busy(player)) {
			return;
		}

		if (!enabled()) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.tablet.off").withStyle(ChatFormatting.GRAY));
			return;
		}

		Optional<BlockPos> found = level.getPoiManager().findClosest(type -> type.is(PoiTypes.MEETING), player.blockPosition(), BELL_RADIUS,
			PoiManager.Occupancy.ANY);
		UnionState state = found.map(bell -> Union.at(level, bell)).orElse(null);
		if (found.isEmpty() || state == null) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.tablet.no_bell", BELL_RADIUS).withStyle(ChatFormatting.GRAY));
			return;
		}

		BlockPos bell = found.get();
		boolean exact = player.isCreative();
		Component village = ServerText.tr("fairtrade.tablet.village", bell.getX(), bell.getZ());
		if (Platform.INSTANCE.canSend(player, UnionTabletPayload.TYPE)) {
			Platform.INSTANCE.send(player, payload(level, bell, state, player, village, exact));
			return;
		}

		// Without the mod on the client: the same in the chat.
		player.sendSystemMessage(village.copy().withStyle(ChatFormatting.GOLD));
		standing(level, bell, player, exact).forEach(player::sendSystemMessage);
		affairs(state, player, exact, true).forEach(player::sendSystemMessage);
		villagers(level, bell, exact).forEach(player::sendSystemMessage);
		villageLines(villages(level, bell, player, exact)).forEach(player::sendSystemMessage);
	}

	/**
	 * The board's figures: the week's points (the end of each of the six days before, then now), the grumbling and
	 * rally levels, the points by cause, the short lines, and the villagers.
	 */
	static UnionTabletPayload payload(ServerLevel level, BlockPos bell, UnionState state, ServerPlayer player, Component village, boolean exact) {
		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		UnionState.Grievance g = state.grievance(player.getUUID());
		List<Integer> history = state.historyOf(player.getUUID()).week(state.day(), g.points());
		Map<UnionState.Cause, Integer> shares = UnionMath.causePoints(g);
		List<Integer> causes = new ArrayList<>();
		int counted = 0;
		for (UnionState.Cause cause : UnionState.Cause.values()) {
			int points = shares.getOrDefault(cause, 0);
			causes.add(points);
			counted += points;
		}

		causes.add(Math.max(0, g.points() - counted));
		List<Component> notes = new ArrayList<>(standing(level, bell, player, exact));
		notes.addAll(affairs(state, player, exact, false));
		return new UnionTabletPayload(bell, village, exact, history, List.of(TabletWords.murmurAt(config.threshold), config.threshold), causes,
			notes, residents(level, bell), villages(level, bell, player, exact));
	}

	/**
	 * "Villages": the village of this bell first (counted afresh, a stranger there too), then every other village that
	 * knows the player, nearest first, those in other worlds last. Empty with village trust off.
	 */
	static List<UnionTabletPayload.Known> villages(ServerLevel level, BlockPos bell, ServerPlayer player, boolean exact) {
		VillageTrust.View here = VillageTrust.view(level, bell, player);
		if (here == null) {
			return List.of();
		}

		TrustMath math = ConfigManager.get().trust.math();
		List<UnionTabletPayload.Known> villages = new ArrayList<>();
		villages.add(known(math, here, bell, 0, exact));
		List<VillageTrust.Known> others = new ArrayList<>(VillageTrust.known(player));
		others.removeIf(other -> other.level() == level && other.bell().equals(bell));
		others.sort(Comparator.comparingDouble(other -> other.level() == player.level() ? distance(player, other.bell()) : Double.MAX_VALUE));
		for (VillageTrust.Known other : others) {
			if (villages.size() >= UnionTabletPayload.MAX_LINES) {
				break;
			}

			int distance = other.level() == player.level() ? Math.max(1, (int) Math.round(distance(player, other.bell()))) : UnionTabletPayload.Known.ELSEWHERE;
			villages.add(known(math, other.view(), other.bell(), distance, exact));
		}

		return villages;
	}

	private static UnionTabletPayload.Known known(TrustMath math, VillageTrust.View view, BlockPos bell, int distance, boolean exact) {
		boolean top = view.step() == TrustMath.Step.KEEPER;
		return new UnionTabletPayload.Known(ServerText.tr("fairtrade.tablet.village", bell.getX(), bell.getZ()), view.step().key(),
			(int) Math.round(view.progress() * 100.0), exact ? (int) Math.floor(view.trust()) : 0,
			exact && !top ? (int) Math.ceil(math.threshold(view.step().next())) : 0, distance);
	}

	/** Blocks from the player to the bell, across the ground. */
	private static double distance(ServerPlayer player, BlockPos bell) {
		double dx = bell.getX() + 0.5 - player.getX();
		double dz = bell.getZ() + 0.5 - player.getZ();
		return Math.sqrt(dx * dx + dz * dz);
	}

	/** "Villages" as lines in the chat, for a client without the mod. */
	static List<Component> villageLines(List<UnionTabletPayload.Known> villages) {
		if (villages.isEmpty()) {
			return List.of();
		}

		List<Component> lines = new ArrayList<>();
		lines.add(ServerText.tr("fairtrade.tablet.villages.chat").withStyle(ChatFormatting.GOLD));
		for (UnionTabletPayload.Known village : villages) {
			Component where = village.here() ? ServerText.tr("fairtrade.tablet.villages.here")
				: village.distance() == UnionTabletPayload.Known.ELSEWHERE ? ServerText.tr("fairtrade.tablet.villages.elsewhere")
				: ServerText.tr("fairtrade.tablet.villages.blocks", village.distance());
			MutableComponent line = ServerText.tr("fairtrade.tablet.villages.line", village.where(), where,
				ServerText.tr("fairtrade.trust.step." + village.step()));
			TrustMath.Step step = TrustMath.Step.byKey(village.step());
			if (step != TrustMath.Step.KEEPER) {
				line.append(ServerText.tr("fairtrade.tablet.standing.next", ServerText.tr("fairtrade.trust.step." + step.next().key()), village.progress() + "%"));
			}

			lines.add(line.withStyle(step == TrustMath.Step.OUTCAST ? ChatFormatting.RED : ChatFormatting.WHITE));
		}

		return lines;
	}

	/**
	 * The player pressed "More" on the tablet: the journal of the bell's village with them, for its detail page. Only
	 * for a bell about as near as the tablet looks for one.
	 */
	public static void sendJournal(ServerPlayer player, UnionJournalRequestPayload request) {
		ServerLevel level = player.level();
		BlockPos bell = request.bell();
		if (!enabled() || !bell.closerThan(player.blockPosition(), BELL_RADIUS * 2.0) || !Platform.INSTANCE.canSend(player, UnionJournalPayload.TYPE)) {
			return;
		}

		// A client asking again and again gets its answer once a second at most.
		long now = level.getGameTime();
		Long asked = JOURNAL_ASKED.get(player.getUUID());
		if (asked != null && now >= asked && now - asked < JOURNAL_COOLDOWN) {
			return;
		}

		JOURNAL_ASKED.put(player.getUUID(), now);
		UnionState state = Union.atLoaded(level, bell);
		if (state != null) {
			Platform.INSTANCE.send(player, journal(state, player.getUUID(), player.isCreative(), Union.tick(level)));
			FairTradeAdvancements.award(player, FairTradeAdvancements.FINE_PRINT);
		}
	}

	/** The journal for the detail page: the figures, and each entry's line written. */
	static UnionJournalPayload journal(UnionState state, UUID player, boolean exact, int tick) {
		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		List<UnionJournalPayload.Line> lines = new ArrayList<>();
		for (UnionJournal.Entry entry : state.journalOf(player).since(state.day()).entries()) {
			lines.add(UnionJournalPayload.Line.of(entry, line(entry)));
		}

		return new UnionJournalPayload(exact, state.day(), tick, state.grievance(player).points(),
			List.of(TabletWords.murmurAt(config.threshold), config.threshold), lines);
	}

	/** What happened, the villager named as the line needs it ({@link JournalWords}). */
	static Component line(UnionJournal.Entry entry) {
		JournalWords.Form form = JournalWords.form(entry.kind());
		String key = JournalWords.key(entry.kind());
		if (form == JournalWords.Form.NONE) {
			return ServerText.tr(key);
		}

		String whoKey = JournalWords.whoKey(entry.who(), form);
		Component who = whoKey != null ? ServerText.tr(whoKey)
			: ServerText.tr(JournalWords.otherKey(form), Component.translatable(JournalWords.professionKey(entry.who())));
		return ServerText.tr(key, who);
	}

	/** The villagers for the board: who, how tired, locked up, in a boat, sick. */
	static List<UnionTabletPayload.Resident> residents(ServerLevel level, BlockPos bell) {
		FairTradeConfig config = ConfigManager.get();
		List<Villager> villagers = new ArrayList<>(Union.villagersOf(level, bell));
		villagers.sort(Comparator.comparingDouble(villager -> villager.blockPosition().distSqr(bell)));
		List<UnionTabletPayload.Resident> residents = new ArrayList<>();
		for (Villager villager : villagers) {
			if (residents.size() >= UnionTabletPayload.MAX_LINES) {
				break;
			}

			FatigueState fatigue = Laws.fatigue(villager);
			boolean tires = !villager.isBaby() && Laws.fatigueApplies(villager);
			TabletWords.Tiredness tiredness = TabletWords.tiredness(fatigue.value(), config.laws.tiredAt, config.laws.exhaustedAt, fatigue.collapsed());
			boolean boat = villager.isPassenger();
			boolean locked = !boat && (Union.isPrisoner(villager, config) || Union.isLockedUpChild(villager, config));
			residents.add(UnionTabletPayload.Resident.of(who(villager), Union.who(villager),
				tires ? TabletWords.fatiguePercent(fatigue.value(), config.laws.exhaustedAt) : -1,
				tires ? tiredness : TabletWords.Tiredness.FRESH, villager.isBaby(), locked, boat, tires && fatigue.collapsed()));
		}

		return residents;
	}

	/** A villager's name, or its profession ("Child" for a child). */
	private static MutableComponent who(Villager villager) {
		MutableComponent who = villager.isBaby() ? ServerText.tr("fairtrade.tablet.child")
			: villager.getVillagerData().profession().value().name().copy();
		return villager.hasCustomName() ? ServerText.tr("fairtrade.tablet.named", villager.getDisplayName(), who) : who;
	}

	/**
	 * The first line of "My affairs": the player's standing with the village, the step in words and how far the next one
	 * is; the number too in creative mode. Nothing if village trust is off.
	 */
	static List<Component> standing(ServerLevel level, BlockPos bell, ServerPlayer player, boolean exact) {
		VillageTrust.View view = VillageTrust.view(level, bell, player);
		if (view == null) {
			return List.of();
		}

		Component step = ServerText.tr("fairtrade.trust.step." + view.step().key());
		MutableComponent line = exact ? ServerText.tr("fairtrade.tablet.standing.exact", step, (int) Math.floor(view.trust())) : ServerText.tr("fairtrade.tablet.standing", step);
		if (view.step() != TrustMath.Step.KEEPER) {
			line.append(ServerText.tr("fairtrade.tablet.standing.next", ServerText.tr("fairtrade.trust.step." + view.step().next().key()),
				(int) Math.round(view.progress() * 100.0) + "%"));
		}

		return List.of(line.withStyle(view.step() == TrustMath.Step.OUTCAST ? ChatFormatting.RED : ChatFormatting.AQUA));
	}

	/** "My affairs": what the village holds against the player and what is coming. */
	static List<Component> affairs(UnionState state, ServerPlayer player, boolean exact, boolean withCauses) {
		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		UnionState.Grievance g = state.grievance(player.getUUID());
		Optional<UnionState.Rally> rally = state.rally().filter(r -> r.culprit().equals(player.getUUID()));
		long today = state.day();
		boolean boycott = g.boycotted(today);
		boolean active = rally.filter(UnionState.Rally::active).isPresent();
		List<Component> lines = new ArrayList<>();
		if (g.isEmpty() && rally.isEmpty()) {
			lines.add(ServerText.tr("fairtrade.tablet.clean").withStyle(ChatFormatting.GREEN));
			return lines;
		}

		TabletWords.Mood mood = TabletWords.mood(g.points(), config.threshold, rally.isPresent(), active, boycott);
		lines.add(exact ? ServerText.tr("fairtrade.tablet.points", g.points(), config.threshold)
			: ServerText.tr("fairtrade.tablet.mood", word(mood.key())).withStyle(mood == TabletWords.Mood.CALM ? ChatFormatting.GREEN : ChatFormatting.GOLD));

		// By cause; what was given before causes were counted, as "earlier". The board draws them as bars instead.
		Map<UnionState.Cause, Integer> causes = withCauses ? UnionMath.causePoints(g) : Map.of();
		int counted = withCauses ? 0 : g.points();
		for (UnionState.Cause cause : UnionState.Cause.values()) {
			int points = causes.getOrDefault(cause, 0);
			counted += points;
			if (points > 0) {
				lines.add(cause(ServerText.tr("fairtrade.tablet.cause." + cause.key()), points, config.threshold, exact));
			}
		}

		if (g.points() - counted > 0) {
			lines.add(cause(ServerText.tr("fairtrade.tablet.cause.earlier"), g.points() - counted, config.threshold, exact));
		}

		if (rally.isEmpty() && !boycott) {
			lines.add(exact ? ServerText.tr("fairtrade.tablet.left_exact", Math.max(0, config.threshold - g.points()),
				TabletWords.offencesLeft(g.points(), config.threshold, config.prisonerPoints))
				: ServerText.tr("fairtrade.tablet.left", word(TabletWords.left(g.points(), config.threshold, config.prisonerPoints).key())));
		}

		long day = rally.map(r -> r.signed() ? r.petition().orElseThrow().deadline() : r.day()).orElse(today);
		TabletWords.When when = TabletWords.when(rally.isPresent(), active, today, day);
		if (when != TabletWords.When.NOT_PLANNED || !boycott) {
			lines.add(exact && rally.isPresent() && !active ? ServerText.tr("fairtrade.tablet.rally_exact", Math.max(0L, day - today))
				: ServerText.tr("fairtrade.tablet.rally", word(when.key())).withStyle(active ? ChatFormatting.RED : ChatFormatting.WHITE));
		}

		rally.flatMap(UnionState.Rally::petition).ifPresent(petition -> lines.add(exact
			? ServerText.tr("fairtrade.tablet.petition." + petition.status().key() + "_exact", Math.max(0L, petition.deadline() - today))
			: ServerText.tr("fairtrade.tablet.petition." + petition.status().key())));

		if (g.ignored() > 0 && !boycott) {
			lines.add(exact ? ServerText.tr("fairtrade.tablet.ignored_exact", g.ignored(), config.boycottAfter)
				: ServerText.tr(config.boycottAfter - g.ignored() <= 1 ? "fairtrade.tablet.ignored_last" : "fairtrade.tablet.ignored"));
		}

		if (boycott) {
			long left = UnionMath.boycottDaysLeft(state, player.getUUID(), today);
			lines.add((exact ? ServerText.tr("fairtrade.tablet.boycott_exact", left)
				: ServerText.tr("fairtrade.tablet.boycott", word(TabletWords.days(left).key()))).withStyle(ChatFormatting.DARK_RED));
		}

		return lines;
	}

	/** A cause with its weight: points in creative, a word in survival (a lot from half the threshold). */
	private static Component cause(Component name, int points, int threshold, boolean exact) {
		return exact ? ServerText.tr("fairtrade.tablet.cause_exact", name, points)
			: ServerText.tr("fairtrade.tablet.cause", name, word(TabletWords.amount(points, threshold).key()));
	}

	/** "Villagers": the villagers of the village, nearest the bell first. */
	static List<Component> villagers(ServerLevel level, BlockPos bell, boolean exact) {
		FairTradeConfig config = ConfigManager.get();
		List<Villager> villagers = new ArrayList<>(Union.villagersOf(level, bell));
		villagers.sort(Comparator.comparingDouble(villager -> villager.blockPosition().distSqr(bell)));
		List<Component> lines = new ArrayList<>();
		for (Villager villager : villagers) {
			if (lines.size() >= UnionTabletPayload.MAX_LINES) {
				break;
			}

			MutableComponent who = who(villager);

			List<Component> facts = new ArrayList<>();
			FatigueState fatigue = Laws.fatigue(villager);
			if (!villager.isBaby() && Laws.fatigueApplies(villager)) {
				TabletWords.Tiredness tiredness = TabletWords.tiredness(fatigue.value(), config.laws.tiredAt, config.laws.exhaustedAt, fatigue.collapsed());
				facts.add(exact && !fatigue.collapsed() ? ServerText.tr("fairtrade.tablet.fatigue_exact",
					TabletWords.fatiguePercent(fatigue.value(), config.laws.exhaustedAt)) : word(tiredness.key()));
			}

			if (villager.isPassenger()) {
				facts.add(ServerText.tr("fairtrade.tablet.in_boat").withStyle(ChatFormatting.RED));
			} else if (Union.isPrisoner(villager, config) || Union.isLockedUpChild(villager, config)) {
				facts.add(ServerText.tr("fairtrade.tablet.locked_up").withStyle(ChatFormatting.RED));
			}

			if (exact) {
				facts.add(ServerText.tr("fairtrade.tablet.level", villager.getVillagerData().level()));
			}

			MutableComponent line = Component.empty().append(who.withStyle(ChatFormatting.WHITE));
			for (Component fact : facts) {
				line.append(Component.literal(", ").withStyle(ChatFormatting.GRAY)).append(fact);
			}

			lines.add(line);
		}

		if (lines.isEmpty()) {
			lines.add(ServerText.tr("fairtrade.tablet.no_villagers").withStyle(ChatFormatting.GRAY));
		}

		return lines;
	}

	private static MutableComponent word(String key) {
		return ServerText.tr("fairtrade.tablet.word." + key);
	}
}
