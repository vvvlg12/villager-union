package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.mojang.blaze3d.platform.InputConstants;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.client.TradeStatusBadge;
import com.vvvlg.fairtrade.client.compat.JadeVillagerTooltip;
import com.vvvlg.fairtrade.client.laws.LawsScreen;
import com.vvvlg.fairtrade.trust.VillageTrust;
import com.vvvlg.fairtrade.compat.JadeVillagerData;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.core.TraderState;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.inspect.InspectService;
import com.vvvlg.fairtrade.laws.BellMemory;
import com.vvvlg.fairtrade.laws.CrackedBell;
import com.vvvlg.fairtrade.laws.FatigueState;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.PersonalSchedule;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.market.MarketBoard;
import com.vvvlg.fairtrade.market.MarketListing;
import com.vvvlg.fairtrade.network.TraderStatusPayload;
import com.vvvlg.fairtrade.trader.FairTradeMerchant;
import com.vvvlg.fairtrade.trader.TradeSession;
import com.vvvlg.fairtrade.trader.TraderInspector;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.UnionMath;
import com.vvvlg.fairtrade.union.UnionState;

import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import snownee.jade.api.EntityAccessor;
import snownee.jade.api.ITooltip;

/**
 * Village laws in a real client: the bell screen opened by a real sneak + right-click, saving claims the bell,
 * villagers work by the new hours at night, a work schedule overrides the village laws for one villager, and
 * fatigue raises prices, mixes up offers, makes a villager collapse and lose its job, and (when allowed) kills it.
 */
