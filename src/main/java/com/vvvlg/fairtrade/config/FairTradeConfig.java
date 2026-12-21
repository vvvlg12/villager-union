package com.vvvlg.fairtrade.config;

import com.vvvlg.fairtrade.ai.GatePolicy;
import com.vvvlg.fairtrade.blueprint.BlueprintSelection;
import com.vvvlg.fairtrade.blueprint.InstantBuild;
import com.vvvlg.fairtrade.core.AffinityMath;
import com.vvvlg.fairtrade.core.CombineMode;
import com.vvvlg.fairtrade.core.DemandMath;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.core.MarketMath;
import com.vvvlg.fairtrade.core.OwnershipMath;
import com.vvvlg.fairtrade.core.PricingSettings;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.core.VillageNameMath;
import com.vvvlg.fairtrade.core.WordFilter;
import com.vvvlg.fairtrade.core.VehicleBehavior;
import com.vvvlg.fairtrade.core.VillageCalendar;
import com.vvvlg.fairtrade.laws.SchedulePermission;
import com.vvvlg.fairtrade.speech.ChantSchedule;
import com.vvvlg.fairtrade.speech.SpeechMode;
import com.vvvlg.fairtrade.speech.SpeechVoice;
import com.vvvlg.fairtrade.union.JailbreakMode;

import java.util.ArrayList;
import java.util.List;

/**
 * Contents of config/fairtrade.json. Field names are written in snake_case by {@link ConfigManager}.
 * Missing fields keep the defaults below, so older files keep working after updates.
 */
public final class FairTradeConfig {
	/** Version of this file's layout, for migrating it after future changes (see {@link #migrate}). */
	public int configVersion = 2;
	public boolean enabled = true;
	public boolean debugLogging = false;
	/** Language of server-side texts shown to players who don't have the mod installed. */
	public String serverLanguage = "en_us";
	/**
	 * Register the mod's blocks and items (shop sign, ledger). Read once at startup. Turn off to keep the mod purely
	 * server-side: with modded content registered, clients without the mod cannot join.
	 */
	public boolean registerContent = true;
	public Pricing pricing = new Pricing();
	public Experience experience = new Experience();
	public Detection detection = new Detection();
	public Commands commands = new Commands();
	public Features features = new Features();
	public StayAtShop stayAtShop = new StayAtShop();
	public MarketBoard marketBoard = new MarketBoard();
	public Tips tips = new Tips();
	public Affinity affinity = new Affinity();
	public Trust trust = new Trust();
	public Elder elder = new Elder();
	public Ownership ownership = new Ownership();
	public Villages villages = new Villages();
	public Ranks ranks = new Ranks();
	public Witness witness = new Witness();
	public Outcast outcast = new Outcast();
	public Gifts gifts = new Gifts();
	public Greetings greetings = new Greetings();
	public Holidays holidays = new Holidays();
	public Fish fish = new Fish();
	public Repair repair = new Repair();
	public Perks perks = new Perks();
	public Contract contract = new Contract();
	public Shops shops = new Shops();
	public Laws laws = new Laws();
	public Leisure leisure = new Leisure();
	public Calendar calendar = new Calendar();
	public Market market = new Market();
	public Demand demand = new Demand();
	public Crafting crafting = new Crafting();
	public Orders orders = new Orders();
	public Rallies rallies = new Rallies();
	public Blueprints blueprints = new Blueprints();
	public Effects effects = new Effects();
	public Messages messages = new Messages();
	public Client client = new Client();

	public static final class Pricing {
		public CombineMode combineMode = CombineMode.MAX;
		public double multiplyCap = 3.0;
		public VehicleBehavior inVehicleBehavior = VehicleBehavior.REFUSE;
		public Multipliers multipliers = new Multipliers();
		public TierBonus tierBonus = new TierBonus();
		/**
		 * A tier-marked rich village house gives its shop's discount. Off: such a shop keeps its tier for the
		 * villager experience, but the prices only get the discount of the tier built for it (its own points).
		 */
		public boolean villageHouseDiscount = false;
		public boolean affectWanderingTrader = false;
		/** Bounds of the final price change, all causes together (state, shop tier, fatigue): x0.5 to x4 by default. */
		public double minMultiplier = 0.5;
		public double maxMultiplier = 4.0;
		/**
		 * Share of an offer's base price it never drops below, all discounts together (curing, reputation, the hero, the
		 * mod's own); 0 leaves it to vanilla.
		 */
		public double priceFloor = 0.3;
		/** The same for a villager kept locked up or in a boat, or overworked: curing it doesn't make a cell pay. */
		public double priceFloorMistreated = 0.55;
		/** A second cure inside this window suspends the cure discount for another full window. */
		public int repeatCureDays = 3;
		public double repeatCureMarkup = 0.10;
		/**
		 * Once a player has cured the same villager again too soon, of the gratitude (minor positive gossip) the villager feels
		 * for them only this much counts for its prices: one cure's worth, so curing it over and over stacks no more discount.
		 */
		public int repeatCureGratitude = 25;
	}

	public static final class Multipliers {
		public double inVehicle = 3.0;
		public double confined = 2.0;
		public double noShop = 1.5;
		public double offHours = 1.5;
		public double away = 1.25;
	}

	public static final class TierBonus {
		public double tier1 = 1.0;
		public double tier2 = 0.95;
		public double tier3 = 0.9;
	}

	/** Multiplier of the villager experience earned per trade at a shop of each tier. */
	public static final class Experience {
		public double tier1 = 1.0;
		public double tier2 = 1.25;
		public double tier3 = 1.5;

		public double forTier(int tier) {
			if (tier >= 3) {
				return this.tier3;
			}

			return tier == 2 ? this.tier2 : this.tier1;
		}
	}

	public static final class Features {
		public boolean statusBadge = true;
		public boolean shopSign = true;
		public boolean ledger = true;
		public boolean stayAtShop = true;
		public boolean marketBoard = true;
		public boolean contract = true;
	}

	public static final class StayAtShop {
		/** In a shop with a wall behind the workstation, the villager stands behind its counter to work. */
		public boolean behindCounter = true;
		/** Professions whose work takes them away from the workstation, e.g. farmers tending their fields. */
		public List<String> ignoredProfessions = new ArrayList<>(List.of("minecraft:farmer"));
	}

	public static final class MarketBoard {
		/** Traders within this many blocks of the board, horizontally, are listed. */
		public int radius = 96;
		/** The board only works with a bell (a village meeting point) within bell_radius blocks. */
		public boolean requireBell = true;
		public int bellRadius = 80;
		/** How long a trader picked on the board glows. */
		public int glowSeconds = 15;
		/** An empty map used on the board becomes a map of the village with a flag on every shop. */
		public boolean map = true;
		/** Zoom of the market map: 0 is the closest (128 blocks across), each step doubles it. */
		public int mapScale = 1;
		/** A comparator by the board reads how many shops round it are open now (0 to 15). */
		public boolean signal = true;
		/** How often the board counts its open shops again. */
		public int signalSeconds = 2;
	}

	/** Tips: shift + right-click a villager with an emerald. */
	public static final class Tips {
		public boolean enabled = true;
		/** Emeralds one villager takes from one player in a day. */
		public int emeraldsPerDay = 4;
		/** Emeralds that soften one point of what the village holds against the player. */
		public int emeraldsPerPoint = 2;
		/** The first tip of a day wins a discount from that villager the next day with this chance (0 to 1). */
		public double discountChance = 0.35;
		/** That discount, in percent of the price. The price floor still holds. */
		public int discountPercent = 4;
	}

	/**
	 * Affinity: every villager has its own attitude to every player, kept on the villager. It grows from trades with
	 * that villager, tips and special orders, only while the villager works in decent conditions.
	 */
	public static final class Affinity {
		public boolean enabled = true;
		/** Points for a completed trade. */
		public double perTrade = 1.0;
		/** Points for an emerald the villager took as a tip. */
		public double perTip = 1.5;
		/** Points for a special order collected; not held by daily_cap. */
		public double perOrder = 8.0;
		/** What a gain is multiplied by while the villager is not at a shop of its own (0 to 1). */
		public double offShopFactor = 0.5;
		/** The most points trades and tips with one villager bring a player in one day. */
		public double dailyCap = 6.0;
		/** The most points a bond holds. */
		public double cap = 100.0;
		/** Points from which the villager is friendly, a friend and a close friend: the word shown to the player. */
		public double friendlyAt = 20.0;
		public double friendAt = 50.0;
		public double closeAt = 80.0;
		/** Days without a trade, a tip or an order after which a bond starts to cool. */
		public int coolingAfterDays = 5;
		/** Points a bond loses for each day past that; 0 for bonds that never cool. It never cools below a floor set by the best it was. */
		public double coolingPerDay = 1.0;
		/** The discount a bond at the cap gives that player with that villager, in percent; less in proportion below the cap. */
		public double maxDiscountPercent = 6.0;

		public AffinityMath math() {
			return new AffinityMath(this.perTrade, this.perTip, this.perOrder, this.offShopFactor, this.dailyCap, this.cap, this.friendlyAt, this.friendAt,
				this.closeAt, this.coolingAfterDays, this.coolingPerDay, this.maxDiscountPercent);
		}
	}

	public static final class Laws {
		/** Villagers follow the laws set at bells and with work schedules. */
		public boolean enabled = true;
		/** Long days tire villagers: prices, mixed-up offers, sick leave. Off: laws only set the hours. */
		public boolean fatigueEnabled = true;
		/** Fatigue per in-game hour of work and of other waking time; recovery per hour of rest and of sleep in a bed. */
		public double workRate = 2.0;
		public double awakeRate = 1.0;
		public double restRate = 2.0;
		public double sleepRate = 3.0;
		public double tiredAt = 40.0;
		public double exhaustedAt = 70.0;
		/** Fatigue a villager comes back with from sick leave (at most). */
		public double recoveredAt = 40.0;
		public double tiredPrice = 1.2;
		public double exhaustedPrice = 1.4;
		/** Chance of each offer to be mixed up (shown as sold out) while trading with an exhausted villager. */
		public double confusedOfferChance = 0.35;
		/** In a break of the working day villagers go to a campfire near their workstation, or to the bell, and eat. */
		public boolean lunch = true;
		/** How far from its workstation a villager looks for a campfire to eat at. */
		public int lunchRadius = 12;
		/** Price multiplier while a villager works no more than content_work_hours a day and is rested. */
		public double contentPrice = 0.95;
		public int contentWorkHours = 6;
		/** Chance that a villager loses its job site when it collapses. */
		public double loseJobChance = 0.5;
		/** In-game hours a collapsed villager stays in bed on sick leave. */
		public double sickLeaveHours = 24.0;
		/** A cleric with a shop (tier 1+) this close makes sick leave pass this many times faster. */
		public double clericSpeedup = 2.0;
		public int clericRadius = 64;
		/** Collapsing villagers may die instead of going on sick leave. Off by default. */
		public boolean deathEnabled = false;
		public double deathChance = 0.25;
		/** Only the owner, the council and operators can break an owned bell. */
		public boolean protectOwnedBells = true;
		/** Owned bells survive explosions (creepers, TNT, beds and anchors, withers) and withers breaking blocks. */
		public boolean explosionProofOwnedBells = true;
		/**
		 * A broken bell drops as a bell that remembers its village: laws, owner and council, what the union holds against
		 * players. Put down again, the new bell has them.
		 */
		public boolean bellRemembersVillage = true;
		/**
		 * Blocks round a villager without a bell (its bell broken or moved) in which it takes the nearest bell as its
		 * village's. A villager whose bell still stands keeps it.
		 */
		public int bellSearchRadius = 48;
		/** Who may give a villager of a village without an owned bell its own schedule. */
		public SchedulePermission scheduleWithoutOwner = SchedulePermission.FIRST_SETTER;
		/**
		 * An owner away this many real days loses the bell: the council member seen last takes it over, or it is
		 * free. 0 turns this off.
		 */
		public int autoReleaseDays = 0;

