package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.calendar.Calendars;
import com.vvvlg.fairtrade.client.calendar.CalendarScreen;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.TraderFacts;
import com.vvvlg.fairtrade.core.VillageCalendar.DayType;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.crafting.Crafting;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.network.CalendarMarkPayload;
import com.vvvlg.fairtrade.trader.TradeController;
import com.vvvlg.fairtrade.trader.TraderInspector;

import java.util.List;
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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

/**
 * The village calendar (default settings: a market every 3 days, a day off every 7): on a market day the villagers
 * gather at the bell in their working hours and trade there, a little cheaper and without crafting; on a day off they
 * neither work nor trade; a law with night work costs more; a bell whose laws are older than the calendar, or whose
 * owner turned it off, lives by its plain schedule.
 */
public class CalendarTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 0);
	private static final BlockPos BELL = CENTER.offset(0, 0, 8);
	private static final BlockPos LECTERN = CENTER.offset(-4, 0, -6);
	/** A wall calendar on a stone block, facing north, near where the player stands. */
	private static final BlockPos CALENDAR = CENTER.offset(3, 1, -3);
	/** 9:00 on a given day: within vanilla's working hours. */
	private static final long NINE = 3000;
	private static final int WORK_DAY = 0;
	private static final int MARKET_DAY = 2;
	private static final int DAY_OFF = 6;
	/** Works from sunrise till 22:00. */
	private static final WorkSchedule LATE = new WorkSchedule(6, 6, 22, 23);

	private UUID librarianId;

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
			});
			server.runCommand("gamemode survival @a");
			server.runCommand("tp @a 0.5 200 -0.5 0 30");
			context.waitTicks(20);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Villager librarian = Arena.spawnVillager(level, -3.5, 200, -4.5, VillagerProfession.LIBRARIAN, LECTERN, PoiTypes.LIBRARIAN, false);
				librarian.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
				this.librarianId = librarian.getUUID();
				Laws.setVillageLaws(level, BELL, new VillageLaws(WorkSchedule.VANILLA, Optional.of(player(s).getUUID()), "Player0", List.of(), true));
			});

			this.workingDay(context, server);
			this.marketDay(context, server);
			this.dayOff(context, server);
			this.wallCalendar(context, server);
			this.calendarOff(context, server);
			this.nightShift(context, server);
		}
	}

	private void workingDay(ClientGameTestContext context, TestServerContext server) {
		this.setDay(server, WORK_DAY);
		this.waitFor(context, server, 200, s -> this.librarian(s).getBrain().isActive(Activity.WORK), "the librarian does not work on a working day");
		server.runOnServer(s -> {
			require(Laws.dayType(this.librarian(s), s.overworld()) == DayType.WORK, "day 0 is not a working day");
			require(TradeController.calendarMultiplier(this.librarian(s), s.overworld()) == 1.0, "a working day changes the price");
		});
	}

	/** A market day: the villager goes to the bell, trades there at market_price and makes nothing. */
	private void marketDay(ClientGameTestContext context, TestServerContext server) {
		this.setDay(server, MARKET_DAY);
		this.waitFor(context, server, 200, s -> this.librarian(s).getBrain().isActive(Activity.MEET), "the librarian does not go to the bell on a market day");
		server.runOnServer(s -> {
			Villager librarian = this.librarian(s);
			ServerLevel level = s.overworld();
			require(Laws.dayType(librarian, level) == DayType.MARKET, "day 2 is not a market day");
			require(Laws.marketHours(librarian, level), "9:00 on a market day is not market hours");
			// At the bell (whatever its walk did meanwhile).
			librarian.snapTo(1.5, 200, 6.5);
			TraderFacts facts = TraderInspector.inspect(librarian, level, ConfigManager.get(), true).facts();
			require(facts.workHours() && facts.atShop(), "at the market the librarian is not in work hours at its shop: " + facts);
			require(Laws.atMarket(librarian, level), "the librarian at the bell is not at the market");
			require(Math.abs(TradeController.calendarMultiplier(librarian, level) - ConfigManager.get().calendar.marketPrice) < 1e-9,
				"the market price does not apply at the market");
			require(!Crafting.working(librarian, level), "the librarian crafts at the market");
		});
		System.out.println("[fairtrade] calendar: market day at the bell, market price, no crafting");
	}

	/** A day off: free time instead of work, and no trading at all. */
	private void dayOff(ClientGameTestContext context, TestServerContext server) {
		this.setDay(server, DAY_OFF);
		this.waitFor(context, server, 200, s -> this.librarian(s).getBrain().isActive(Activity.IDLE), "the librarian does not have free time on a day off");
		server.runOnServer(s -> {
			Villager librarian = this.librarian(s);
			ServerLevel level = s.overworld();
			require(Laws.dayOff(librarian, level), "day 6 is not a day off");
			require(Laws.slot(librarian, level) == WorkSchedule.Slot.IDLE, "a day off still has work");
			require(TradeController.onVillagerTradeStart(librarian, player(s)), "the librarian trades on its day off");
		});
		System.out.println("[fairtrade] calendar: day off, no work, no trading");
	}

	/** The wall calendar: its screen shows the village's calendar, a click marks a day for the village. */
	private void wallCalendar(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			level.setBlockAndUpdate(CALENDAR.south(), Blocks.STONE.defaultBlockState());
			level.setBlockAndUpdate(CALENDAR, FairTradeContent.calendar().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
			Calendars.open(player(s), CALENDAR);
		});
		context.waitTicks(10);
		require(context.computeOnClient(mc -> mc.gui.screen() instanceof CalendarScreen screen && screen.data().village() && screen.data().bell()),
			"the wall calendar did not open with the village's calendar");
		context.takeScreenshot("fairtrade_calendar");
		long marked = DAY_OFF + 3;
		server.runOnServer(s -> Calendars.mark(player(s), new CalendarMarkPayload(CALENDAR, marked)));
		context.waitTicks(10);
		require(context.computeOnClient(mc -> mc.gui.screen() instanceof CalendarScreen screen && screen.data().marks().contains(marked)),
			"the marked day is not on the calendar");
		context.runOnClient(mc -> mc.gui.setScreen(null));
		System.out.println("[fairtrade] calendar: wall calendar opens and keeps a mark");
	}

	/** Laws without the calendar (older ones, or turned off): the plain schedule, whatever the day. */
	private void calendarOff(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			VillageLaws laws = Laws.villageLaws(s.overworld(), BELL);
			Laws.setVillageLaws(s.overworld(), BELL, laws.withCalendar(false));
		});
		this.waitFor(context, server, 200, s -> this.librarian(s).getBrain().isActive(Activity.WORK), "the librarian does not work on day 6 without the calendar");
		server.runOnServer(s -> require(Laws.dayType(this.librarian(s), s.overworld()) == DayType.WORK, "a bell without the calendar has days off"));
		server.runOnServer(s -> Laws.setVillageLaws(s.overworld(), BELL, new VillageLaws(WorkSchedule.VANILLA, Optional.of(player(s).getUUID()), "Player0")));
		server.runOnServer(s -> require(!Laws.villageLaws(s.overworld(), BELL).calendar(), "laws made the old way keep a calendar"));
	}

	/** Working till 22:00 is a night shift: night_shift_price on top. */
	private void nightShift(ClientGameTestContext context, TestServerContext server) {
		this.setDay(server, WORK_DAY);
		server.runOnServer(s -> {
			Villager librarian = this.librarian(s);
			ServerLevel level = s.overworld();
			require(!Laws.nightShift(librarian, level), "vanilla hours count as a night shift");
			Laws.setVillageLaws(level, BELL, Laws.villageLaws(level, BELL).withSchedule(LATE));
			require(Laws.nightShift(librarian, level), "work till 22:00 is no night shift");
			require(Math.abs(TradeController.calendarMultiplier(librarian, level) - ConfigManager.get().calendar.nightShiftPrice) < 1e-9,
				"the night shift price does not apply");
		});
		System.out.println("[fairtrade] calendar: night shift price");
	}

	private void setDay(TestServerContext server, int day) {
		server.runCommand("time set " + (day * 24000L + NINE));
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
}