public class LawsTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 0);
	private static final BlockPos BELL = CENTER.offset(0, 0, 3);
	private static final BlockPos LECTERN = CENTER.offset(-4, 0, 0);
	private static final BlockPos SMITHING_TABLE = CENTER.offset(4, 0, 0);
	private static final BlockPos BED_FOOT = CENTER.offset(-6, 0, 4);
	private static final BlockPos BREWING_STAND = CENTER.offset(6, 0, -4);
	private static final BlockPos SECOND_BELL = CENTER.offset(14, 0, 14);
	/** Works from sunrise to 2:00 and sleeps four hours. */
	private static final WorkSchedule HARSH = new WorkSchedule(6, 6, 2, 2);
	/** Personal schedule: short day shift. */
	private static final WorkSchedule SHORT = new WorkSchedule(6, 9, 14, 18);
	/** 19:00, when vanilla villagers are asleep. */
	private static final String EVENING = "time set 13000";

	private UUID librarianId;
	private UUID toolsmithId;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 24, false);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				level.setBlockAndUpdate(LECTERN, Blocks.LECTERN.defaultBlockState());
				level.setBlockAndUpdate(SMITHING_TABLE, Blocks.SMITHING_TABLE.defaultBlockState());
			});
			server.runCommand("gamemode survival @a");
			server.runCommand("tp @a 0.5 200 -0.5 0 30");
			context.waitTicks(20);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Villager librarian = Arena.spawnVillager(level, -2.5, 200, 0.5, VillagerProfession.LIBRARIAN, LECTERN, PoiTypes.LIBRARIAN, false);
				Villager toolsmith = Arena.spawnVillager(level, 2.5, 200, 0.5, VillagerProfession.TOOLSMITH, SMITHING_TABLE, PoiTypes.TOOLSMITH, false);
				for (Villager villager : new Villager[] {librarian, toolsmith}) {
					villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
				}

				this.librarianId = librarian.getUUID();
				this.toolsmithId = toolsmith.getUUID();
			});

			if (Arena.runs("vanillaEvening")) {
				this.vanillaEvening(context, server);
			}
			if (Arena.runs("bellScreen")) {
				this.bellScreen(context, server);
			}
			if (Arena.runs("workAtNight")) {
				this.workAtNight(context, server);
			}
			if (Arena.runs("panicBeatsLaw")) {
				this.panicBeatsLaw(context, server);
			}
			if (Arena.runs("personalSchedule")) {
				this.personalSchedule(context, server);
			}
			if (Arena.runs("tired")) {
				this.tired(context, server);
			}
			if (Arena.runs("jadeTooltip")) {
				this.jadeTooltip(context, server);
			}
			if (Arena.runs("exhausted")) {
				this.exhausted(context, server);
			}
			if (Arena.runs("collapse")) {
				this.collapse(context, server);
			}
			if (Arena.runs("death")) {
				this.death(context, server);
			}
			if (Arena.runs("explosions")) {
				this.explosions(context, server);
			}
			if (Arena.runs("bellMoves")) {
				this.bellMoves(context, server);
			}
		}
	}

	/**
	 * Without laws nothing changes: at 19:00 the schedule says rest, and nobody gets tired, not even at work with
	 * the clock stopped (advance_time is off here) or over a skipped workday.
	 */
	private void vanillaEvening(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("time set 3000");
		this.waitFor(context, server, 100, s -> this.librarian(s).getBrain().isActive(Activity.WORK), "the librarian does not work at 9:00");
		server.runOnServer(s -> Laws.setFatigue(this.librarian(s), FatigueState.of(30.0)));
		context.waitTicks(200);
		server.runCommand("time add 5000");
		context.waitTicks(40);
		server.runOnServer(s -> require(Laws.fatigue(this.librarian(s)).value() < 30.0,
			"fatigue grew at work without a law: " + Laws.fatigue(this.librarian(s))));
		server.runOnServer(s -> Laws.setFatigue(this.librarian(s), FatigueState.RESTED));

		server.runCommand(EVENING);
		this.waitFor(context, server, 100, s -> this.librarian(s).getBrain().isActive(Activity.REST), "the librarian does not rest at 19:00 without laws");
		server.runOnServer(s -> require(Laws.governing(this.librarian(s), s.overworld()).source() == Laws.Source.DEFAULT, "laws apply without a law"));
	}

	/** A real sneak + right-click on the bell opens the laws; saving them claims the bell. */
	private void bellScreen(ClientGameTestContext context, TestServerContext server) {
		// Villagers standing still out of the line of sight (gathered at the bell, one may stand right in front of it).
		server.runOnServer(s -> {
			this.librarian(s).setNoAi(true);
			this.toolsmith(s).setNoAi(true);
			this.librarian(s).snapTo(-2.5, 200, 0.5);
			this.toolsmith(s).snapTo(2.5, 200, 0.5);
			// A village's bell goes to a player it knows: in single player an acquaintance (ownership.solo EASY).
			require(VillageTrust.deed(s.overworld(), BELL, player(s), 15.0) != null, "no standing at the bell");
		});
		context.getInput().lookAt(BELL);
		context.waitTicks(2);
		context.getInput().holdKey(options -> options.keyShift);
		context.waitTicks(2);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		context.getInput().releaseKey(options -> options.keyShift);
		require(context.computeOnClient(mc -> mc.gui.screen() instanceof LawsScreen), "sneak + right-click on the bell did not open the laws");
		this.paintWithTheMouse(context);
		context.runOnClient(mc -> ((LawsScreen) mc.gui.screen()).setSchedule(HARSH));
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_laws_bell");
		context.runOnClient(mc -> ((LawsScreen) mc.gui.screen()).save());
		context.waitTicks(10);
		server.runOnServer(s -> {
			this.librarian(s).setNoAi(false);
			this.toolsmith(s).setNoAi(false);
			VillageLaws laws = Laws.villageLaws(s.overworld(), BELL);
			require(laws != null && laws.schedule().equals(HARSH), "the bell laws were not saved: " + laws);
			require(laws.isOwner(player(s).getUUID()), "saving did not make the player the bell's owner");
			AdvancementsTest.require(player(s), FairTradeAdvancements.BELL_LAW);
		});
	}

	/** Under the harsh law the villagers work at 19:00, and the shop counts as open. */
	private void workAtNight(ClientGameTestContext context, TestServerContext server) {
		this.waitFor(context, server, 200, s -> this.librarian(s).getBrain().isActive(Activity.WORK), "the librarian does not work at 19:00 under the law");
		server.runOnServer(s -> {
			Villager librarian = this.librarian(s);
			require(Laws.governing(librarian, s.overworld()).source() == Laws.Source.VILLAGE, "the village law does not govern the librarian");
			require(TraderInspector.inspect(librarian, s.overworld(), ConfigManager.get(), true).facts().workHours(), "19:00 is not work hours under the law");
		});
		System.out.println("[fairtrade] laws: villagers work at 19:00 under the bell's law");
	}

	/** A work schedule gives the toolsmith a short day of its own: it rests at 19:00 while the librarian works. */
	private void personalSchedule(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("give @a fairtrade:work_schedule");
		context.waitTicks(5);
		// A real right-click from the north, 2.5 blocks away; the villager stands still at a block center meanwhile.
		server.runOnServer(s -> {
			Villager toolsmith = this.toolsmith(s);
			toolsmith.setNoAi(true);
			toolsmith.snapTo(2.5, 200, 0.5);
		});
		server.runCommand("tp @a 2.5 200 -2.0");
		context.waitTicks(5);
		context.getInput().lookAt(new BlockPos(2, 201, 0));
		context.waitTicks(2);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		require(context.computeOnClient(mc -> mc.gui.screen() instanceof LawsScreen screen && screen.schedule().equals(HARSH)),
			"the work schedule did not open the villager's laws with the village schedule");
		context.runOnClient(mc -> ((LawsScreen) mc.gui.screen()).setSchedule(SHORT));
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_laws_villager");
		context.runOnClient(mc -> ((LawsScreen) mc.gui.screen()).save());
		context.waitTicks(10);
		server.runOnServer(s -> {
			Villager toolsmith = this.toolsmith(s);
			toolsmith.setNoAi(false);
			PersonalSchedule personal = Laws.PERSONAL_SCHEDULE.get(toolsmith);
			require(personal != null && SHORT.equals(personal.schedule()), "the personal schedule was not saved");
			require(personal.setBy().map(player(s).getUUID()::equals).orElse(false), "the schedule does not remember who set it");
			require(Laws.governing(toolsmith, s.overworld()).source() == Laws.Source.PERSONAL, "the personal schedule does not govern");
		});
		this.waitFor(context, server, 200, s -> this.toolsmith(s).getBrain().isActive(Activity.REST), "the toolsmith does not rest at 19:00 on its own schedule");
		server.runOnServer(s -> require(this.librarian(s).getBrain().isActive(Activity.WORK), "the librarian stopped working"));
		// A night slept through under a law counts as rest (the toolsmith has no bed: 11 h awake rest, -22).
		server.runOnServer(s -> Laws.setFatigue(this.toolsmith(s), FatigueState.of(50.0)));
		context.waitTicks(40);
		server.runCommand("time add 11000");
		context.waitTicks(40);
		double afterNight = server.computeOnServer(s -> Laws.fatigue(this.toolsmith(s)).value());
		require(afterNight < 30.0, "a skipped night did not count as rest: fatigue " + afterNight);
		server.runCommand(EVENING);
		server.runOnServer(s -> Laws.setFatigue(this.toolsmith(s), FatigueState.RESTED));
		this.waitFor(context, server, 200, s -> this.librarian(s).getBrain().isActive(Activity.WORK), "the librarian does not work at 19:00 again");
	}

	/** Tired: prices up by tired_price, shown on the badge. */
	private void tired(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> Laws.setFatigue(this.librarian(s), FatigueState.of(50.0)));
		TradeSession session = this.openTrade(context, server);
		require(session.fatigue() == FatigueMath.Level.TIRED, "fatigue 50 is not tired: " + session.fatigue());
		// The harsh law works till 2:00: a night shift on top.
		double night = ConfigManager.get().calendar.nightShiftPrice;
		require(Math.abs(session.wellbeingMultiplier() - ConfigManager.get().laws.tiredPrice * night) < 1.0E-9, "tired price multiplier " + session.wellbeingMultiplier());
		TraderStatusPayload badge = context.computeOnClient(mc -> TradeStatusBadge.current());
		require(badge != null && badge.fatigueLevel() == FatigueMath.Level.TIRED, "the badge does not show the fatigue");
		context.takeScreenshot("fairtrade_laws_tired");
		this.closeTrade(context, server);

		// /fairtrade inspect and the ledger tell the schedule and the fatigue.
		List<String> report = server.computeOnServer(s -> InspectService.inspectEntity(this.librarian(s)).lines().stream().map(Component::getString).toList());
		require(report.stream().anyMatch(line -> line.contains("6-2 (20")), "the inspect report does not show the village schedule: " + report);
		require(report.stream().anyMatch(line -> line.contains("50/100") && line.contains("+20%")), "the inspect report does not show the fatigue: " + report);

		// All causes together stay within max_multiplier.
		FairTradeConfig.Pricing pricing = ConfigManager.get().pricing;
		double max = pricing.maxMultiplier;
		pricing.maxMultiplier = 1.1;
		try {
			TradeSession capped = this.openTrade(context, server);
			require(Math.abs(capped.multiplier() - 1.1) < 1.0E-9, "the price went over max_multiplier: " + capped.multiplier());
			this.closeTrade(context, server);
		} finally {
			pricing.maxMultiplier = max;
		}

		// With fatigue switched off the laws still set the hours, but nobody tires.
		FairTradeConfig.Laws laws = ConfigManager.get().laws;
		laws.fatigueEnabled = false;
		try {
			server.runOnServer(s -> require(Laws.level(this.librarian(s)) == FatigueMath.Level.RESTED, "fatigue counts with fatigue switched off"));
			TradeSession session2 = this.openTrade(context, server);
			require(session2.fatigue() == FatigueMath.Level.RESTED && Math.abs(session2.wellbeingMultiplier() - ConfigManager.get().calendar.nightShiftPrice) < 1.0E-9,
				"a tired price with fatigue off: " + session2.wellbeingMultiplier());
			this.closeTrade(context, server);
			server.runOnServer(s -> require(this.librarian(s).getBrain().isActive(Activity.WORK), "the law's hours stopped with fatigue off"));
		} finally {
			laws.fatigueEnabled = true;
		}
	}

	/** Exhausted: offers mixed up (sold out) for the trade and put back afterwards. */
	private void exhausted(ClientGameTestContext context, TestServerContext server) {
		FairTradeConfig.Laws laws = ConfigManager.get().laws;
		double chance = laws.confusedOfferChance;
		laws.confusedOfferChance = 1.0;
		int[] usesBefore = server.computeOnServer(s -> {
			Villager librarian = this.librarian(s);
			Laws.setFatigue(librarian, FatigueState.of(80.0));
			return librarian.getOffers().stream().mapToInt(MerchantOffer::getUses).toArray();
		});
		TradeSession session = this.openTrade(context, server);
		require(session.fatigue() == FatigueMath.Level.EXHAUSTED, "fatigue 80 is not exhausted");
		require(session.confused().size() == usesBefore.length, "not every offer was mixed up: " + session.confused().size());
		server.runOnServer(s -> require(this.librarian(s).getOffers().stream().allMatch(MerchantOffer::isOutOfStock), "mixed-up offers are not sold out"));
		// At its lectern it works, and sold-out offers make it want to restock: not until the trade is over.
		server.runOnServer(s -> require(!this.librarian(s).shouldRestock(s.overworld()), "an exhausted villager would restock mid-trade"));
		context.waitTicks(40);
		server.runOnServer(s -> require(this.librarian(s).getOffers().stream().allMatch(MerchantOffer::isOutOfStock), "mixed-up offers came back mid-trade"));
		context.takeScreenshot("fairtrade_laws_exhausted");
		this.closeTrade(context, server);
		server.runOnServer(s -> {
			int[] usesAfter = this.librarian(s).getOffers().stream().mapToInt(MerchantOffer::getUses).toArray();
			require(Arrays.equals(usesBefore, usesAfter), "mixed-up offers were not put back");
			require(!Laws.CONFUSED_OFFERS.has(this.librarian(s)), "the saved list of mixed-up offers was not cleared");
		});

		// A trade that never ends properly (the server crashed after an autosave): the session is gone, the offers
		// are still sold out. The saved list puts them back within a second. Resting since the last trade may have
		// taken the librarian just under exhausted, so it is worn out again first, with room to spare.
		server.runOnServer(s -> Laws.setFatigue(this.librarian(s), FatigueState.of(90.0)));
		TradeSession crashed = this.openTrade(context, server);
		require(crashed.confused().size() == usesBefore.length, "the second trade did not mix the offers up: " + crashed.confused().size());
		server.runOnServer(s -> {
			((FairTradeMerchant) this.librarian(s)).fairtrade$setSession(null);
			player(s).closeContainer();
			require(this.librarian(s).getOffers().stream().allMatch(MerchantOffer::isOutOfStock), "the crash simulation already put the offers back");
		});
		this.waitFor(context, server, 60, s -> Arrays.equals(usesBefore, this.librarian(s).getOffers().stream().mapToInt(MerchantOffer::getUses).toArray()),
			"offers mixed up before a crash were not put back");
		laws.confusedOfferChance = chance;
	}

	/** A zombie next to a villager working late under the law: panic wins over the schedule. */
	private void panicBeatsLaw(ClientGameTestContext context, TestServerContext server) {
		UUID zombie = server.computeOnServer(s -> {
			Villager librarian = this.librarian(s);
			Zombie z = EntityTypes.ZOMBIE.create(s.overworld(), EntitySpawnReason.COMMAND);
			require(z != null, "zombie not created");
			z.setNoAi(true);
			z.snapTo(librarian.getX() + 3.0, librarian.getY(), librarian.getZ());
			s.overworld().addFreshEntity(z);
			return z.getUUID();
		});
		this.waitFor(context, server, 200, s -> this.librarian(s).getBrain().isActive(Activity.PANIC), "a zombie next to the working librarian did not make it panic");
		server.runOnServer(s -> {
			Entity z = s.overworld().getEntity(zombie);
			if (z != null) {
				z.discard();
			}
		});
		this.waitFor(context, server, 800, s -> this.librarian(s).getBrain().isActive(Activity.WORK), "the librarian did not go back to work after the panic");
		// Walk back to the lectern before the trading checks.
		server.runOnServer(s -> this.librarian(s).snapTo(-2.5, 200, 0.5));
	}

	/** Collapse: the librarian stops working, loses its lectern, refuses to trade, and the player hears about it. */
	private void collapse(ClientGameTestContext context, TestServerContext server) {
		FairTradeConfig.Laws laws = ConfigManager.get().laws;
		laws.loseJobChance = 1.0;
		laws.deathEnabled = false;
		server.runOnServer(s -> Laws.setFatigue(this.librarian(s), FatigueState.of(FatigueMath.MAX - 0.01)));
		context.waitTicks(40);
		// Time stands still in this world: fatigue only grows as in-game hours pass.
		server.runOnServer(s -> require(!Laws.fatigue(this.librarian(s)).collapsed(), "fatigue grew while the clock stood still"));
		server.runCommand("time add 1000");
		this.waitFor(context, server, 100, s -> Laws.fatigue(this.librarian(s)).collapsed(), "the librarian did not collapse at 100 fatigue");
		this.waitFor(context, server, 100, s -> this.librarian(s).getBrain().isActive(Activity.REST), "the collapsed librarian keeps working");
		// The market board shows it on sick leave rather than just off duty.
		server.runOnServer(s -> {
			MarketListing listing = MarketBoard.survey(s.overworld(), CENTER, ConfigManager.get()).listings().stream()
				.filter(l -> l.entityId() == this.librarian(s).getId()).findFirst().orElse(null);
			require(listing != null && listing.fatigueLevel() == FatigueMath.Level.COLLAPSED, "the board does not show the sick leave: " + listing);
		});
		server.runOnServer(s -> {
			Villager librarian = this.librarian(s);
			require(librarian.getBrain().getMemory(MemoryModuleType.JOB_SITE).isEmpty(), "the collapsed librarian kept its job site");
			require(Laws.level(librarian) == FatigueMath.Level.COLLAPSED, "level is not collapsed");
			librarian.mobInteract(player(s), InteractionHand.MAIN_HAND);
			require(librarian.getTradingPlayer() == null, "a collapsed villager opened a trade");
		});
		context.waitTicks(5);
		context.takeScreenshot("fairtrade_laws_collapsed");

		// Sick leave means bed, even at 9:00 when the law says work.
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			BlockState bed = Blocks.BED.pick(DyeColor.RED).defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
			level.setBlockAndUpdate(BED_FOOT, bed.setValue(BedBlock.PART, BedPart.FOOT));
			level.setBlockAndUpdate(BED_FOOT.north(), bed.setValue(BedBlock.PART, BedPart.HEAD));
			require(level.getPoiManager().take(t -> t.is(PoiTypes.HOME), (t, p) -> p.equals(BED_FOOT.north()), BED_FOOT.north(), 1).isPresent(), "could not claim the bed");
			this.librarian(s).getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), BED_FOOT.north()));
		});
		server.runCommand("time set 3000");
		this.waitFor(context, server, 600, s -> this.librarian(s).isSleeping(), "the librarian on sick leave did not go to bed in the morning");
		server.runCommand("tp @a -5.5 200 0.5 0 40");
		context.waitTicks(10);
		context.takeScreenshot("fairtrade_laws_sick_leave");

		// A cleric with a shop nearby makes sick leave pass twice as fast (0.1 h of real time counts 0.2 h).
		server.runOnServer(s -> {
			s.overworld().setBlockAndUpdate(BREWING_STAND, Blocks.BREWING_STAND.defaultBlockState());
			Arena.spawnVillager(s.overworld(), BREWING_STAND.getX() + 0.5, 200, BREWING_STAND.getZ() + 1.5, VillagerProfession.CLERIC, BREWING_STAND, PoiTypes.CLERIC, true)
				.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(s.overworld().dimension(), BELL));
			require(Laws.hasCleric(this.librarian(s), s.overworld(), laws), "the cleric at its brewing stand does not count");
			Laws.setFatigue(this.librarian(s), new FatigueState(FatigueMath.MAX, true, 10.0));
		});
		context.waitTicks(100);
		double left = server.computeOnServer(s -> Laws.fatigue(this.librarian(s)).sickHoursLeft());
		require(left < 9.85 && left > 9.0, "with a cleric sick leave did not pass twice as fast: " + left + " h left");

		// Back from sick leave: the rest of the leave runs out, fatigue drops to recovered_at.
		server.runOnServer(s -> Laws.setFatigue(this.librarian(s), new FatigueState(FatigueMath.MAX, true, 0.01)));
		this.waitFor(context, server, 100, s -> !Laws.fatigue(this.librarian(s)).collapsed(), "the librarian never came back from sick leave");
		server.runOnServer(s -> require(Laws.fatigue(this.librarian(s)).value() <= laws.recoveredAt, "back from sick leave but still exhausted"));
		server.runCommand(EVENING);
		laws.loseJobChance = 0.5;
	}

	/** Owned bells survive explosions by default; with the setting off, or unowned, they don't. */
	private void explosions(ClientGameTestContext context, TestServerContext server) {
		FairTradeConfig.Laws laws = ConfigManager.get().laws;
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			level.setBlockAndUpdate(SECOND_BELL, Blocks.BELL.defaultBlockState());
			Laws.setVillageLaws(level, SECOND_BELL, new VillageLaws(WorkSchedule.VANILLA, Optional.of(player(s).getUUID()), "Player0"));
		});
		this.blowUp(context, server);
		server.runOnServer(s -> {
			require(s.overworld().getBlockState(SECOND_BELL).is(Blocks.BELL), "an explosion destroyed an owned bell");
			require(!s.overworld().getBlockState(SECOND_BELL.east(2)).is(Blocks.STONE), "the explosion did not happen");
			require(!s.overworld().getBlockState(SECOND_BELL.below()).isAir(), "the explosion took the block the owned bell stands on");
		});

		laws.explosionProofOwnedBells = false;
		try {
			this.blowUp(context, server);
			server.runOnServer(s -> require(!s.overworld().getBlockState(SECOND_BELL).is(Blocks.BELL), "with the setting off an owned bell survived"));
		} finally {
			laws.explosionProofOwnedBells = true;
		}
	}

	/**
	 * 0.4.2: the village goes with its bell. Broken, the bell drops as a bell that remembers the laws and their owner;
	 * put down elsewhere, the new bell has them, and the villagers of the old one take it as theirs (the toolsmith: the librarian died above) (they used to keep
	 * remembering the empty spot). Last: the main bell is gone after it.
	 */
	private void bellMoves(ClientGameTestContext context, TestServerContext server) {
		BlockPos moved = CENTER.offset(0, 0, -8);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			this.toolsmith(s).setNoAi(false);
			Laws.setVillageLaws(level, BELL, new VillageLaws(HARSH, Optional.of(player(s).getUUID()), "Player0"));
			// And a grievance: it stays with the villagers, not with the bell item, and comes to the next bell with them.
			long today = LeisureMath.day(level.getOverworldClockTime());
			// Earlier parts (the collapse) may have left some already.
			int before = Union.at(level, BELL).grievance(player(s).getUUID()).points();
			Union.STATE.set(level.getBlockEntity(BELL), UnionMath.offend(Union.at(level, BELL), player(s).getUUID(), "Player0",
				UnionState.Reason.PRISONERS, 7, today));
			int points = Union.at(level, BELL).grievance(player(s).getUUID()).points();
			require(points == before + 7, "the grievance wasn't set: " + before + " -> " + points);
		});
		// The toolsmith, moving again, notes its bell (every five seconds).
		context.waitTicks(110);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			level.destroyBlock(BELL, true);
			List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(BELL).inflate(2), item -> item.getItem().is(Items.BELL));
			require(drops.size() == 1, "the broken bell dropped " + drops.size() + " bells");
			ItemStack bell = drops.getFirst().getItem().copy();
			drops.getFirst().discard();
			CustomData data = bell.get(DataComponents.CUSTOM_DATA);
			require(data != null && data.copyTag().contains("fairtrade_village"), "the bell item doesn't remember its village: " + data);

			level.setBlockAndUpdate(moved, Blocks.BELL.defaultBlockState());
			BellMemory.placed(level, level.getBlockEntity(moved), bell);
			VillageLaws laws = Laws.villageLaws(level, moved);
			require(laws != null && laws.isOwner(player(s).getUUID()) && laws.schedule().equals(HARSH),
				"the bell put down again doesn't have the village's laws: " + laws);
			// The village's old bell comes out cracked, as an item and put up again.
			require(FairTrade.id("cracked_bell").equals(bell.get(DataComponents.ITEM_MODEL)), "the bell item doesn't look cracked: "
				+ bell.get(DataComponents.ITEM_MODEL));
			require(!ItemStack.isSameItemSameComponents(bell, new ItemStack(Items.BELL)), "the cracked bell would stack with a plain one");
			require(CrackedBell.is(level.getBlockEntity(moved)), "the bell put down again isn't cracked");
		});
		// By day, for the screenshot.
		server.runCommand("time set 6000");
		server.runCommand(String.format(Locale.ROOT, "tp @a %d.5 %d %d.5", moved.getX(), moved.getY(), moved.getZ() - 3));
		context.waitTicks(10);
		context.getInput().lookAt(moved);
		context.waitTicks(10);
		require(context.computeOnClient(mc -> mc.level != null && CrackedBell.is(mc.level.getBlockEntity(moved))), "the client doesn't know the bell is cracked");
		context.takeScreenshot("fairtrade_cracked_bell");
		this.waitFor(context, server, 20 * 10, s -> moved.equals(Laws.bellOf(this.toolsmith(s), s.overworld())),
			"the toolsmith didn't take the moved bell as its village's");
		this.waitFor(context, server, 20 * 10, s -> Union.at(s.overworld(), moved).grievance(player(s).getUUID()).points() > 0,
			"the grievance didn't come to the new bell with the villagers");
	}

	/** Primed TNT right next to the second bell, with a stone block two blocks away as a witness. */
	private void blowUp(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			level.setBlockAndUpdate(SECOND_BELL.east(2), Blocks.STONE.defaultBlockState());
			PrimedTnt tnt = new PrimedTnt(level, SECOND_BELL.getX() + 0.5, SECOND_BELL.getY(), SECOND_BELL.getZ() + 1.5, null);
			tnt.setFuse(1);
			level.addFreshEntity(tnt);
		});
		context.waitTicks(10);
	}

	/** Jade's tooltip over the librarian: state, tier and price come from the server. */
	private void jadeTooltip(ClientGameTestContext context, TestServerContext server) {
		BlockPos head = server.computeOnServer(s -> {
			Villager librarian = this.librarian(s);
			librarian.setNoAi(true);
			// Working at night it may have strolled off; the tooltip is checked at the lectern.
			librarian.snapTo(-2.5, 200, 0.5);
			return BlockPos.containing(librarian.getX(), librarian.getEyeY(), librarian.getZ());
		});
		server.runCommand(String.format(Locale.ROOT, "tp @a %d.5 200 %d.5", head.getX(), head.getZ() - 2));
		context.waitTicks(5);
		context.getInput().lookAt(head);
		context.waitTicks(20);
		System.out.println("[fairtrade] jade: crosshair on " + context.computeOnClient(mc -> mc.hitResult instanceof EntityHitResult hit
			? hit.getEntity().toString() : String.valueOf(mc.hitResult != null ? mc.hitResult.getType() : null)));
		context.takeScreenshot("fairtrade_jade_tooltip");

		// The plugin itself, without depending on the overlay: server data, then the lines the client makes of it.
		CompoundTag data = server.computeOnServer(s -> {
			CompoundTag tag = new CompoundTag();
			JadeVillagerData.INSTANCE.appendServerData(tag, accessor(this.librarian(s), tag));
			return tag;
		});
		require(data.getStringOr(JadeVillagerData.STATE, "").equals(TraderState.AT_SHOP.key()), "Jade data has no state: " + data);
		require(data.getStringOr(JadeVillagerData.FATIGUE, "").equals(FatigueMath.Level.TIRED.key()), "Jade data has no fatigue: " + data);
		List<String> lines = context.computeOnClient(mc -> {
			List<String> added = new ArrayList<>();
			ITooltip tooltip = (ITooltip) Proxy.newProxyInstance(ITooltip.class.getClassLoader(), new Class<?>[] {ITooltip.class}, (proxy, method, args) -> {
				if (method.getName().equals("add") && args != null && args.length == 1 && args[0] instanceof Component line) {
					added.add(line.getString());
				}

				return method.getReturnType() == boolean.class ? false : method.getReturnType() == int.class ? 0 : null;
			});
			JadeVillagerTooltip.INSTANCE.appendTooltip(tooltip, accessor(null, data), null);
			return added;
		});
		System.out.println("[fairtrade] jade: tooltip lines " + lines);
		// The librarian may be its village's elder: that line is ElderTest's.
		lines.remove(Component.translatable("fairtrade.jade.elder").getString());
		// Tired (+20%) on a night shift (+10%): +32% in all.
		require(lines.size() == 3 && lines.get(0).contains("+32%") && lines.get(1).equals(Component.translatable("fairtrade.state.night_shift").getString())
			&& lines.get(2).equals(Component.translatable("fairtrade.fatigue.tired").getString()),
			"unexpected Jade lines: " + lines);
		server.runOnServer(s -> this.librarian(s).setNoAi(false));
	}

	/** A stand-in for Jade's accessor: just the entity and the server data. */
	private static EntityAccessor accessor(Villager villager, CompoundTag data) {
		return (EntityAccessor) Proxy.newProxyInstance(EntityAccessor.class.getClassLoader(), new Class<?>[] {EntityAccessor.class}, (proxy, method, args) ->
			switch (method.getName()) {
				case "getEntity", "getRawEntity", "getTarget" -> villager;
				case "getServerData" -> data;
				default -> method.getReturnType() == boolean.class ? false : null;
			});
	}

	/** With death enabled and certain, a collapsing villager dies. The librarian: jobless, it stays awake and tires. */
	private void death(ClientGameTestContext context, TestServerContext server) {
		FairTradeConfig.Laws laws = ConfigManager.get().laws;
		laws.deathEnabled = true;
		laws.deathChance = 1.0;
		// An iron golem watches: a death from exhaustion is nobody's fault, it must not turn on the player.
		UUID golem = server.computeOnServer(s -> {
			Villager librarian = this.librarian(s);
			IronGolem g = EntityTypes.IRON_GOLEM.create(s.overworld(), EntitySpawnReason.COMMAND);
			require(g != null, "golem not created");
			g.snapTo(librarian.getX() + 2.0, librarian.getY(), librarian.getZ());
			s.overworld().addFreshEntity(g);
			Laws.setFatigue(librarian, FatigueState.of(FatigueMath.MAX - 0.01));
			return g.getUUID();
		});
		context.waitTicks(40);
		server.runCommand("time add 1000");
		this.waitFor(context, server, 100, s -> !(s.overworld().getEntity(this.librarianId) instanceof Villager v) || !v.isAlive(),
			"the librarian did not die with death enabled");
		context.waitTicks(40);
		server.runOnServer(s -> {
			IronGolem g = (IronGolem) s.overworld().getEntity(golem);
			require(g != null && g.getTarget() == null, "the iron golem went after someone when the villager died of exhaustion");
			g.discard();
		});
		context.takeScreenshot("fairtrade_laws_death");
		laws.deathEnabled = false;
		laws.deathChance = 0.25;
		System.out.println("[fairtrade] laws: collapse, lost job, recovery and death all happened");
	}

	private TradeSession openTrade(ClientGameTestContext context, TestServerContext server) {
		// Stand next to the villager: vanilla closes a trade at once when the player is out of reach.
		Vec3 at = server.computeOnServer(s -> this.librarian(s).position());
		server.runCommand(String.format(Locale.ROOT, "tp @a %.2f %.2f %.2f", at.x + 1.5, at.y, at.z));
		context.waitTicks(2);
		server.runOnServer(s -> this.librarian(s).mobInteract(player(s), InteractionHand.MAIN_HAND));
		context.waitTicks(5);
		TradeSession session = server.computeOnServer(s -> ((FairTradeMerchant) this.librarian(s)).fairtrade$getSession());
		require(session != null, "the trade did not open");
		return session;
	}

	private void closeTrade(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> player(s).closeContainer());
		context.waitTicks(5);
	}

	private void waitFor(ClientGameTestContext context, TestServerContext server, int maxTicks, Predicate<MinecraftServer> condition, String failure) {
		for (int waited = 0; waited <= maxTicks; waited += 10) {
			if (server.computeOnServer(condition::test)) {
				return;
			}

			context.waitTicks(10);
		}

		throw new AssertionError(failure);
	}

	private Villager librarian(MinecraftServer server) {
		return Arena.villager(server, this.librarianId);
	}

	private Villager toolsmith(MinecraftServer server) {
		return Arena.villager(server, this.toolsmithId);
	}

	/**
	 * The day is painted with the mouse: a click turns noon's work into free time (a lunch break), and holding the
	 * button from 13:00 to 14:00 paints both the same.
	 */
	private void paintWithTheMouse(ClientGameTestContext context) {
		WorkSchedule before = context.computeOnClient(mc -> ((LawsScreen) mc.gui.screen()).schedule());
		require(before.at(12) == WorkSchedule.Slot.WORK && before.at(13) == WorkSchedule.Slot.WORK && before.at(14) == WorkSchedule.Slot.WORK,
			"the bell's day doesn't work at noon: " + before.encode());
		this.cursorOn(context, 12);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(5);
		require(context.computeOnClient(mc -> ((LawsScreen) mc.gui.screen()).schedule().at(12)) == WorkSchedule.Slot.IDLE, "a click didn't make noon free");

		this.cursorOn(context, 13);
		context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
		this.cursorOn(context, 14);
		context.waitTicks(2);
		context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
		WorkSchedule painted = context.computeOnClient(mc -> ((LawsScreen) mc.gui.screen()).schedule());
		require(painted.at(13) == WorkSchedule.Slot.IDLE && painted.at(14) == WorkSchedule.Slot.IDLE, "dragging didn't paint 13:00 and 14:00: " + painted.encode());
		require(painted.at(15) == before.at(15), "dragging painted past the mouse: " + painted.encode());
		context.takeScreenshot("fairtrade_laws_painted");
		// Templates: the first is vanilla's day, the next the one with lunch.
		context.runOnClient(mc -> ((LawsScreen) mc.gui.screen()).nextPreset());
		require(context.computeOnClient(mc -> ((LawsScreen) mc.gui.screen()).schedule()).equals(WorkSchedule.VANILLA), "the first template is not vanilla's");
		context.runOnClient(mc -> ((LawsScreen) mc.gui.screen()).nextPreset());
		require(context.computeOnClient(mc -> ((LawsScreen) mc.gui.screen()).schedule()).equals(WorkSchedule.LUNCH), "the second template is not the lunch day");
		context.takeScreenshot("fairtrade_laws_template");
		// Ctrl+C keeps the lunch day, another template replaces it, Ctrl+V brings it back.
		context.runOnClient(mc -> ((LawsScreen) mc.gui.screen()).copyDay());
		context.runOnClient(mc -> ((LawsScreen) mc.gui.screen()).nextPreset());
		require(!context.computeOnClient(mc -> ((LawsScreen) mc.gui.screen()).schedule()).equals(WorkSchedule.LUNCH), "the next template is the lunch day again");
		context.runOnClient(mc -> ((LawsScreen) mc.gui.screen()).pasteDay());
		require(context.computeOnClient(mc -> ((LawsScreen) mc.gui.screen()).schedule()).equals(WorkSchedule.LUNCH), "Ctrl+V didn't bring the copied day back");
	}

	private void cursorOn(ClientGameTestContext context, int hour) {
		double[] cursor = context.computeOnClient(mc -> {
			int[] cell = ((LawsScreen) mc.gui.screen()).cellCenter(hour);
			double scale = (double) mc.getWindow().getScreenWidth() / mc.getWindow().getGuiScaledWidth();
			return new double[] {cell[0] * scale, cell[1] * scale};
		});
		context.getInput().setCursorPos(cursor[0], cursor[1]);
	}
}