		public FatigueMath fatigue() {
			return new FatigueMath(this.workRate, this.awakeRate, this.restRate, this.sleepRate, this.tiredAt, this.exhaustedAt, this.recoveredAt);
		}
	}

	/** Villagers need to go out in their free time; with and without laws. */
	public static final class Leisure {
		/** Villagers kept from going out get bored: dearer, and when gloomy they restock less and recover slower. */
		public boolean enabled = true;
		/** Going out: within this many blocks of the village bell... */
		public int bellRadius = 10;
		/** The bell counts only this far from the workstation and the bed: a bell in a trading hall is no outing. */
		public int bellAwayDistance = 8;
		/** ...or at least this many blocks from both its workstation and its bed, in its free time. */
		public int outingDistance = 16;
		/** Days without going out from which a bored villager is gloomy. */
		public int gloomyAfterDays = 3;
		public double boredPrice = 1.1;
		public double gloomyPrice = 1.25;
		/** Restocks a day while gloomy (vanilla: 2). */
		public int gloomyRestocksPerDay = 1;
		/** How fast a gloomy villager recovers from fatigue under a law: 0.5 is half as fast. */
		public double gloomyRecovery = 0.5;

		public LeisureMath math() {
			return new LeisureMath(this.gloomyAfterDays);
		}
	}

	/** The village calendar at bells with laws: a day off and a market day at the bell, night shifts. */
	public static final class Calendar {
		/** Bells with laws keep a calendar, unless the owner turns it off on the laws screen (bells whose laws are older start with it off). */
		public boolean enabled = true;
		public int daysPerWeek = 7;
		public int daysPerMonth = 30;
		public int monthsPerYear = 12;
		/** Every this many days is a market day at the bell; 0 for none. A market day wins over a day off. */
		public int marketEvery = 3;
		/** Every this many days is a day off: no work and no trading; 0 for none. */
		public int dayOffEvery = 7;
		/** On a market day a villager this close to its village's bell is at the market. */
		public int marketRadius = 12;
		/** Price at the market, on top of the others (the price floor still holds). */
		public double marketPrice = 0.95;
		/** Chance that a wandering trader comes to the bell on a market day. */
		public double wanderingTraderChance = 0.25;
		/** Price while the villager's working hours under the law reach into the night (18:00 to 06:00). */
		public double nightShiftPrice = 1.1;
		/** A comparator by a bell reads the phase of its village's day: 1 free time, 2 work, 3 gathering, 4 sleep, 5 day off, 6 market. */
		public boolean bellSignal = true;
		/**
		 * Real minutes a day lasts for the mod while the world clock is stuck (advance_time off, /time pause, a command
		 * block pinning it): restocks, grievances, boycotts and orders count days, and would wait for ever. 0: no day
		 * comes while the clock is stuck.
		 */
		public int stuckDayMinutes = 20;

		public VillageCalendar math() {
			return new VillageCalendar(this.daysPerWeek, this.daysPerMonth, this.monthsPerYear, this.marketEvery, this.dayOffEvery);
		}
	}

	/** The village market: a warehouse at each bell for the goods players sell to the villagers that meet there. */
	public static final class Market {
		/** What players sell to villagers goes to their village's warehouse; how long it lasts sets the price. */
		public boolean enabled = true;
		/** Stock for fewer days than this is a deficit: the villagers ask for fewer items. */
		public double deficitDays = 1.0;
		/** Stock for this many days or more is a surplus: the villagers ask for more items, up to surplus_price. */
		public double surplusFromDays = 3.0;
		/** Stock for this many days fills the warehouse: the villagers buy no more of it. */
		public double fullDays = 5.0;
		public double deficitPrice = 0.8;
		public double surplusPrice = 2.0;
		/** On top, for the goods the village needs today (shown on the market board). */
		public double needPrice = 0.9;
		public int needsPerDay = 2;
		/** The village uses one trade's worth of each good a day per this many villagers. */
		public int villagersPerTrade = 3;

		public MarketMath math() {
			return new MarketMath(this.deficitDays, this.surplusFromDays, this.fullDays, this.deficitPrice, this.surplusPrice, this.needPrice,
				this.villagersPerTrade);
		}
	}

	/** Village demand: buying a lot of one item makes it dearer at all the village's traders for a few days. */
	public static final class Demand {
		public boolean enabled = true;
		/** Purchases of one item a day in a village that don't raise its price. */
		public int freePerDay = 8;
		/** Each purchase after those raises the price this much, in percent. */
		public double stepPercent = 2.0;
		/** The most the price rises, in percent. The price floor and max_multiplier still hold. */
		public double maxPercent = 20.0;
		/** Days a full rise takes to cool down. */
		public double coolDays = 3.0;

		public DemandMath.Settings settings() {
			return new DemandMath.Settings(this.freePerDay, this.stepPercent, this.maxPercent, this.coolDays);
		}
	}

	/** Villagers make what they sell: a sold-out offer is made again at the shop in a few minutes. */
	public static final class Crafting {
		public boolean enabled = true;
		/** How many times a day each offer is made again; vanilla's restocks come on top. */
		public int timesPerDay = 2;
		/** Minutes of work to make an offer again in a store, a shop and a stall. */
		public double storeMinutes = 3.0;
		public double shopMinutes = 4.0;
		public double stallMinutes = 5.0;
		/** Villagers go round the stations of their trade while they make something, if a player is near to see it. */
		public boolean animations = true;
		/** With nothing to make, a villager at work now and then goes round its stations anyway, getting goods ready: only looks. */
		public boolean idleRounds = true;
		/** How long such a round takes. */
		public int idleRoundSeconds = 25;
		/** About how long a villager rests between such rounds. */
		public int idleRoundPauseSeconds = 90;
		/** Players can't use the station a villager works at now (its furnace while it smokes the meat). */
		public boolean lockStations = true;
		/** Without a key station of its trade (a forge for an iron sword) a villager doesn't make the thing; without others it comes out worse. */
		public boolean stationsMatter = true;
		/**
		 * Vanilla's restocks twice a calendar day, the second half a working day after the first (vanilla takes ten minutes
		 * since the last restock for a new day).
		 */
		public boolean restocksOnSchedule = true;
		/**
		 * Vanilla's restock at the workstation brings back what the villager sells as well. Off: only the day's first
		 * restock does; after it, only what it buys, and what it sells comes back when it has made it again.
		 */
		public boolean workstationRestocksGoods = false;

		public double minutes(int tier) {
			return tier >= 3 ? this.storeMinutes : tier == 2 ? this.shopMinutes : this.stallMinutes;
		}
	}

	/**
	 * Special orders: a master (level 5) of a craft in a store takes an order for something better than it sells, paid
	 * half up front; it works on it for days and sells nothing meanwhile.
	 */
	public static final class Orders {
		public boolean enabled = true;
		/** Days of work an order takes: only the villager's work hours at its shop count. */
		public double workDays = 3.0;
		/** Emeralds an order costs, half when ordering and half when collecting it. */
		public int price = 48;
		/** Days a finished order waits to be collected before the villager gives it up, and the deposit with it. */
		public int keepDays = 10;
		/** Minutes of a break after each round of work on an order: it trades its first level's offers then. */
		public double breakMinutes = 1.0;
		/**
		 * Days an order may stand still (the master away from its shop, a key station gone) before its customer may
		 * cancel it with the ticket and get the deposit back.
		 */
		public int cancelAfterDays = 2;

		public int deposit() {
			return Math.clamp(this.price / 2, 1, 64);
		}

		public int remainder() {
			return Math.clamp(this.price - this.deposit(), 0, 64);
		}
	}

