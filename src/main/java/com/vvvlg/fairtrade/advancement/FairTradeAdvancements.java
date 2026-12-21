package com.vvvlg.fairtrade.advancement;

import com.vvvlg.fairtrade.FairTrade;

import java.util.List;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import org.jspecify.annotations.Nullable;

/**
 * Grants the mod's advancements (data/fairtrade/advancement, the "Bellringer" tab). Most use the
 * "minecraft:impossible" trigger and are awarded from code, where the mod knows what happened; the tab's root also
 * unlocks on any villager trade, and the union tablet's on having one, as vanilla's criteria see it.
 */
public final class FairTradeAdvancements {
	public static final Identifier ROOT = FairTrade.id("root");
	public static final Identifier EXPLOITER = FairTrade.id("exploiter");
	public static final Identifier HONEST_BUSINESS = FairTrade.id("honest_business");
	public static final Identifier UNION_APPROVES = FairTrade.id("union_approves");
	public static final Identifier WHERE_IS_MY_LIBRARIAN = FairTrade.id("where_is_my_librarian");
	public static final Identifier OPEN_STALL = FairTrade.id("open_stall");
	public static final Identifier PROPER_SHOP = FairTrade.id("proper_shop");
	public static final Identifier HIRED_HAND = FairTrade.id("hired_hand");
	public static final Identifier SPECIAL_ORDER = FairTrade.id("special_order");
	public static final Identifier MASTERPIECE = FairTrade.id("masterpiece");
	public static final Identifier FIRST_RALLY = FairTrade.id("first_rally");
	public static final Identifier PAID_OFF = FairTrade.id("paid_off");
	public static final Identifier DEMANDS_MET = FairTrade.id("demands_met");
	public static final Identifier KEPT_WORD = FairTrade.id("kept_word");
	public static final Identifier BROKEN_PROMISE = FairTrade.id("broken_promise");
	public static final Identifier BOYCOTT = FairTrade.id("boycott");
	public static final Identifier GOLEM_LESSON = FairTrade.id("golem_lesson");
	public static final Identifier JAILBREAK = FairTrade.id("jailbreak");
	public static final Identifier THANKED = FairTrade.id("thanked");
	public static final Identifier THREE_THANKS = FairTrade.id("three_thanks");
	public static final Identifier UNION_TABLET = FairTrade.id("union_tablet");
	public static final Identifier FINE_PRINT = FairTrade.id("fine_print");
	public static final Identifier BELL_LAW = FairTrade.id("bell_law");
	public static final Identifier COUNCIL = FairTrade.id("council");
	public static final Identifier BY_THE_BLUEPRINT = FairTrade.id("by_the_blueprint");
	public static final Identifier QUIET_WEEK = FairTrade.id("quiet_week");
	public static final Identifier GENEROUS = FairTrade.id("generous");
	public static final Identifier LUNCH_BREAK = FairTrade.id("lunch_break");
	public static final Identifier IN_DEMAND = FairTrade.id("in_demand");
	public static final Identifier FIRST_FRIEND = FairTrade.id("first_friend");
	public static final Identifier CLOSE_FRIEND = FairTrade.id("close_friend");
	public static final Identifier ACQUAINTANCE = FairTrade.id("acquaintance");
	public static final Identifier REGULAR = FairTrade.id("regular");
	public static final Identifier ONE_OF_US = FairTrade.id("one_of_us");
	public static final Identifier KEEPER = FairTrade.id("keeper");
	public static final Identifier TWO_VILLAGES = FairTrade.id("two_villages");
	public static final Identifier BELL_GIVEN = FairTrade.id("bell_given");
	public static final Identifier OUTCAST = FairTrade.id("outcast");
	public static final Identifier REDEEMED = FairTrade.id("redeemed");
	public static final Identifier NAME_ON_THE_MAP = FairTrade.id("name_on_the_map");
	/** Of the ranks of villages: the files of fairtrade/village_ranks name them. */
	public static final Identifier RANK_VILLAGE = FairTrade.id("rank_village");
	public static final Identifier RANK_MARKET_VILLAGE = FairTrade.id("rank_market_village");
	public static final Identifier RANK_TOWN = FairTrade.id("rank_town");
	public static final Identifier ALMOST_A_TOWN = FairTrade.id("almost_a_town");
	/** The singing fish: its first song, and many songs from one fish. */
	public static final Identifier SINGING_FISH = FairTrade.id("singing_fish");
	public static final Identifier ENOUGH_ALREADY = FairTrade.id("enough_already");
	/** A village came out to protest against the player's singing fish. */
	public static final Identifier MUSIC_CRITICS = FairTrade.id("music_critics");
	/** Three singing fish or more sang one song together. */
	public static final Identifier FISH_CHOIR = FairTrade.id("fish_choir");
	public static final Identifier FISH_TOUR = FairTrade.id("fish_tour");
	public static final Identifier FISH_STAR = FairTrade.id("fish_star");
	public static final Identifier FISH_DAY = FairTrade.id("fish_day");
	public static final Identifier FISH_BAND = FairTrade.id("fish_band");
	public static final Identifier FISH_COMPOSER = FairTrade.id("fish_composer");
	public static final Identifier STALEFISH = FairTrade.id("stalefish");
	public static final Identifier STALEFISH_WIN = FairTrade.id("stalefish_win");
	public static final Identifier STALEFISH_CAT = FairTrade.id("stalefish_cat");
	/** Every advancement of the mod's but the root, for the tests. */
	public static final List<Identifier> ALL = List.of(EXPLOITER, HONEST_BUSINESS, UNION_APPROVES, WHERE_IS_MY_LIBRARIAN, OPEN_STALL, PROPER_SHOP,
		HIRED_HAND, SPECIAL_ORDER, MASTERPIECE, FIRST_RALLY, PAID_OFF, DEMANDS_MET, KEPT_WORD, BROKEN_PROMISE, BOYCOTT, GOLEM_LESSON, JAILBREAK, THANKED,
		THREE_THANKS, UNION_TABLET, FINE_PRINT, BELL_LAW, COUNCIL, BY_THE_BLUEPRINT, QUIET_WEEK, GENEROUS, LUNCH_BREAK, IN_DEMAND, FIRST_FRIEND, CLOSE_FRIEND,
		ACQUAINTANCE, REGULAR, ONE_OF_US, KEEPER, TWO_VILLAGES, BELL_GIVEN, OUTCAST, REDEEMED,
		NAME_ON_THE_MAP, RANK_VILLAGE, RANK_MARKET_VILLAGE, RANK_TOWN, ALMOST_A_TOWN, SINGING_FISH, ENOUGH_ALREADY, MUSIC_CRITICS, FISH_CHOIR, FISH_TOUR, FISH_STAR, FISH_DAY, FISH_BAND, FISH_COMPOSER, STALEFISH, STALEFISH_WIN, STALEFISH_CAT);

