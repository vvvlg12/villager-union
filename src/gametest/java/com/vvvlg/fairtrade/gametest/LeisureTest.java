package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.client.TradeStatusBadge;
import com.vvvlg.fairtrade.compat.JadeVillagerData;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.contract.Contracts;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.inspect.InspectService;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.leisure.Leisure;
import com.vvvlg.fairtrade.leisure.LeisureState;
import com.vvvlg.fairtrade.network.TraderStatusPayload;
import com.vvvlg.fairtrade.trader.FairTradeMerchant;
import com.vvvlg.fairtrade.trader.TradeSession;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;

import snownee.jade.api.EntityAccessor;

/**
 * Leisure in a real world: a librarian whose shop has the bed right next to it, far from the bell. Days without
 * going out add up (unloaded days don't), a gloomy villager is dearer and restocks once a day (no free catch-up
 * either), going to the bell or far from shop and bed in free time puts it right, and babies, hired villagers
 * and a server with leisure off are left alone.
 */
public class LeisureTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 0);
	private static final BlockPos BELL = CENTER;
	private static final BlockPos LECTERN = CENTER.offset(24, 0, 0);
	/** The bed in the shop: the foot two blocks from the lectern. */
	private static final BlockPos BED_FOOT = CENTER.offset(24, 0, 3);
	/** 9:00, work. */
	private static final String MORNING = "time set 3000";
	/** 15:30, meeting at the bell. */
	private static final String MEETING = "time set 9500";
	/** 17:30, free time. */
	private static final String EVENING = "time set 11500";

	private UUID librarianId;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 40, false);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				level.setBlockAndUpdate(LECTERN, Blocks.LECTERN.defaultBlockState());
				BlockState bed = Blocks.BED.pick(DyeColor.RED).defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
				level.setBlockAndUpdate(BED_FOOT, bed.setValue(BedBlock.PART, BedPart.FOOT));
				level.setBlockAndUpdate(BED_FOOT.north(), bed.setValue(BedBlock.PART, BedPart.HEAD));
			});
			server.runCommand("gamemode survival @a");
			server.runCommand("tp @a 22.5 200 -2.5");
			context.waitTicks(20);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Villager librarian = Arena.spawnVillager(level, 24.5, 200, -0.5, VillagerProfession.LIBRARIAN, LECTERN, PoiTypes.LIBRARIAN, false);
				librarian.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
				require(level.getPoiManager().take(t -> t.is(PoiTypes.HOME), (t, p) -> p.equals(BED_FOOT.north()), BED_FOOT.north(), 1).isPresent(),
					"could not claim the bed");
				librarian.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), BED_FOOT.north()));
				this.librarianId = librarian.getUUID();
			});

			this.countsDays(context, server);
			this.gloomyTrade(context, server);
			this.restock(context, server);
			this.goingOut(context, server);
			this.switchedOff(context, server);
			this.exempt(context, server);
		}
	}

	/** A day spent indoors adds one; a day it was hardly loaded in doesn't, and neither do days it was unloaded. */
	private void countsDays(ClientGameTestContext context, TestServerContext server) {
		server.runCommand(MORNING);
		server.runOnServer(s -> Leisure.STATE.set(this.librarian(s),
			new LeisureState(2, this.today(s) - 1, LeisureMath.MIN_AWAKE_TICKS, false)));
		context.waitTicks(40);
		server.runOnServer(s -> {
			require(Leisure.days(this.librarian(s)) == 3, "a day indoors did not count: " + Leisure.STATE.get(this.librarian(s)));
			require(Leisure.mood(this.librarian(s)) == LeisureMath.Mood.GLOOMY, "three days indoors is not gloomy");
		});

		// Five days unloaded after a day it was hardly around for: nothing.
		server.runOnServer(s -> Leisure.STATE.set(this.librarian(s), new LeisureState(1, this.today(s) - 5, 100, false)));
		context.waitTicks(40);
		server.runOnServer(s -> require(Leisure.days(this.librarian(s)) == 1, "unloaded days counted: " + Leisure.STATE.get(this.librarian(s))));
		// The last day it was seen counts once, however long ago.
		server.runOnServer(s -> Leisure.STATE.set(this.librarian(s), new LeisureState(1, this.today(s) - 5, 5000, false)));
		context.waitTicks(40);
		server.runOnServer(s -> {
			require(Leisure.days(this.librarian(s)) == 2, "the last day seen did not count once: " + Leisure.STATE.get(this.librarian(s)));
			require(Leisure.mood(this.librarian(s)) == LeisureMath.Mood.BORED, "two days indoors is not bored");
		});
		System.out.println("[fairtrade] leisure: days indoors add up, unloaded days don't");
	}

	/** Gloomy: +25% on top of everything, told on the badge, in the ledger and in Jade. */
	private void gloomyTrade(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> Leisure.setDays(this.librarian(s), s.overworld(), 3));
		Vec3 at = server.computeOnServer(s -> this.librarian(s).position());
		server.runCommand(String.format(Locale.ROOT, "tp @a %.2f %.2f %.2f", at.x + 1.5, at.y, at.z));
		context.waitTicks(2);
		server.runOnServer(s -> this.librarian(s).mobInteract(player(s), InteractionHand.MAIN_HAND));
		context.waitTicks(5);
		TradeSession session = server.computeOnServer(s -> ((FairTradeMerchant) this.librarian(s)).fairtrade$getSession());
		require(session != null, "the trade did not open");
		require(session.mood() == LeisureMath.Mood.GLOOMY, "the trade does not know the villager is gloomy: " + session.mood());
		require(Math.abs(session.wellbeingMultiplier() - ConfigManager.get().leisure.gloomyPrice) < 1.0E-9, "gloomy price multiplier " + session.wellbeingMultiplier());
		TraderStatusPayload badge = context.computeOnClient(mc -> TradeStatusBadge.current());
		require(badge != null && badge.moodLevel() == LeisureMath.Mood.GLOOMY, "the badge does not show the mood");
		String badgeText = context.computeOnClient(mc -> TradeStatusBadge.text(badge).getString());
		require(badgeText.contains(Component.translatable("fairtrade.mood.gloomy").getString()), "the badge text does not tell the mood: " + badgeText);
		context.takeScreenshot("fairtrade_leisure_gloomy");
		server.runOnServer(s -> player(s).closeContainer());
		context.waitTicks(5);

		List<String> report = server.computeOnServer(s -> InspectService.inspectEntity(this.librarian(s)).lines().stream().map(Component::getString).toList());
		require(report.stream().anyMatch(line -> line.contains("+25%") && line.contains("3")), "the ledger does not tell the gloom: " + report);
		CompoundTag data = server.computeOnServer(s -> {
			CompoundTag tag = new CompoundTag();
			JadeVillagerData.INSTANCE.appendServerData(tag, accessor(this.librarian(s), tag));
			return tag;
		});
		require(data.getStringOr(JadeVillagerData.MOOD, "").equals(LeisureMath.Mood.GLOOMY.key()) && data.getIntOr(JadeVillagerData.DAYS_INDOORS, 0) == 3,
			"Jade data has no mood: " + data);
		System.out.println("[fairtrade] leisure: gloomy villager trades at +25%: " + report);
	}

	/**
	 * A gloomy villager restocks once a day: not a second time, and not for free at the start of the next day
	 * either. A villager in good spirits does both, like vanilla.
	 * On vanilla's count of restocks (the schedule off): the schedule keeps its own, see RestocksTest.
	 */
	private void restock(ClientGameTestContext context, TestServerContext server) {
		boolean schedule = ConfigManager.get().crafting.restocksOnSchedule;
		ConfigManager.get().crafting.restocksOnSchedule = false;
		try {
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Villager librarian = this.librarian(s);
				MerchantOffer offer = librarian.getOffers().getFirst();
				long now = level.getGameTime();

				// Restocked once today, long enough ago for a second time.
				offer.increaseUses();
				restocks(librarian, 1, now - 3000);
				require(!librarian.shouldRestock(level), "a gloomy villager restocks a second time in a day");
				Leisure.setDays(librarian, level, 0);
				restocks(librarian, 1, now - 3000);
				require(librarian.shouldRestock(level), "a villager in good spirits does not restock a second time");

				// A new day: vanilla refills the offers of a villager that restocked less than twice.
				Leisure.setDays(librarian, level, 3);
				restocks(librarian, 1, now - 13000);
				require(librarian.shouldRestock(level), "a gloomy villager does not restock at all on a new day");
				require(offer.getUses() > 0, "a gloomy villager got the free restock of a new day");
				Leisure.setDays(librarian, level, 0);
				restocks(librarian, 1, now - 13000);
				librarian.shouldRestock(level);
				require(offer.getUses() == 0, "a villager in good spirits did not get the free restock of a new day");
			});
		} finally {
			ConfigManager.get().crafting.restocksOnSchedule = schedule;
		}

		System.out.println("[fairtrade] leisure: gloomy villagers restock once a day");
	}

	/** Sets the villager's private restock bookkeeping, as if it had restocked that many times today. */
	private static void restocks(Villager villager, int today, long last) {
		try {
			Field count = Villager.class.getDeclaredField("numberOfRestocksToday");
			Field time = Villager.class.getDeclaredField("lastRestockGameTime");
			count.setAccessible(true);
			time.setAccessible(true);
			count.setInt(villager, today);
			time.setLong(villager, last);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	/**
	 * Going out, in free time only: at the bell, or far from both the shop and the bed. It puts the villager right
	 * at once.
	 */
	private void goingOut(ClientGameTestContext context, TestServerContext server) {
		FairTradeConfig.Leisure config = ConfigManager.get().leisure;
		server.runCommand(MORNING);
		context.waitTicks(2);
		server.runOnServer(s -> {
			Villager librarian = this.librarian(s);
			require(Laws.scheduledActivity(librarian, s.overworld()) == Activity.WORK, "9:00 is not work");
			librarian.snapTo(1.5, 200, 1.5);
			require(!Leisure.isOut(librarian, s.overworld(), Activity.WORK, config), "at the bell during work counts as going out");
		});

		server.runCommand(EVENING);
		context.waitTicks(2);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			Villager librarian = this.librarian(s);
			Activity free = Laws.scheduledActivity(librarian, level);
			require(free == Activity.IDLE, "17:30 is not free time: " + free);
			librarian.snapTo(26.5, 200, 1.5);
			require(!Leisure.isOut(librarian, level, free, config), "next to its shop and bed counts as going out");
			librarian.snapTo(-20.5, 200, 20.5);
			require(Leisure.isOut(librarian, level, free, config), "far from shop and bed does not count as going out");
			librarian.snapTo(1.5, 200, 1.5);
			require(Leisure.isOut(librarian, level, free, config), "at the bell does not count as going out");
			// A bell in the trading hall: the bed (or the workstation) right next to it.
			GlobalPos home = librarian.getBrain().getMemory(MemoryModuleType.HOME).orElseThrow();
			librarian.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), BELL.offset(3, 0, 0)));
			require(!Leisure.isOut(librarian, level, free, config), "a bell next to the bed counts as going out");
			librarian.getBrain().setMemory(MemoryModuleType.HOME, home);
			librarian.snapTo(24.5, 200, -0.5);
		});

		// The real thing: at the meeting, next to the bell, a gloomy villager cheers up at once.
		server.runCommand(MEETING);
		server.runOnServer(s -> {
			Villager librarian = this.librarian(s);
			Leisure.setDays(librarian, s.overworld(), 3);
			librarian.snapTo(1.5, 200, 1.5);
		});
		context.waitTicks(30);
		server.runOnServer(s -> {
			Villager librarian = this.librarian(s);
			require(Laws.scheduledActivity(librarian, s.overworld()) == Activity.MEET, "15:30 is not the meeting");
			require(Leisure.days(librarian) == 0 && Leisure.wentOutToday(librarian), "the meeting at the bell did not count: " + Leisure.STATE.get(librarian));
			List<String> report = InspectService.inspectEntity(librarian).lines().stream().map(Component::getString).toList();
			String wentOut = Component.translatable("fairtrade.inspect.leisure.went_out").getString();
			require(report.stream().anyMatch(line -> line.contains(wentOut)), "the ledger does not tell it went out: " + report);
			librarian.snapTo(24.5, 200, -0.5);
		});
		server.runCommand(MORNING);
		System.out.println("[fairtrade] leisure: the bell and a walk count in free time only");
	}

	/** Leisure off: no mood, no price change, whatever was counted. */
	private void switchedOff(ClientGameTestContext context, TestServerContext server) {
		FairTradeConfig.Leisure config = ConfigManager.get().leisure;
		server.runOnServer(s -> Leisure.setDays(this.librarian(s), s.overworld(), 5));
		config.enabled = false;
		try {
			server.runOnServer(s -> {
				Villager librarian = this.librarian(s);
				require(Leisure.mood(librarian) == LeisureMath.Mood.FINE && Leisure.priceMultiplier(librarian) == 1.0, "leisure off still bores");
			});
			context.waitTicks(40);
			server.runOnServer(s -> require(!Leisure.STATE.has(this.librarian(s)), "leisure off keeps counting"));
		} finally {
			config.enabled = true;
		}
	}

	/** Babies and hired villagers never get bored. */
	private void exempt(ClientGameTestContext context, TestServerContext server) {
		UUID babyId = server.computeOnServer(s -> {
			ServerLevel level = s.overworld();
			Villager baby = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
			require(baby != null, "baby not created");
			baby.setAge(-24000);
			baby.snapTo(20.5, 200, -6.5);
			level.addFreshEntity(baby);
			Leisure.STATE.set(baby, new LeisureState(5, this.today(s), 0, false));
			return baby.getUUID();
		});
		server.runOnServer(s -> {
			Villager librarian = this.librarian(s);
			Leisure.setDays(librarian, s.overworld(), 5);
			Contracts.hire(librarian, player(s));
		});
		context.waitTicks(40);
		server.runOnServer(s -> {
			Villager baby = Arena.villager(s, babyId);
			require(Leisure.mood(baby) == LeisureMath.Mood.FINE && !Leisure.STATE.has(baby), "a baby gets bored");
			Villager librarian = this.librarian(s);
			require(Leisure.mood(librarian) == LeisureMath.Mood.FINE && !Leisure.STATE.has(librarian), "a hired villager gets bored");
		});
		System.out.println("[fairtrade] leisure: babies and hired villagers are left alone");
	}

	private long today(MinecraftServer server) {
		return LeisureMath.day(server.overworld().getOverworldClockTime());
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

	private Villager librarian(MinecraftServer server) {
		return Arena.villager(server, this.librarianId);
	}
}