	/**
	 * The union stands up for the villagers: a village holds it against a player who trades with villagers kept locked
	 * up, kills villagers or works them into sick leave. Enough of it and the villagers rally for a working day and
	 * trade with nobody; ignore three rallies and they boycott that player.
	 */
	public static final class Rallies {
		public boolean enabled = true;
		/** Points for trading with a villager locked up or in a boat (once a day for each villager). */
		public int prisonerPoints = 3;
		public int repeatCurePoints = 1;
		/** Points for killing a villager of the village. */
		public int killingPoints = 5;
		/** Points for a schedule that worked a villager into sick leave, to the player who set it. */
		public int overworkPoints = 3;
		/**
		 * Points for a child of the village that was free and is now locked up or in a boat, to the player nearest to it
		 * (once a day for each child): twice a prisoner's.
		 */
		public int childPoints = 6;
		/** Points for a child born in a cell or a breeder it can't get out of, to the player nearest to it; 0: none. */
		public int birthPoints = 1;
		/** Points for hitting a villager of the village (once a day for each villager); 0: none. */
		public int hitPoints = 1;
		/** Breaking the bed or workstation of a villager of the village is held against the player. */
		public boolean homes = true;
		/** Points for it (once a day for each villager); 0: none. */
		public int homePoints = 2;
		/** Children of the village run round their parents' rallies. */
		public boolean childrenJoin = true;
		/** Points from which the village plans a rally against the player. */
		public int threshold = 10;
		/** Points forgiven for each day without new offence. */
		public int forgivePerDay = 1;
		/** Days after a rally before the next one. */
		public int cooldownDays = 3;
		/** Emeralds that pay the union off and end a rally (right-click the bell with them), before what adds to it. */
		public int payoff = 16;
		/** One more emerald to pay off for every this many points the village holds against the player; 0: none. */
		public int payoffPerPoints = 4;
		/** Percent more to pay off for each time the player paid this village off within payoff_memory_days. */
		public int payoffGrowth = 50;
		/** Days a payoff counts towards the next one's price. */
		public int payoffMemoryDays = 30;
		/**
		 * The ralliers speak this well of a player who put things right (gossip points each, the vanilla kind that lowers
		 * prices a little), once in met_gossip_days at most; 0: never.
		 */
		public int metGossip = 5;
		public int metGossipDays = 7;
		/** A rally lasts this many real minutes at most, also with the day's clock stopped; then it ends as at evening. */
		public int rallyMaxMinutes = 10;
		/**
		 * A child locked up is held against the player who put a block this close to it (or placed the boat or minecart
		 * it sits in) within child_trace_days; nobody's if nobody did.
		 */
		public int childTraceRadius = 3;
		public int childTraceDays = 1;
		/** Days a union stays remembered at a bell that is gone, for its villagers to take to their next bell. */
		public int lostBellDays = 14;
		/** Rallies ignored before the village boycotts the player. */
		public int boycottAfter = 3;
		/** Days the village won't trade with a player it boycotts. */
		public int boycottDays = 3;
		/** A law with this many work hours or fewer meets the demand for rest. */
		public int fairWorkHours = 8;
		/** Rallying villagers shout their demands to players nearby. */
		public boolean chants = true;
		/** Seconds between two chants of a rally, at least two. */
		public int chantSeconds = 6;
		/**
		 * Before a rally a villager hands the player a petition: signing it promises to put things right and puts the
		 * rally off; a promise broken makes the rally angrier.
		 */
		public boolean petitions = true;
		/** Days a signed petition gives the player to put things right. */
		public int petitionDays = 2;
		/**
		 * A village with nothing to complain about (nobody locked up or overworked, nothing held against anybody) now and
		 * then gathers at the bell to thank the player who trades with it most, with a small gift.
		 */
		public boolean thanks = true;
		/** Chance in a hundred that a day is a day of thanks, while all is well. */
		public int thanksChance = 20;
		/** Trades with the village a player needs since its last thanks to be thanked. */
		public int thanksMinTrades = 24;
		/** Days after a thanks before the next one. */
		public int thanksCooldownDays = 7;
		/** Emeralds in the gift. */
		public int thanksGift = 3;
		/**
		 * Picketing a prisoner for a player who ignored rallies before, the villagers free it (see jailbreak_mode) and it
		 * walks to the bell with them.
		 */
		public boolean jailbreak = true;
		/**
		 * How they free it: ESCAPE, it slips out and turns up at the bell, a note left in the cell, nothing broken; BREAK,
		 * they break one block of the cell tagged fairtrade:cage_breakable (wood, glass, a fence, a door; never stone) or
		 * the boat, where mobs may break blocks (mobGriefing, and on NeoForge other mods' say).
		 */
		public JailbreakMode jailbreakMode = JailbreakMode.ESCAPE;
		/** Rallies the player ignored before the picketers break the prisoner out. */
		public int jailbreakAfter = 1;
		/**
		 * The village's iron golem walks up to a player the village boycotts (or who ignored golem_after rallies) and hits
		 * them once, never below four hearts; once a day at most, never in creative or spectator mode or on peaceful.
		 */
		public boolean golemWarning = true;
		/** Rallies the player ignored before the golem warns them, boycott or not. */
		public int golemAfter = 2;
		/**
		 * The union tablet: a cartographer of level 2 sells it; it shows the player what the village at the nearest bell
		 * holds against them, and how its villagers are doing. Needs register_content.
		 */
		public boolean tablet = true;
		/** Emeralds the cartographer asks for the tablet. */
		public int tabletPrice = 8;
		/** How many papers the tablet holds (contracts, schedules, petitions, tickets, maps); 0 for none. */
		public int tabletSheets = 1;
		/** The sheet of a tablet held in the hand is looked over again after this many seconds; 0: it stays a picture. */
		public int tabletLiveSeconds = 1;
		/** The tablet is lit by the world and by its own lamp only: in the dark without one it can't be read. */
		public boolean tabletNeedsLight = true;
		/** The light of the glowstone lamp and of the redstone lamp on a tablet, 1 to 15. */
		public int tabletGlowLight = 7;
		public int tabletLampLight = 14;
		/** The redstone lamp burns this many minutes on one redstone dust, and takes this many of them. */
		public int tabletLampMinutes = 10;
		public int tabletLampDust = 8;
		/** A tablet with the big clip holds this many papers more. */
		public int tabletClipSheets = 3;
		/** How far from the village it remembers a tablet with the bell antenna still hears its bell; 0: anywhere in that world. */
		public int tabletLinkRange = 0;
	}

	/** Buildings to copy, shown in the ledger book: the mod's, data packs', and the server's own in config/fairtrade/blueprints. */
	public static final class Blueprints {
		public boolean enabled = true;
		/** Larger files are not loaded (blocks each way); the book sends a blueprint's blocks when a player opens it. */
		public int maxSize = 48;
		/** Who may build a blueprint at once from its ghost, in creative mode. */
		public InstantBuild buildNow = InstantBuild.OPERATORS;
		/** Seconds a building built at once from its ghost takes to go up, block by block; 0 puts it all in at once. */
		public double buildSeconds = 5.0;
		/** Players may show their blueprint ghosts to others (everyone, or the ones they choose). */
		public boolean shareGhosts = true;
		/** Operators pick a building to save by right-clicking two corners with a stick; a frame shows the area. */
		public boolean stickSelection = true;
		/** The frame's colour (#RRGGBB) when the area fits a blueprint (max_size each way). */
		public String selectionColor = "#55FF55";
		/** The frame's colour (#RRGGBB) when the area is too big for one. */
		public String selectionTooBigColor = "#FF5555";
		/** Blocks a builder marks the corners with: on a clicked corner, they are left out of the saved blueprint. */
		public List<String> markerBlocks = new ArrayList<>(List.of("minecraft:lime_concrete"));
	}

	/** Messages the mod sends to players. */
	public static final class Messages {
		/** Action bar line when a trade opens with a villager that isn't at its shop, or is tired. */
		public boolean tradeFeedback = true;
		/** Tips in chat, like how a labor contract works after signing one. */
		public boolean tips = true;
		/** Chat news when a villager goes on sick leave or dies of exhaustion. */
		public boolean collapseNews = true;
		/**
		 * How villagers speak: IMMERSIVE (they speak no language: sounds and particles, a neutral line over the hotbar
		 * where the player needs to know, rally chants as a rhythm) or NORMAL (they say their lines).
		 */
		public SpeechVoice speechStyle = SpeechVoice.IMMERSIVE;
		/** Each player with the mod picks for themselves how villagers speak to them; off, everyone gets speech_style. */
		public boolean playersChooseVoice = true;
	}

	/** Preferences of this game client; they apply on any server. */
	public static final class Client {
		/** The colored status line over the trading screen. */
		public boolean showStatusBadge = true;
		/** How many more times each offer can be traded, under its arrow in the trading screen. */
		public boolean showStock = true;
		/** A blueprint's ghost goes away once every block of it is in place. */
		public boolean hideFinishedGhost = true;
		/** Build it now puts a building up block by block (the server's blueprints.build_seconds), not all at once. */
		public boolean animatedBuild = true;
		/** How villagers speak to this player: in words, or with sounds and a neutral line over the hotbar (where the server lets players choose). */
		public SpeechVoice voice = SpeechVoice.IMMERSIVE;
		/** Ask how villagers speak, with a picture of each way, the next time a world is joined. */
		public boolean askVoice = true;
		/** What villagers say: in bubbles over their heads, in chat, or both. */
		public SpeechMode speech = SpeechMode.BUBBLES;
		/** On a holiday villagers wear the holiday's hat (drawn on this client only). */
		public boolean holidayHats = true;
		/** On a holiday garlands hang over the shops (drawn on this client only). */
		public boolean holidayGarlands = true;
		/** The name of a village the player comes to, at the top of the screen. */
		public boolean villageTitles = true;
		/** The ledger opens in the hand before its screen does, the tablet is read in the hand itself (26.x). */
		public boolean handAnimations = true;
		/** While a blueprint's ghost is shown, the ledger in the hand lies open with the plan of its layer (26.x, with handAnimations). */
		public boolean blueprintInHand = true;
		/** Now and then, standing still, the player does something with that open ledger: half shuts it, turns it to the cover. */
		public boolean ledgerFidgets = true;
		/** The ledger in the hand comes up before the eyes for its screen, the world seen round it (26.x, with handAnimations). */
		public boolean ledgerRaised = true;
	}

	/**
	 * Village trust: what a village thinks of a player, from how many of its people are the player's friends, the
	 * player's deeds for it and what its union holds against them. The number maps to a step with a name.
	 */
	public static final class Trust {
		public boolean enabled = true;
		/** How much of the bonds value (0 to 100: the mean of the player's best bonds in the village) goes into trust. */
		public double bondWeight = 0.6;
		/** How much trust one point the village's union holds against the player takes. */
		public double grievanceWeight = 2.0;
		/** The bonds value is the mean over as many villagers as the village has grown-ups, but no fewer and no more than these. */
		public int friendsMin = 3;
		public int friendsMax = 8;
		/** The most deeds for the village count for. */
		public double deedsCap = 40.0;
		/** Trust below which a player is an outcast, and from which an acquaintance, a regular, one of us and a keeper of the bell. */
		public double strangerAt = -20.0;
		public double acquaintanceAt = 10.0;
		public double regularAt = 25.0;
		public double oneOfUsAt = 50.0;
		public double keeperAt = 75.0;
		/** How far below a step's threshold trust must fall for the step to be lost. */
		public double hysteresis = 3.0;
		/** Game days away from the village after which the deeds start to fade, and by how much a day. */
		public int awayGraceDays = 5;
		public double deedsCoolingPerDay = 0.5;
		/** Trades made with a village before it kept standings: this many count as one deed, up to patron_deeds_cap. */
		public int patronTradesPerDeed = 8;
		public double patronDeedsCap = 15.0;

		public TrustMath math() {
			return new TrustMath(this.bondWeight, this.grievanceWeight, this.friendsMin, this.friendsMax, this.deedsCap, this.strangerAt, this.acquaintanceAt,
				this.regularAt, this.oneOfUsAt, this.keeperAt, this.hysteresis, this.awayGraceDays, this.deedsCoolingPerDay, this.patronTradesPerDeed,
				this.patronDeedsCap);
		}
	}

	/** The village elder: the most experienced working villager of a bell, who shows the player the elder's slate. */
	public static final class Elder {
		public boolean enabled = true;
		/** Game days an elder not seen among its village's loaded villagers (while others are) is kept before the next one takes over. */
		public int absentDays = 2;
		/** A trickle of sparkles over the elder's head now and then. */
		public boolean particles = true;
	}

	/** Who may take a free village bell: a village cannot be taken, its trust has to be earned. */
	public static final class Ownership {
		/** Off: anyone takes a free bell by saving its laws, as before 0.5.0. */
		public boolean enabled = true;
		/** The step a player needs with a village to take its free bell, and the trust at that step. */
		public TrustMath.Step claimStep = TrustMath.Step.ONE_OF_US;
		public double claimTrustMin = 60.0;
		/** In single player: as before (OFF), an easier step (EASY) or the same rule as on a server (FULL). */
		public OwnershipMath.Solo solo = OwnershipMath.Solo.EASY;
		public TrustMath.Step soloStep = TrustMath.Step.ACQUAINTANCE;
		/** The elder has to be this close to the bell to hand it over. */
		public int elderRadius = 16;
		/** Called from the bell screen, an elder this close to the bell comes to it (the player has to stay as close). */
		public int elderCallRadius = 48;
		/** The seconds a called elder has to get there. */
		public int elderCallSeconds = 60;
		/** The seconds the elder stays by the bell, facing the new owner, after handing it over (0: it goes at once). */
		public int ceremonySeconds = 5;
		/** A bell nobody meets at, with grown villagers this close, still counts as a village's: it takes their trust. */
		public int founderRadius = 32;
		/**
		 * In a world from an older version: how well a village knows, to begin with, the player who owns its bell and the
		 * members of its council. STRANGER for no such start.
		 */
		public TrustMath.Step ownerStep = TrustMath.Step.ONE_OF_US;
		public TrustMath.Step councilStep = TrustMath.Step.REGULAR;