	/** Criterion name used by every advancement granted from code at once. */
	private static final String CRITERION = "fairtrade";

	private FairTradeAdvancements() {
	}

	public static void award(ServerPlayer player, Identifier id) {
		AdvancementHolder advancement = find(player, id);
		if (advancement != null) {
			player.getAdvancements().award(advancement, CRITERION);
			awardRoot(player);
		}
	}

	/**
	 * One more time towards an advancement that takes a few ("three_thanks"): its next criterion not yet met, in the order
	 * the file lists them, so the advancements screen shows how far along the player is.
	 */
	public static void awardNext(ServerPlayer player, Identifier id) {
		AdvancementHolder advancement = find(player, id);
		if (advancement == null) {
			return;
		}

		AdvancementProgress progress = player.getAdvancements().getOrStartProgress(advancement);
		for (List<String> requirement : advancement.value().requirements().requirements()) {
			for (String criterion : requirement) {
				if (progress.getCriterion(criterion) != null && !progress.getCriterion(criterion).isDone()) {
					player.getAdvancements().award(advancement, criterion);
					awardRoot(player);
					return;
				}
			}
		}
	}

	/** The player traded at a shop of this tier: a stall, a shop, a store. */
	public static void shopTier(ServerPlayer player, int tier) {
		if (tier >= 1) {
			award(player, OPEN_STALL);
		}

		if (tier >= 2) {
			award(player, PROPER_SHOP);
		}

		if (tier >= 3) {
			award(player, HONEST_BUSINESS);
		}
	}

	public static boolean isDone(ServerPlayer player, Identifier id) {
		AdvancementHolder advancement = find(player, id);
		return advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone();
	}

	/** Missing when a datapack removed it, or when its load conditions (the mod's items registered) weren't met. */
	private static @Nullable AdvancementHolder find(ServerPlayer player, Identifier id) {
		return player.level().getServer().getAdvancements().get(id);
	}

	private static void awardRoot(ServerPlayer player) {
		AdvancementHolder root = find(player, ROOT);
		if (root != null) {
			player.getAdvancements().award(root, CRITERION);
		}
	}
}