		public OwnershipMath.Rule rule(boolean solo) {
			return new OwnershipMath.Rule(this.enabled, solo, this.solo, this.claimStep, this.claimTrustMin, this.soloStep);
		}
	}

	/** What villages are called: made-up names from the lang files (fairtrade/village_names.json says how many), or a player's. */
	public static final class Villages {
		public boolean enabled = true;
		/** No two villages this close, in blocks, have the same made-up name, while there are names left. */
		public int uniqueRadius = 2000;
		/** Who renames a village: a signed name tag, sneaking, on its bell. */
		public VillageNameMath.RenameRight rename = VillageNameMath.RenameRight.COUNCIL;
		/** Days of the game until a village may be renamed again. */
		public int renameDays = 7;
		/** The most characters of a name a player gives. */
		public int nameLength = 32;
		/** Words no player may name a village with, also inside other words (see {@link WordFilter}); empty allows any. */
		public List<String> bannedWords = new ArrayList<>();
		/** A player who comes to a village reads its name. */
		public boolean announce = true;
		/** How close to the bell, in blocks, a player has come to the village; twice as far away the visit is over. */
		public int titleRadius = 64;
		/** Minutes out of a village until coming back to it is another visit. */
		public int titleMinutes = 10;
	}

	/** What a village is: a hamlet, a village, a market village, a town. What each asks for and gives is in fairtrade/village_ranks. */
	public static final class Ranks {
		/** Villages have ranks (villages.enabled has to be on too). */
		public boolean enabled = true;
		/** A village below its rank keeps it for this many days, to put things right; then it falls by one rank. */
		public int fallDays = 3;
		/** A rank gives what its file says: traders on market days, a huge fir for a holiday, a fair. Off: a rank is only a name. */
		public boolean perks = true;
		/** A town holds a fair on the last day of its month (needs perks, and a bell that keeps the calendar). */
		public boolean fair = true;
		/** Fireworks over a village that has risen, and at noon of a town's fair. */
		public boolean fireworks = true;
	}

	/** Some bad deeds count only if a villager saw them: a home wrecked; a killing counts in full only then. */
	public static final class Witness {
		public boolean enabled = true;
		/** Villagers this close to the deed may see it. */
		public double radius = 16.0;
		/** The nearest this many are looked at (each a ray of sight). */
		public int maxChecks = 6;
		/** A killing nobody saw counts this share of its points: the village finds the body and suspects. */
		public double unseenKillShare = 0.5;
		/** How much the witness's bond with the player drops. */
		public double bondLoss = 10.0;
	}

	/** An outcast: a player whose trust with a village fell to the bottom, and the way back. */
	public static final class Outcast {
		/** The villagers of the village don't trade with an outcast at all. */
		public boolean refuseTrade = true;
		/** How many goods (of what the village lacks, or emeralds) the penance asks for. */
		public int penanceGoods = 24;
		/** Game days after the penance the village sells dear, without discounts, and the step stays low. */
		public int scarDays = 20;
		/** What the prices are multiplied by during the scar. */
		public double scarPrice = 1.5;
		/** The highest step during the scar. */
		public TrustMath.Step scarStepCap = TrustMath.Step.REGULAR;
		/** A fall again during the scar multiplies the next penance by this. */
		public int repeatFactor = 2;
	}

	/** Gifts to the elder: goods the village needs today, given for nothing, count as deeds for the village. */
	public static final class Gifts {
		public boolean enabled = true;
		/** Deeds one parcel earns. */
		public double deedsPerParcel = 1.0;
		/** The most parcels a village's elder takes from one player in a game day. */
		public int parcelsPerDay = 3;
		/** A parcel holds as many of the good as this many trades take, never more than a stack. */
		public int parcelTrades = 1;
	}

	/** Repair at masters: an armorer, a toolsmith or a weaponsmith takes a worn item of its trade and gives it back mended. */
	public static final class Repair {
		public boolean enabled = true;
		/** The level a master must have to repair (4 is an expert). */
		public int minLevel = 4;
		/** Working hours a worn-out item takes; less worn, less time. */
		public int maxHours = 6;
		/** Emeralds for a worn-out item of wood, leather, stone, gold or copper; less worn, less. */
		public int priceCheap = 3;
		/** Emeralds for a worn-out item of iron or chainmail. */
		public int priceIron = 6;
		/** Emeralds for a worn-out diamond item. */
		public int priceDiamond = 12;
		/** The step with the village from which its masters repair for a player. */
		public TrustMath.Step minStep = TrustMath.Step.STRANGER;
		/** Seconds to use the master again to hand the item over after it named the price. */
		public int confirmSeconds = 10;
	}

	/** What a step with the village gives a player, on top of the bond with each villager. */
	public static final class Perks {
		public boolean enabled = true;
		/** The step from which special orders cost less. */
		public TrustMath.Step orderDiscountFrom = TrustMath.Step.REGULAR;
		/** How much less a special order costs from that step (0.1 is a tenth). */
		public double orderDiscount = 0.1;
		/** The step from which special orders are made faster. */
		public TrustMath.Step orderFasterFrom = TrustMath.Step.ONE_OF_US;
		/** How much less time a special order takes from that step (0.25 is a quarter). */
		public double orderFaster = 0.25;
		/** The step from which the village's iron golem goes for a monster that attacks the player. */
		public TrustMath.Step golemFrom = TrustMath.Step.ONE_OF_US;
		/** How far, in blocks, a golem comes from to defend the player. */
		public double golemRadius = 32.0;
		/** The step from which a trade tells the player where in the village the same is sold cheaper. */
		public TrustMath.Step tipFrom = TrustMath.Step.KEEPER;
		/** How far, in blocks, from the trader other traders are looked at for the tip. */
		public double tipRadius = 48.0;
		/** Minutes before the same villager gives the same player a tip again. */
		public int tipCooldownMinutes = 1;
	}

	/** Villagers meet a player who comes near with a gesture, by what the village thinks of them: no words. */
	public static final class Greetings {
		public boolean enabled = true;
		/** How near, in blocks, a player comes before a villager that sees them greets them. */
		public double radius = 6.0;
		/** Real minutes before the same villager greets the same player again (20 is a game day). */
		public int cooldownMinutes = 20;
		/** The step from which villagers bow. */
		public TrustMath.Step bowFrom = TrustMath.Step.ONE_OF_US;
		/** The step from which villagers nod (a villager that is the player's friend nods anyway). */
		public TrustMath.Step nodFrom = TrustMath.Step.REGULAR;
	}

	/** Holidays from datapack files (fairtrade/holidays), by the server's real date: a discount, greetings, the bell at noon. */
	public static final class Holidays {
		public boolean enabled = true;
		/** A holiday is on whatever the date (the first one): to try it out or take screenshots. */
		public boolean always = false;
		/** On a holiday the village bells ring at noon and fireworks go up over them. */
		public boolean fireworks = true;
		/** A player who joins the world on a holiday reads about it in chat. */
		public boolean announce = true;
		/** Once a holiday the village's elder (or any villager, without one) gives a player it knows a gift; what is in it is the holiday's file's. */
		public boolean gifts = true;
		/** Once a day on a holiday a fair comes to each village's bell with a player near: traders with one rare offer each (the holiday's file). */
		public boolean fair = true;
		/** Garlands hang over the shops on a holiday; drawn by the clients, nothing is placed. */
		public boolean garlands = true;
		/** A shop with a sign: its garland runs from the sign along the wall this many blocks each way; 0 hangs it inside. */
		public int garlandReach = 3;
		/** How many traders come to a fair. */
		public int fairTraders = 2;
		/** The hour the fair comes, by the game's clock (8 is 8:00). */
		public int fairFrom = 8;
		/** The hour the fair's traders leave. */
		public int fairUntil = 18;
		/** A stocking on a wall gets a gift every this many days of the world (the clock counts: slept or skipped days too); 0: never. Not only on holidays. */
		public int stockingDays = 3;
		/** How bright a fir with lights or a star on it is, as a block light (15 a lantern); 0: it gives no light. */
		public int firLight = 12;
		/** A rich village puts up its huge fir by the bell on a holiday that has one ("village_fir"), and takes it down after. */
		public boolean villageFir = true;
		/** How far from the bell, in blocks, the village looks for a free, level place for it. */
		public int villageFirRadius = 12;
	}

	/** The singing fish on its plaque. */
	public static final class Fish {
		/** A singing fish sings when its button is pressed or it gets a redstone signal; off, it only hangs there. */
		public boolean enabled = true;
		/** How loud it sings, 1 as loud as a note block; louder is heard further. */
		public double volume = 1.0;
		/** Seconds a fish rests after a song before it sings again. */
		public int pauseSeconds = 2;
		/** Villagers this many blocks around come to listen and dance; 0: nobody comes. */
		public int listenRadius = 12;
		/** How many villagers come at most. */
		public int listeners = 4;
		/** After this many songs from one fish in a day, villagers stop coming and grumble; 0: never. */
		public int annoyAfter = 8;
		/** Villagers asleep this many blocks around wake up when the fish sings; 0: they sleep on. */
		public int wakeRadius = 16;
		/**
		 * Waking villagers is held against whoever started the song (for a redstone signal, whoever hung the fish), in the
		 * union's grievance points; 0: not held against anyone.
		 */
		public int nightPoints = 1;
		/** Days those points last. */
		public int nightDays = 1;
		/** Cats this many blocks around come and sit staring at the singing fish; 0: they pay it no mind. */
		public int catRadius = 16;
		/** The fish runs on a battery: it sings this many songs, then only twitches until it gets redstone dust. 0: no battery. */
		public int batterySongs = 30;
		/** Songs one redstone dust gives it. */
		public int chargePerDust = 10;
		/** Below this share of a full battery the fish sings slower and lower. */
		public double lowBattery = 0.2;
		/** On a holiday the fish knows a holiday song and sings it first, wearing a hat. */
		public boolean holidaySongs = true;
		/** A fisherman who becomes a master sells a singing fish. */
		public boolean fishermanSells = true;
		/** Its price in emeralds. */
		public int price = 24;
		/** How likely the fisherman's fish is a golden one. */
		public double goldenChance = 0.15;
		/** Songs from one fish for the advancement "That's Enough!". */
		public int enoughSongs = 50;
		/** The song a plain (crafted) fish knows, by its id: the only one it sings. "home": its homeland's song. */
		public String plainSong = "home";
		/** Songs' worth of battery a plain fish uses up for one song. */
		public int plainCost = 3;
		/** A fish plays the mod's songs with its homeland's folk instruments (a pufferfish with taiko drums, a salmon with a drone). */
		public boolean homeBands = true;
		/** A fancy fish also sings the songs (.nbs, Note Block Studio) in the folder config/fairtrade/fish_songs of the game or server. */
		public boolean songFiles = true;
		/** A song file longer than this, in seconds, is cut off there. */
		public int fileMaxSeconds = 300;
		/** A song file bigger than this, in kilobytes, is not read. */
		public int fileMaxKb = 1024;
		/** After a fish woke the village on this many nights, the villagers protest against it the next day; 0: never. */
		public int protestNights = 3;
		/** How long the protest goes on, in seconds. */
		public int protestSeconds = 90;
		/** How many villagers come out at most. */
		public int protesters = 8;
		/** Fish this many blocks around one that starts a song sing along, in harmony; 0: each sings alone. */
		public int choirRadius = 4;
		/** How many fish sing together at most, the first one counted. */
		public int choirSize = 4;
		/** Every villager has a favourite song: it is gladder to hear it, and asks for it now and then. */
		public boolean favorites = true;
		/** Chance that a villager dancing to some other song asks for its favourite. */
		public double requestChance = 0.15;
		/** The fish feels the weather: slower and lower in the rain, off key in a thunderstorm. */
		public boolean weather = true;
		/** Chance of each note to come out off key in a thunderstorm. */
		public double thunderSour = 0.3;
		/** When a fish set with a clock sings, in ticks of the day (0 is sunrise, 1000 an hour later). */
		public int alarmTime = 100;
		/** Fatigue a villager whose favourite song the alarm sings sheds. */
		public double alarmRest = 10.0;
		/** After this many songs the fish goes hoarse till it gets a honey bottle; 0: never. */
		public int hoarseAfter = 150;
		/** Some songs a deluxe fish only knows from a sheet of music (master fishermen and wandering traders sell them). */
		public boolean sheets = true;
		/** What a sheet of music costs, in emeralds. */
		public int sheetPrice = 6;
		/** A fish set as a radio station (a lightning rod on it) gets the fish this many blocks around to sing with it; 0: no radio. */
		public int radioRadius = 48;
		/** Shares of villagers that are fans of singing fish, and that hate them. */
		public double fans = 0.2;
		public double haters = 0.15;
		/** Fans come from this many times farther than the others. */
		public double fanReach = 1.5;
		/** The union's anthem: a fish near the bell sings it when the union thanks a player, and the player gets its sheet; "": none. */
		public String anthem = "fairtrade:union_anthem";
		/** How far from the bell a fish sings the anthem. */
		public int anthemRadius = 32;
		/** The quiet nights law (a switch of the village laws): a fish waking the village at night counts so many times more against
		 * whoever started it, and they pay the village so many emeralds. */
		public double quietTimes = 2.0;
		public int quietFine = 2;
		/** Fame: every song a fish finishes earns it fame (a point, and some for each villager who danced); by it a fish ranks up
		 * (Local, Regional, Star, Legend) and its audience comes from farther. */
		public boolean fame = true;
		public int fameBase = 1;
		public int famePerDancer = 2;
		/** Fame for the first rank: rank n needs n squared times this. */
		public int fameStep = 30;
		/** How much farther, in shares of the plain reach, a fish draws its audience for each rank. */
		public double fameReach = 0.25;
		/** A fish sung in a village it never sang in (its bell within this many blocks) is on tour: a bonus of fame for each new stop. */
		public int tourRadius = 64;
		public int tourBonus = 15;
		/** The hit of the week: one song is the village craze for this many days (it changes by itself), and earns this many times the fame. */
		public boolean craze = true;
		public int crazeDays = 3;
		public double hitTimes = 2.0;
		/** The hit draws its audience from this many times farther. */
		public double hitReach = 1.5;
		/** Fish Day: every this many days, at this time of day (ticks), every fish sings; the fame is this many times. 0 days: never. */
		public boolean fishDay = true;
		public int fishDayEvery = 7;
		public int fishDayHour = 6000;
		public int fishDayLength = 3000;
		public double fishDayTimes = 3.0;
		/** Wall band members (crab, frog, turtle) within this many blocks of a singing fish play along. */
		public int bandRadius = 5;
		/** The composer: players write their own songs on a sheet of music; this many steps at most, and this many songs a fish keeps. */
		public boolean compose = true;
		public int composeSteps = 64;
		public int composeSongs = 6;
		/**
		 * The Stalefish: a fish of this rank (see FishFame) hung over a lit campfire for this many seconds dries into a fish
		 * that plays chess; how far it looks ahead (plies), how much worse than its best a move may be (hundredths of a pawn),
		 * and how near a player stays to play.
		 */
		public boolean chess = true;
		public int chessRank = 4;
		public int chessDrySeconds = 1200;
		public int chessDepth = 2;
		public int chessSloppiness = 40;
		public double chessReach = 8.0;
		/** A ginger cat near the Stalefish plays the game for the player. */
		public boolean chessCat = true;
		public double chessCatReach = 3.0;
		public int chessCatDepth = 3;
		public int chessCatThinkTicks = 30;
		/** How near the Stalefish its chess table must stand, and how long the fish thinks before it moves (ticks). */
		public double chessTableReach = 4.0;
		public int chessReplyTicks = 16;
		/** How long an idle game keeps its table from other players (seconds). */
		public int chessTableHoldSeconds = 120;
		/** How far behind (hundredths of a pawn) the fish must be to take a draw. */
		public int chessDrawAccept = 150;
		/** A ginger cat that loses sweeps the pieces off the table. */
		public boolean chessCatSweeps = true;
	}

	/** Sounds and particles. */
	public static final class Effects {
		/** Tired villagers sigh and yawn now and then. */
		public boolean fatigueSounds = true;
		/** Particles over tired, exhausted and sick villagers. */
		public boolean fatigueParticles = true;
		/** Angry particles over gloomy villagers now and then. */
		public boolean boredomParticles = true;
		/** A shop sign clicks when it switches between OPEN and CLOSED. */
		public boolean signClick = true;
	}

	public static final class Shops {
		/** A workstation that a working villager's shop counts as decoration (a barrel for storage) isn't taken by other villagers. */
		public boolean protectDecor = true;
		/** A rich village's house built as a stall or a shop (its template ends in _tier1 or _tier2) gives no higher tier: a store is the player's to build. */
		public boolean villageHouseCeiling = true;
		/** Shift+right-click a workstation, then a villager, with the ledger: the villager works there. */
		public boolean ledgerBinding = true;
		/** How far from the workstation the villager may be; vanilla gives a job site up beyond ~100 blocks. */
		public int bindRadius = 48;
		/** The bell's owner and council may send the villagers of shops other players built in their village. */
		public boolean villageOwnerOverridesShops = true;
		/** Which fence gates villagers open by themselves: all, those of their own shop, or none (vanilla). */
		public GatePolicy villagersOpenGates = GatePolicy.OWN_SHOP;
		/** With OWN_SHOP: gates this many blocks from the villager's workstation are its shop's. */
		public int gateRadius = 12;
		/** A shop sign belongs to the nearest claimed workstation this many blocks away. */
		public int signRadius = 5;
		/** Shops of the same trade at the same bell, with their keepers at work, bring each other's prices down. */
		public boolean competition = true;
		/** Price drop for each rival shop. */
		public double rivalDiscount = 0.03;
		/** The most the rivals together take off the price. */
		public double maxRivalDiscount = 0.1;
		/** How long the count of a village's rivals of one trade is kept before it is made again. */
		public int rivalRecountSeconds = 5;
		/** A showcase near a shop takes its trade's look and shows what the shopkeeper sells. */
		public boolean showcase = true;
		/** A showcase belongs to the nearest claimed workstation this many blocks away. */
		public int showcaseRadius = 10;
		/** How many goods a showcase shows (1 to 3). */
		public int showcaseItems = 3;
		/** The shopkeeper farther than this from its workstation: the showcase stands empty. */
		public int showcaseKeeperRadius = 32;
		/** How often a showcase looks at its shop again. */
		public int showcaseUpdateSeconds = 3;
		/** The shopkeeper lays the goods out at the start of its working day and packs them at the end; if it can't get to the showcase in this long, it happens anyway. */
		public int showcaseErrandSeconds = 30;
	}

	public static final class Contract {
		/** Emeralds paid on signing, by villager level: novice, apprentice, journeyman, expert, master. */
		public List<Integer> signingBonus = new ArrayList<>(DEFAULT_SIGNING_BONUS);
		/** A hired villager farther than this from its employer teleports next to them, like a tamed wolf. */
		public double teleportDistance = 12.0;
		/** A contract lapses when its employer has not been near the villager (online, in its world) for this many days. */
		public int absentDays = 14;

		public int bonusFor(int villagerLevel) {
			int index = Math.clamp(villagerLevel, 1, this.signingBonus.size()) - 1;
			return this.signingBonus.get(index);
		}
	}

	private static final List<Integer> DEFAULT_SIGNING_BONUS = List.of(1, 2, 3, 4, 5);

	public static final class Detection {
		/** Max distance from the villager to its job site to count as "at the shop". */
		public double atShopRadius = 4.0;
		/** Fewer reachable standing cells than this means the villager is confined. */
		public int minFreeArea = 6;
		/** Upper bound of cells the confinement flood fill may examine. */
		public int floodFillLimit = 64;
		public int cacheTtlSeconds = 30;
	}

	public static final class Commands {
		public boolean inspectForEveryone = true;
	}

	public PricingSettings pricingSettings() {
		Multipliers m = this.pricing.multipliers;
		TierBonus t = this.pricing.tierBonus;
		return new PricingSettings(
			m.inVehicle, m.confined, m.noShop, m.offHours, m.away,
			t.tier1, t.tier2, t.tier3,
			this.pricing.combineMode, this.pricing.multiplyCap, this.pricing.inVehicleBehavior
		);
	}

	/**
	 * Brings a file written by an older version up to date. Version 2 (0.6.0): the tablet holds 1 paper and 3 more with
	 * the big clip; a file still with the old defaults, 7 and 9, gets the new ones, numbers set by hand stay.
	 */
	private void migrate() {
		if (this.configVersion < 2 && this.rallies != null) {
			if (this.rallies.tabletSheets == 7) {
				this.rallies.tabletSheets = 1;
			}

			if (this.rallies.tabletClipSheets == 9) {
				this.rallies.tabletClipSheets = 3;
			}
		}

		this.configVersion = Math.max(this.configVersion, 2);
	}

	/** Replaces nulls and out-of-range values with safe ones, after bringing an older file up to date. */
	void sanitize() {
		this.migrate();
		if (this.serverLanguage == null || this.serverLanguage.isBlank()) {
			this.serverLanguage = "en_us";
		}

		if (this.pricing == null) {
			this.pricing = new Pricing();
		}

		if (this.detection == null) {
			this.detection = new Detection();
		}

		if (this.commands == null) {
			this.commands = new Commands();
		}

		if (this.experience == null) {
			this.experience = new Experience();
		}

		if (this.features == null) {
			this.features = new Features();
		}

		if (this.stayAtShop == null) {
			this.stayAtShop = new StayAtShop();
		}

		if (this.stayAtShop.ignoredProfessions == null) {
			this.stayAtShop.ignoredProfessions = new ArrayList<>();
		}

		if (this.marketBoard == null) {
			this.marketBoard = new MarketBoard();
		}

		MarketBoard b = this.marketBoard;
		b.radius = Math.clamp(b.radius, 16, 256);
		b.bellRadius = Math.clamp(b.bellRadius, 8, 256);
		b.glowSeconds = Math.clamp(b.glowSeconds, 1, 120);
		b.mapScale = Math.clamp(b.mapScale, 0, 4);
		b.signalSeconds = Math.clamp(b.signalSeconds, 1, 60);

		if (this.tips == null) {
			this.tips = new Tips();
		}

		Tips tipping = this.tips;
		tipping.emeraldsPerDay = Math.clamp(tipping.emeraldsPerDay, 1, 64);
		tipping.emeraldsPerPoint = Math.clamp(tipping.emeraldsPerPoint, 1, 64);
		tipping.discountChance = Math.clamp(tipping.discountChance, 0.0, 1.0);
		tipping.discountPercent = Math.clamp(tipping.discountPercent, 0, 20);

		if (this.affinity == null) {
			this.affinity = new Affinity();
		}

		Affinity bonds = this.affinity;
		bonds.cap = Math.clamp(bonds.cap, 1.0, 1000.0);
		bonds.perTrade = Math.clamp(bonds.perTrade, 0.0, bonds.cap);
		bonds.perTip = Math.clamp(bonds.perTip, 0.0, bonds.cap);
		bonds.perOrder = Math.clamp(bonds.perOrder, 0.0, bonds.cap);
		bonds.offShopFactor = Math.clamp(bonds.offShopFactor, 0.0, 1.0);
		bonds.dailyCap = Math.clamp(bonds.dailyCap, 0.0, bonds.cap);
		bonds.friendlyAt = Math.clamp(bonds.friendlyAt, 0.0, bonds.cap);
		bonds.friendAt = Math.clamp(bonds.friendAt, bonds.friendlyAt, bonds.cap);
		bonds.closeAt = Math.clamp(bonds.closeAt, bonds.friendAt, bonds.cap);
		bonds.coolingAfterDays = Math.clamp(bonds.coolingAfterDays, 0, 1000);
		bonds.coolingPerDay = Math.clamp(bonds.coolingPerDay, 0.0, bonds.cap);
		bonds.maxDiscountPercent = Math.clamp(bonds.maxDiscountPercent, 0.0, 50.0);

		if (this.trust == null) {
			this.trust = new Trust();
		}

		Trust standing = this.trust;
		standing.bondWeight = Math.clamp(standing.bondWeight, 0.0, 10.0);
		standing.grievanceWeight = Math.clamp(standing.grievanceWeight, 0.0, 100.0);
		standing.friendsMin = Math.clamp(standing.friendsMin, 1, 64);
		standing.friendsMax = Math.clamp(standing.friendsMax, standing.friendsMin, 64);
		standing.deedsCap = Math.clamp(standing.deedsCap, 0.0, 1000.0);
		standing.strangerAt = Math.clamp(standing.strangerAt, -1000.0, 1000.0);
		standing.acquaintanceAt = Math.clamp(standing.acquaintanceAt, standing.strangerAt, 1000.0);
		standing.regularAt = Math.clamp(standing.regularAt, standing.acquaintanceAt, 1000.0);
		standing.oneOfUsAt = Math.clamp(standing.oneOfUsAt, standing.regularAt, 1000.0);
		standing.keeperAt = Math.clamp(standing.keeperAt, standing.oneOfUsAt, 1000.0);
		standing.hysteresis = Math.clamp(standing.hysteresis, 0.0, 100.0);
		standing.awayGraceDays = Math.clamp(standing.awayGraceDays, 0, 1000);
		standing.deedsCoolingPerDay = Math.clamp(standing.deedsCoolingPerDay, 0.0, 100.0);
		standing.patronTradesPerDeed = Math.clamp(standing.patronTradesPerDeed, 1, 10000);
		standing.patronDeedsCap = Math.clamp(standing.patronDeedsCap, 0.0, standing.deedsCap);

		if (this.elder == null) {
			this.elder = new Elder();
		}

		this.elder.absentDays = Math.clamp(this.elder.absentDays, 1, 100);

		if (this.ranks == null) {
			this.ranks = new Ranks();
		}

		this.ranks.fallDays = Math.clamp(this.ranks.fallDays, 0, 365);
		if (this.villages == null) {
			this.villages = new Villages();
		}

		this.villages.rename = this.villages.rename == null ? VillageNameMath.RenameRight.COUNCIL : this.villages.rename;
		this.villages.uniqueRadius = Math.clamp(this.villages.uniqueRadius, 0, 100000);
		this.villages.renameDays = Math.clamp(this.villages.renameDays, 0, 365);
		this.villages.titleRadius = Math.clamp(this.villages.titleRadius, 0, 256);
		this.villages.titleMinutes = Math.clamp(this.villages.titleMinutes, 0, 1440);
		this.villages.nameLength = Math.clamp(this.villages.nameLength, 3, 50);
		this.villages.bannedWords = this.villages.bannedWords == null ? new ArrayList<>()
			: new ArrayList<>(this.villages.bannedWords.stream().filter(word -> word != null && !word.isBlank()).toList());

		if (this.ownership == null) {
			this.ownership = new Ownership();
		}

		Ownership owning = this.ownership;
		owning.claimStep = owning.claimStep == null ? TrustMath.Step.ONE_OF_US : owning.claimStep;
		owning.soloStep = owning.soloStep == null ? TrustMath.Step.ACQUAINTANCE : owning.soloStep;
		owning.solo = owning.solo == null ? OwnershipMath.Solo.EASY : owning.solo;
		owning.ownerStep = owning.ownerStep == null ? TrustMath.Step.ONE_OF_US : owning.ownerStep;
		owning.councilStep = owning.councilStep == null ? TrustMath.Step.REGULAR : owning.councilStep;
		owning.claimTrustMin = Math.clamp(owning.claimTrustMin, -1000.0, 1000.0);
		owning.elderRadius = Math.clamp(owning.elderRadius, 4, 128);
		owning.elderCallRadius = Math.clamp(owning.elderCallRadius, owning.elderRadius, 128);
		owning.elderCallSeconds = Math.clamp(owning.elderCallSeconds, 5, 600);
		owning.ceremonySeconds = Math.clamp(owning.ceremonySeconds, 0, 60);
		owning.founderRadius = Math.clamp(owning.founderRadius, 0, 128);

		if (this.witness == null) {
			this.witness = new Witness();
		}

		this.witness.radius = Math.clamp(this.witness.radius, 1.0, 64.0);
		this.witness.maxChecks = Math.clamp(this.witness.maxChecks, 1, 32);
		this.witness.unseenKillShare = Math.clamp(this.witness.unseenKillShare, 0.0, 1.0);
		this.witness.bondLoss = Math.clamp(this.witness.bondLoss, 0.0, 1000.0);

		if (this.outcast == null) {
			this.outcast = new Outcast();
		}

		Outcast cast = this.outcast;
		cast.penanceGoods = Math.clamp(cast.penanceGoods, 1, 640);
		cast.scarDays = Math.clamp(cast.scarDays, 0, 365);
		cast.scarPrice = Math.clamp(cast.scarPrice, 1.0, 10.0);
		cast.scarStepCap = cast.scarStepCap == null ? TrustMath.Step.REGULAR : cast.scarStepCap;
		cast.repeatFactor = Math.clamp(cast.repeatFactor, 1, 10);

		if (this.gifts == null) {
			this.gifts = new Gifts();
		}

		this.gifts.deedsPerParcel = Math.clamp(this.gifts.deedsPerParcel, 0.1, 100.0);
		this.gifts.parcelsPerDay = Math.clamp(this.gifts.parcelsPerDay, 1, 64);
		this.gifts.parcelTrades = Math.clamp(this.gifts.parcelTrades, 1, 64);

		if (this.greetings == null) {
			this.greetings = new Greetings();
		}

		this.greetings.radius = Math.clamp(this.greetings.radius, 1.0, 32.0);
		this.greetings.cooldownMinutes = Math.clamp(this.greetings.cooldownMinutes, 1, 1440);
		this.greetings.bowFrom = this.greetings.bowFrom == null ? TrustMath.Step.ONE_OF_US : this.greetings.bowFrom;
		this.greetings.nodFrom = this.greetings.nodFrom == null ? TrustMath.Step.REGULAR : this.greetings.nodFrom;

		if (this.holidays == null) {
			this.holidays = new Holidays();
		}

		this.holidays.fairTraders = Math.clamp(this.holidays.fairTraders, 1, 8);
		this.holidays.garlandReach = Math.clamp(this.holidays.garlandReach, 0, 8);
		this.holidays.stockingDays = Math.clamp(this.holidays.stockingDays, 0, 365);
		this.holidays.firLight = Math.clamp(this.holidays.firLight, 0, 15);
		this.holidays.villageFirRadius = Math.clamp(this.holidays.villageFirRadius, 4, 32);
		// The game's day starts at 6:00: the fair keeps to it, up to midnight.
		this.holidays.fairFrom = Math.clamp(this.holidays.fairFrom, 6, 23);
		this.holidays.fairUntil = Math.clamp(this.holidays.fairUntil, this.holidays.fairFrom + 1, 24);

		if (this.fish == null) {
			this.fish = new Fish();
		}

		this.fish.volume = Math.clamp(this.fish.volume, 0.1, 4.0);
		this.fish.pauseSeconds = Math.clamp(this.fish.pauseSeconds, 0, 600);
		this.fish.listenRadius = Math.clamp(this.fish.listenRadius, 0, 32);
		this.fish.listeners = Math.clamp(this.fish.listeners, 0, 16);
		this.fish.annoyAfter = Math.clamp(this.fish.annoyAfter, 0, 1000);
		this.fish.wakeRadius = Math.clamp(this.fish.wakeRadius, 0, 32);
		this.fish.nightPoints = Math.clamp(this.fish.nightPoints, 0, 5);
		this.fish.nightDays = Math.clamp(this.fish.nightDays, 1, 30);
		this.fish.catRadius = Math.clamp(this.fish.catRadius, 0, 32);
		this.fish.batterySongs = Math.clamp(this.fish.batterySongs, 0, 1000);
		this.fish.chargePerDust = Math.clamp(this.fish.chargePerDust, 1, 1000);
		this.fish.lowBattery = Math.clamp(this.fish.lowBattery, 0.0, 1.0);
		this.fish.price = Math.clamp(this.fish.price, 1, 64);
		this.fish.goldenChance = Math.clamp(this.fish.goldenChance, 0.0, 1.0);
		this.fish.enoughSongs = Math.clamp(this.fish.enoughSongs, 1, 10000);
		this.fish.plainCost = Math.clamp(this.fish.plainCost, 1, 100);
		this.fish.fileMaxSeconds = Math.clamp(this.fish.fileMaxSeconds, 10, 1800);
		this.fish.fileMaxKb = Math.clamp(this.fish.fileMaxKb, 16, 16384);
		this.fish.protestNights = Math.clamp(this.fish.protestNights, 0, 100);
		this.fish.protestSeconds = Math.clamp(this.fish.protestSeconds, 10, 600);
		this.fish.protesters = Math.clamp(this.fish.protesters, 1, 32);
		this.fish.choirRadius = Math.clamp(this.fish.choirRadius, 0, 16);
		this.fish.choirSize = Math.clamp(this.fish.choirSize, 1, 16);
		this.fish.requestChance = Math.clamp(this.fish.requestChance, 0.0, 1.0);
		this.fish.thunderSour = Math.clamp(this.fish.thunderSour, 0.0, 1.0);
		this.fish.alarmTime = Math.clamp(this.fish.alarmTime, 0, 23999);
		this.fish.alarmRest = Math.clamp(this.fish.alarmRest, 0.0, 100.0);
		this.fish.hoarseAfter = Math.clamp(this.fish.hoarseAfter, 0, 100000);
		this.fish.sheetPrice = Math.clamp(this.fish.sheetPrice, 1, 64);
		this.fish.radioRadius = Math.clamp(this.fish.radioRadius, 0, 128);
		this.fish.fans = Math.clamp(this.fish.fans, 0.0, 1.0);
		this.fish.haters = Math.clamp(this.fish.haters, 0.0, 1.0 - this.fish.fans);
		this.fish.fanReach = Math.clamp(this.fish.fanReach, 1.0, 4.0);
		this.fish.anthem = this.fish.anthem == null ? "" : this.fish.anthem.trim();
		this.fish.anthemRadius = Math.clamp(this.fish.anthemRadius, 1, 64);
		this.fish.quietTimes = Math.clamp(this.fish.quietTimes, 1.0, 10.0);
		this.fish.quietFine = Math.clamp(this.fish.quietFine, 0, 64);
		this.fish.fameBase = Math.clamp(this.fish.fameBase, 0, 100);
		this.fish.famePerDancer = Math.clamp(this.fish.famePerDancer, 0, 100);
		this.fish.fameStep = Math.clamp(this.fish.fameStep, 1, 100000);
		this.fish.fameReach = Math.clamp(this.fish.fameReach, 0.0, 2.0);
		this.fish.tourRadius = Math.clamp(this.fish.tourRadius, 8, 512);
		this.fish.tourBonus = Math.clamp(this.fish.tourBonus, 0, 1000);
		this.fish.crazeDays = Math.clamp(this.fish.crazeDays, 1, 100);
		this.fish.hitTimes = Math.clamp(this.fish.hitTimes, 1.0, 10.0);
		this.fish.hitReach = Math.clamp(this.fish.hitReach, 1.0, 4.0);
		this.fish.fishDayEvery = Math.clamp(this.fish.fishDayEvery, 0, 1000);
		this.fish.fishDayHour = Math.clamp(this.fish.fishDayHour, 0, 23999);
		this.fish.fishDayLength = Math.clamp(this.fish.fishDayLength, 200, 24000);
		this.fish.fishDayTimes = Math.clamp(this.fish.fishDayTimes, 1.0, 10.0);
		this.fish.bandRadius = Math.clamp(this.fish.bandRadius, 1, 16);
		this.fish.composeSteps = Math.clamp(this.fish.composeSteps, 8, 128);
		this.fish.composeSongs = Math.clamp(this.fish.composeSongs, 1, 32);
		this.fish.chessRank = Math.clamp(this.fish.chessRank, 0, com.vvvlg.fairtrade.core.FishFame.MAX_RANK);
		this.fish.chessDrySeconds = Math.clamp(this.fish.chessDrySeconds, 1, 240000);
		this.fish.chessDepth = Math.clamp(this.fish.chessDepth, 1, 4);
		this.fish.chessSloppiness = Math.clamp(this.fish.chessSloppiness, 0, 500);
		this.fish.chessReach = Math.clamp(this.fish.chessReach, 3.0, 32.0);
		this.fish.chessCatReach = Math.clamp(this.fish.chessCatReach, 1.0, 16.0);
		this.fish.chessCatDepth = Math.clamp(this.fish.chessCatDepth, 1, 4);
		this.fish.chessCatThinkTicks = Math.clamp(this.fish.chessCatThinkTicks, 0, 400);
		this.fish.chessTableReach = Math.clamp(this.fish.chessTableReach, 1.5, 8.0);
		this.fish.chessReplyTicks = Math.clamp(this.fish.chessReplyTicks, 0, 200);
		this.fish.chessTableHoldSeconds = Math.clamp(this.fish.chessTableHoldSeconds, 10, 3600);
		this.fish.chessDrawAccept = Math.clamp(this.fish.chessDrawAccept, 0, 2000);
		// The 0.7.0 test builds' default, before fish had homelands.
		if (this.fish.plainSong == null || this.fish.plainSong.equals("fairtrade:glub_boogie")) {
			this.fish.plainSong = "home";
		}

		if (this.repair == null) {
			this.repair = new Repair();
		}

		this.repair.minLevel = Math.clamp(this.repair.minLevel, 1, 5);
		this.repair.maxHours = Math.clamp(this.repair.maxHours, 1, 48);
		this.repair.priceCheap = Math.clamp(this.repair.priceCheap, 1, 64);
		this.repair.priceIron = Math.clamp(this.repair.priceIron, 1, 64);
		this.repair.priceDiamond = Math.clamp(this.repair.priceDiamond, 1, 64);
		this.repair.minStep = this.repair.minStep == null ? TrustMath.Step.STRANGER : this.repair.minStep;
		this.repair.confirmSeconds = Math.clamp(this.repair.confirmSeconds, 2, 60);
		if (this.perks == null) {
			this.perks = new Perks();
		}

		Perks perk = this.perks;
		perk.orderDiscountFrom = perk.orderDiscountFrom == null ? TrustMath.Step.REGULAR : perk.orderDiscountFrom;
		perk.orderDiscount = clamp(perk.orderDiscount, 0.0, 0.9);
		perk.orderFasterFrom = perk.orderFasterFrom == null ? TrustMath.Step.ONE_OF_US : perk.orderFasterFrom;
		perk.orderFaster = clamp(perk.orderFaster, 0.0, 0.9);
		perk.golemFrom = perk.golemFrom == null ? TrustMath.Step.ONE_OF_US : perk.golemFrom;
		perk.golemRadius = clamp(perk.golemRadius, 4.0, 64.0);
		perk.tipFrom = perk.tipFrom == null ? TrustMath.Step.KEEPER : perk.tipFrom;
		perk.tipRadius = clamp(perk.tipRadius, 8.0, 128.0);
		perk.tipCooldownMinutes = Math.clamp(perk.tipCooldownMinutes, 0, 60);

		if (this.contract == null) {
			this.contract = new Contract();
		}

		Contract c = this.contract;
		if (c.signingBonus == null || c.signingBonus.size() != DEFAULT_SIGNING_BONUS.size() || c.signingBonus.contains(null)) {
			c.signingBonus = new ArrayList<>(DEFAULT_SIGNING_BONUS);
		}

		c.signingBonus.replaceAll(bonus -> Math.clamp(bonus, 0, 64));
		c.teleportDistance = clamp(c.teleportDistance, 6.0, 64.0);
		c.absentDays = Math.clamp(c.absentDays, 1, 365);

		if (this.shops == null) {
			this.shops = new Shops();
		}

		this.shops.bindRadius = Math.clamp(this.shops.bindRadius, 4, 64);
		this.shops.gateRadius = Math.clamp(this.shops.gateRadius, 2, 32);
		this.shops.signRadius = Math.clamp(this.shops.signRadius, 1, 8);
		this.shops.rivalDiscount = clamp(this.shops.rivalDiscount, 0.0, 1.0);
		this.shops.maxRivalDiscount = clamp(this.shops.maxRivalDiscount, 0.0, 1.0);
		this.shops.rivalRecountSeconds = Math.clamp(this.shops.rivalRecountSeconds, 1, 60);
		this.shops.showcaseRadius = Math.clamp(this.shops.showcaseRadius, 1, 16);
		this.shops.showcaseItems = Math.clamp(this.shops.showcaseItems, 1, 3);
		this.shops.showcaseKeeperRadius = Math.clamp(this.shops.showcaseKeeperRadius, 4, 128);
		this.shops.showcaseUpdateSeconds = Math.clamp(this.shops.showcaseUpdateSeconds, 1, 60);
		this.shops.showcaseErrandSeconds = Math.clamp(this.shops.showcaseErrandSeconds, 5, 300);
		if (this.shops.villagersOpenGates == null) {
			this.shops.villagersOpenGates = GatePolicy.OWN_SHOP;
		}

		if (this.laws == null) {
			this.laws = new Laws();
		}

		Laws l = this.laws;
		l.workRate = clamp(l.workRate, 0.0, 100.0);
		l.awakeRate = clamp(l.awakeRate, 0.0, 100.0);
		l.restRate = clamp(l.restRate, 0.0, 100.0);
		l.sleepRate = clamp(l.sleepRate, 0.0, 100.0);
		l.exhaustedAt = clamp(l.exhaustedAt, 1.0, FatigueMath.MAX);
		l.tiredAt = clamp(l.tiredAt, 0.0, l.exhaustedAt);
		l.bellSearchRadius = Math.clamp(l.bellSearchRadius, 8, 128);
		l.recoveredAt = clamp(l.recoveredAt, 0.0, FatigueMath.MAX - 1.0);
		l.tiredPrice = clamp(l.tiredPrice, 0.01, 64.0);
		l.exhaustedPrice = clamp(l.exhaustedPrice, 0.01, 64.0);
		l.contentPrice = clamp(l.contentPrice, 0.01, 64.0);
		l.contentWorkHours = Math.clamp(l.contentWorkHours, 0, 24);
		l.confusedOfferChance = clamp(l.confusedOfferChance, 0.0, 1.0);
		l.lunchRadius = Math.clamp(l.lunchRadius, 1, 32);
		l.loseJobChance = clamp(l.loseJobChance, 0.0, 1.0);
		l.deathChance = clamp(l.deathChance, 0.0, 1.0);
		l.sickLeaveHours = clamp(l.sickLeaveHours, 1.0, 240.0);
		l.clericSpeedup = clamp(l.clericSpeedup, 1.0, 10.0);
		l.clericRadius = Math.clamp(l.clericRadius, 8, 128);
		l.autoReleaseDays = Math.clamp(l.autoReleaseDays, 0, 3650);
		if (l.scheduleWithoutOwner == null) {
			l.scheduleWithoutOwner = SchedulePermission.FIRST_SETTER;
		}

		if (this.leisure == null) {
			this.leisure = new Leisure();
		}

		Leisure r = this.leisure;
		r.bellRadius = Math.clamp(r.bellRadius, 2, 64);
		r.bellAwayDistance = Math.clamp(r.bellAwayDistance, 0, 64);
		r.outingDistance = Math.clamp(r.outingDistance, 4, 128);
		r.gloomyAfterDays = Math.clamp(r.gloomyAfterDays, 2, 30);
		r.boredPrice = clamp(r.boredPrice, 0.01, 64.0);
		r.gloomyPrice = clamp(r.gloomyPrice, 0.01, 64.0);
		r.gloomyRestocksPerDay = Math.clamp(r.gloomyRestocksPerDay, 1, 2);
		r.gloomyRecovery = clamp(r.gloomyRecovery, 0.1, 1.0);

		if (this.calendar == null) {
			this.calendar = new Calendar();
		}

		Calendar cal = this.calendar;
		cal.daysPerWeek = Math.clamp(cal.daysPerWeek, 2, 30);
		cal.daysPerMonth = Math.clamp(cal.daysPerMonth, 7, 100);
		cal.monthsPerYear = Math.clamp(cal.monthsPerYear, 1, 24);
		cal.marketEvery = Math.clamp(cal.marketEvery, 0, 30);
		cal.dayOffEvery = Math.clamp(cal.dayOffEvery, 0, 30);
		cal.marketRadius = Math.clamp(cal.marketRadius, 4, 64);
		cal.stuckDayMinutes = Math.clamp(cal.stuckDayMinutes, 0, 1440);
		cal.marketPrice = clamp(cal.marketPrice, 0.01, 64.0);
		cal.wanderingTraderChance = clamp(cal.wanderingTraderChance, 0.0, 1.0);
		cal.nightShiftPrice = clamp(cal.nightShiftPrice, 0.01, 64.0);

		if (this.market == null) {
			this.market = new Market();
		}

		if (this.demand == null) {
			this.demand = new Demand();
		}

		Demand demanded = this.demand;
		demanded.freePerDay = Math.clamp(demanded.freePerDay, 0, 1000);
		demanded.stepPercent = Math.clamp(demanded.stepPercent, 0.0, 100.0);
		demanded.maxPercent = Math.clamp(demanded.maxPercent, 0.0, 100.0);
		demanded.coolDays = Math.clamp(demanded.coolDays, 0.0, 30.0);

		Market k = this.market;
		k.deficitDays = clamp(k.deficitDays, 0.0, 30.0);
		k.surplusFromDays = clamp(k.surplusFromDays, k.deficitDays, 60.0);
		k.fullDays = clamp(k.fullDays, k.surplusFromDays, 90.0);
		k.deficitPrice = clamp(k.deficitPrice, 0.01, 64.0);
		k.surplusPrice = clamp(k.surplusPrice, 0.01, 64.0);
		k.needPrice = clamp(k.needPrice, 0.01, 64.0);
		k.needsPerDay = Math.clamp(k.needsPerDay, 0, 8);
		k.villagersPerTrade = Math.clamp(k.villagersPerTrade, 1, 64);

		if (this.crafting == null) {
			this.crafting = new Crafting();
		}

		Crafting making = this.crafting;
		making.idleRoundSeconds = Math.clamp(making.idleRoundSeconds, 5, 300);
		making.idleRoundPauseSeconds = Math.clamp(making.idleRoundPauseSeconds, 10, 3600);
		making.timesPerDay = Math.clamp(making.timesPerDay, 0, 16);
		making.storeMinutes = clamp(making.storeMinutes, 0.05, 60.0);
		making.shopMinutes = clamp(making.shopMinutes, 0.05, 60.0);
		making.stallMinutes = clamp(making.stallMinutes, 0.05, 60.0);

		if (this.rallies == null) {
			this.rallies = new Rallies();
		}

		Rallies u = this.rallies;
		u.prisonerPoints = Math.clamp(u.prisonerPoints, 0, 100);
		u.repeatCurePoints = Math.clamp(u.repeatCurePoints, 0, 100);
		u.killingPoints = Math.clamp(u.killingPoints, 0, 100);
		u.overworkPoints = Math.clamp(u.overworkPoints, 0, 100);
		u.childPoints = Math.clamp(u.childPoints, 0, 100);
		u.birthPoints = Math.clamp(u.birthPoints, 0, 100);
		u.hitPoints = Math.clamp(u.hitPoints, 0, 100);
		u.chantSeconds = Math.clamp(u.chantSeconds, ChantSchedule.MIN_SECONDS, 120);
		u.homePoints = Math.clamp(u.homePoints, 0, 100);
		u.threshold = Math.clamp(u.threshold, 1, 100);
		u.forgivePerDay = Math.clamp(u.forgivePerDay, 0, 100);
		u.cooldownDays = Math.clamp(u.cooldownDays, 1, 30);
		u.payoff = Math.clamp(u.payoff, 1, 64);
		u.payoffPerPoints = Math.clamp(u.payoffPerPoints, 0, 100);
		u.payoffGrowth = Math.clamp(u.payoffGrowth, 0, 500);
		u.payoffMemoryDays = Math.clamp(u.payoffMemoryDays, 1, 365);
		u.metGossip = Math.clamp(u.metGossip, 0, 25);
		u.metGossipDays = Math.clamp(u.metGossipDays, 1, 100);
		u.rallyMaxMinutes = Math.clamp(u.rallyMaxMinutes, 1, 60);
		u.childTraceRadius = Math.clamp(u.childTraceRadius, 1, 8);
		u.childTraceDays = Math.clamp(u.childTraceDays, 0, 7);
		u.lostBellDays = Math.clamp(u.lostBellDays, 1, 100);
		u.boycottAfter = Math.clamp(u.boycottAfter, 1, 10);
		u.boycottDays = Math.clamp(u.boycottDays, 0, 30);
		u.fairWorkHours = Math.clamp(u.fairWorkHours, 1, 24);
		u.petitionDays = Math.clamp(u.petitionDays, 1, 14);
		u.thanksChance = Math.clamp(u.thanksChance, 0, 100);
		u.thanksMinTrades = Math.clamp(u.thanksMinTrades, 1, 1000);
		u.thanksCooldownDays = Math.clamp(u.thanksCooldownDays, 1, 60);
		u.thanksGift = Math.clamp(u.thanksGift, 0, 64);
		u.jailbreakAfter = Math.clamp(u.jailbreakAfter, 1, 10);
		u.golemAfter = Math.clamp(u.golemAfter, 1, 10);
		u.tabletPrice = Math.clamp(u.tabletPrice, 1, 64);
		u.tabletSheets = Math.clamp(u.tabletSheets, 0, 32);
		u.tabletLiveSeconds = Math.clamp(u.tabletLiveSeconds, 0, 60);
		u.tabletGlowLight = Math.clamp(u.tabletGlowLight, 1, 15);
		u.tabletLampLight = Math.clamp(u.tabletLampLight, 1, 15);
		u.tabletLampMinutes = Math.clamp(u.tabletLampMinutes, 1, 600);
		u.tabletLampDust = Math.clamp(u.tabletLampDust, 1, 64);
		u.tabletClipSheets = Math.clamp(u.tabletClipSheets, 0, 32);
		u.tabletLinkRange = Math.clamp(u.tabletLinkRange, 0, 100000);

		if (this.orders == null) {
			this.orders = new Orders();
		}

		this.orders.breakMinutes = clamp(this.orders.breakMinutes, 0.0, 30.0);
		this.orders.workDays = clamp(this.orders.workDays, 0.1, 30.0);
		this.orders.keepDays = Math.clamp(this.orders.keepDays, 1, 365);
		this.orders.cancelAfterDays = Math.clamp(this.orders.cancelAfterDays, 1, 30);
		// Half now and half later, a stack at most each time.
		this.orders.price = Math.clamp(this.orders.price, 2, 128);

		if (this.blueprints == null) {
			this.blueprints = new Blueprints();
		}

		this.blueprints.maxSize = Math.clamp(this.blueprints.maxSize, 8, 64);
		if (this.blueprints.buildNow == null) {
			this.blueprints.buildNow = InstantBuild.OPERATORS;
		}

		if (this.rallies.jailbreakMode == null) {
			this.rallies.jailbreakMode = JailbreakMode.ESCAPE;
		}

		if (BlueprintSelection.color(this.blueprints.selectionColor, 0) == 0) {
			this.blueprints.selectionColor = "#55FF55";
		}

		if (BlueprintSelection.color(this.blueprints.selectionTooBigColor, 0) == 0) {
			this.blueprints.selectionTooBigColor = "#FF5555";
		}

		if (this.blueprints.markerBlocks == null) {
			this.blueprints.markerBlocks = new ArrayList<>(List.of("minecraft:lime_concrete"));
		}

		if (this.effects == null) {
			this.effects = new Effects();
		}

		if (this.messages == null) {
			this.messages = new Messages();
		}

		if (this.client == null) {
			this.client = new Client();
		}

		if (this.messages != null && this.messages.speechStyle == null) {
			this.messages.speechStyle = SpeechVoice.IMMERSIVE;
		}

		if (this.client.speech == null) {
			this.client.speech = SpeechMode.BUBBLES;
		}

		if (this.client.voice == null) {
			this.client.voice = SpeechVoice.IMMERSIVE;
		}

		Experience e = this.experience;
		e.tier1 = clamp(e.tier1, 0.0, 16.0);
		e.tier2 = clamp(e.tier2, 0.0, 16.0);
		e.tier3 = clamp(e.tier3, 0.0, 16.0);

		Pricing p = this.pricing;
		if (p.combineMode == null) {
			p.combineMode = CombineMode.MAX;
		}

		if (p.inVehicleBehavior == null) {
			p.inVehicleBehavior = VehicleBehavior.REFUSE;
		}

		if (p.multipliers == null) {
			p.multipliers = new Multipliers();
		}

		if (p.tierBonus == null) {
			p.tierBonus = new TierBonus();
		}

		p.multiplyCap = clamp(p.multiplyCap, 1.0, 64.0);
		p.minMultiplier = clamp(p.minMultiplier, 0.01, 1.0);
		p.maxMultiplier = clamp(p.maxMultiplier, 1.0, 64.0);
		p.priceFloor = clamp(p.priceFloor, 0.0, 1.0);
		p.priceFloorMistreated = clamp(p.priceFloorMistreated, 0.0, 1.0);
		p.repeatCureDays = Math.max(0, p.repeatCureDays);
		p.repeatCureMarkup = clamp(p.repeatCureMarkup, 0.0, 1.0);
		p.repeatCureGratitude = Math.clamp(p.repeatCureGratitude, 0, 200);
		Multipliers m = p.multipliers;
		m.inVehicle = clamp(m.inVehicle, 0.01, 64.0);
		m.confined = clamp(m.confined, 0.01, 64.0);
		m.noShop = clamp(m.noShop, 0.01, 64.0);
		m.offHours = clamp(m.offHours, 0.01, 64.0);
		m.away = clamp(m.away, 0.01, 64.0);
		TierBonus t = p.tierBonus;
		t.tier1 = clamp(t.tier1, 0.01, 64.0);
		t.tier2 = clamp(t.tier2, 0.01, 64.0);
		t.tier3 = clamp(t.tier3, 0.01, 64.0);

		Detection d = this.detection;
		d.atShopRadius = clamp(d.atShopRadius, 1.0, 32.0);
		d.minFreeArea = Math.clamp(d.minFreeArea, 1, 64);
		d.floodFillLimit = Math.clamp(d.floodFillLimit, d.minFreeArea, 512);
		d.cacheTtlSeconds = Math.clamp(d.cacheTtlSeconds, 0, 3600);
	}

	private static double clamp(double value, double min, double max) {
		return Double.isFinite(value) ? Math.clamp(value, min, max) : min;
	}
}
