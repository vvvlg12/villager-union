package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.crafting.Crafting;
import com.vvvlg.fairtrade.crafting.WorkRoutine;
import com.vvvlg.fairtrade.crafting.WorkRoutine.AtWork;
import com.vvvlg.fairtrade.crafting.WorkSteps;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * Villagers make what sells out: an offer bought out is made again at the shop and sells again, twice a day at most;
 * what the villager buys isn't made. Then the round of the forge while it makes something.
 */
public class CraftingTest implements FabricClientGameTest {
	/** In the middle of a chunk: a villager walking into a chunk the test world doesn't load is unloaded with it. */
	private static final BlockPos BASE = new BlockPos(8, 200, 8);
	private static final BlockPos TABLE = BASE.offset(0, 0, 2);
	private static final BlockPos BELL = BASE.offset(2, 0, -2);
	/** The forge: lava and water in cauldrons. */
	private static final BlockPos LAVA = BASE.offset(-2, 0, 0);
	private static final BlockPos WATER = BASE.offset(-1, 0, 0);

	private int villagerId;
	private Villager ref;
	private int sword;
	private int purchase;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			// A weaponsmith at its grindstone near a bell: a stall, working in the morning.
			server.runOnServer(s -> {
				// A small pen: the villager has its AI (villagers without it don't tick their work) and stays by the grindstone.
				Arena.build(s.overworld(), BASE, 3, true);
				s.overworld().setBlockAndUpdate(TABLE, Blocks.GRINDSTONE.defaultBlockState());
				s.overworld().setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
			});
			context.waitTicks(5);
			server.runOnServer(s -> {
				Villager villager = Arena.spawnVillager(s.overworld(), BASE.getX() + 0.5, 200, BASE.getZ() + 1.5, VillagerProfession.WEAPONSMITH, TABLE, PoiTypes.WEAPONSMITH, false);
				villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(s.overworld().dimension(), BELL));
				// One sword to sell and one lot of coal to buy, each good for a single trade.
				villager.getOffers().add(new MerchantOffer(new ItemCost(Items.EMERALD, 3), new ItemStack(Items.IRON_SWORD), 1, 1, 0.05F));
				villager.getOffers().add(new MerchantOffer(new ItemCost(Items.COAL, 15), new ItemStack(Items.EMERALD), 1, 1, 0.05F));
				this.villagerId = villager.getId();
				this.ref = villager;
				this.sword = villager.getOffers().size() - 2;
				this.purchase = villager.getOffers().size() - 1;
			});

			FairTradeConfig.Crafting crafting = ConfigManager.get().crafting;
			double stall = crafting.stallMinutes;
			crafting.stallMinutes = 0.05;
			// The pen is a bare stall at first: the sword is made without a forge until the forge part below.
			boolean stationsMatter = crafting.stationsMatter;
			crafting.stationsMatter = false;
			// Idle rounds would send the villager round its stations between jobs: off until their own part at the end.
			boolean idleRounds = crafting.idleRounds;
			int idleSeconds = crafting.idleRoundSeconds;
			int idlePause = crafting.idleRoundPauseSeconds;
			crafting.idleRounds = false;
			try {
				for (int round = 1; round <= 2; round++) {
					int demand = server.computeOnServer(s -> this.villager(s).getOffers().get(this.sword).getDemand());
					this.buyOut(server, this.sword);
					require(server.computeOnServer(s -> Crafting.jobs(this.villager(s)).size() == 1), "round " + round + ": the sold-out sword is not being made");
					context.waitTicks(100);
					require(server.computeOnServer(s -> !this.villager(s).getOffers().get(this.sword).isOutOfStock()),
						"round " + round + ": the sword is not for sale again: " + server.computeOnServer(s -> Crafting.jobs(this.villager(s))));
					// Made by the villager, not brought back by a vanilla restock.
					int made = round;
					require(server.computeOnServer(s -> Crafting.STATE.get(this.villager(s)).madeToday(this.sword) == made),
						"round " + round + ": the sword came back without being made");
					// Sold out, the demand for it went up, as at a vanilla restock.
					require(server.computeOnServer(s -> this.villager(s).getOffers().get(this.sword).getDemand() > demand),
						"round " + round + ": making the sword again lost its demand");
					require(server.computeOnServer(s -> Crafting.jobs(this.villager(s)).isEmpty()), "round " + round + ": the villager is still making the sword");
				}

				// Twice a day is all.
				this.buyOut(server, this.sword);
				require(server.computeOnServer(s -> Crafting.jobs(this.villager(s)).isEmpty()), "the sword is made a third time the same day");

				// What the villager buys is the market's business, not made.
				this.buyOut(server, this.purchase);
				require(server.computeOnServer(s -> Crafting.jobs(this.villager(s)).isEmpty()), "the villager makes coal it buys");

				crafting.stationsMatter = true;
				this.forge(context, server, crafting);
				this.forgeLacks(context, server, crafting);
				this.diamond(context, server, crafting);

				crafting.idleRounds = true;
				crafting.idleRoundSeconds = 10;
				crafting.idleRoundPauseSeconds = 10;
				this.idle(context, server);
			} finally {
				crafting.stallMinutes = stall;
				crafting.stationsMatter = stationsMatter;
				crafting.idleRounds = idleRounds;
				crafting.idleRoundSeconds = idleSeconds;
				crafting.idleRoundPauseSeconds = idlePause;
			}
		}
	}

	/**
	 * A forge in the pen, a row of stations across it with a way round at its east end: lava and water in cauldrons,
	 * an anvil and a barrel. A villager's path from one side of the row to the other goes round it, not over the
	 * cauldrons. While the weaponsmith makes an iron axe, a player watching with emeralds in hand (vanilla would
	 * show the trades and empty its hands), it goes round the stations once in the making time: heat, hammer, heat,
	 * hammer, a short quench, the grindstone. The ingot stays in its hand until the anvil makes it an axe, it never
	 * stands on a station or in the lava, the cauldron it works at can't be used by a player meanwhile,
	 * and the finished axe is held up and then put away.
	 */
	/**
	 * With nothing to make in its working hours, the weaponsmith goes round its stations anyway now and then (an idle
	 * round, 10 seconds about every 10 here), and it makes nothing of it.
	 */
	private void idle(ClientGameTestContext context, TestServerContext server) {
		require(server.computeOnServer(s -> Crafting.jobs(this.villager(s)).isEmpty()), "the weaponsmith still has something to make");
		boolean went = false;
		for (int second = 0; second < 90 && !went; second++) {
			context.waitTicks(20);
			went = server.computeOnServer(s -> WorkRoutine.atWork(this.villager(s)));
		}

		require(went, "with nothing to make, the weaponsmith never went round its stations");
		// Found in the 0.4.2 review: an idle round kept its stations from players (and lit ovens). It only looks now.
		for (int second = 0; second < 8; second++) {
			AtWork atWork = server.computeOnServer(s -> WorkRoutine.atWorkOf(this.villager(s)));
			require(atWork == null || atWork.station() == null && atWork.target() == null, "an idle round holds a station: " + atWork);
			context.waitTicks(20);
		}

		// No next round: once this one is over, it is done with its stations and has nothing made or in hand.
		ConfigManager.get().crafting.idleRounds = false;
		context.waitTicks(20 * 14);
		require(server.computeOnServer(s -> !WorkRoutine.atWork(this.villager(s)) && Crafting.jobs(this.villager(s)).isEmpty()
			&& !WorkRoutine.isWorkItem(this.villager(s).getMainHandItem())), "an idle round didn't end, or left something made or in hand");
	}

	private void forge(ClientGameTestContext context, TestServerContext server, FairTradeConfig.Crafting crafting) {
		server.runOnServer(s -> {
			s.overworld().setBlockAndUpdate(LAVA, Blocks.LAVA_CAULDRON.defaultBlockState());
			s.overworld().setBlockAndUpdate(WATER, Blocks.WATER_CAULDRON.defaultBlockState()
				.setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
			s.overworld().setBlockAndUpdate(BASE.offset(0, 0, 0), Blocks.ANVIL.defaultBlockState());
			s.overworld().setBlockAndUpdate(BASE.offset(1, 0, 0), Blocks.BARREL.defaultBlockState());
			Villager villager = this.villager(s);
			villager.getOffers().add(new MerchantOffer(new ItemCost(Items.EMERALD, 20), new ItemStack(Items.IRON_AXE), 1, 1, 0.05F));
		});
		this.pathGoesRound(server);

		// Watching from inside the pen, north of the row, with emeralds in hand.
		server.runCommand("gamemode creative @a");
		server.runCommand("tp @a " + (BASE.getX() + 0.5) + " 200 " + (BASE.getZ() - 1.2) + " 0 12");
		server.runCommand("item replace entity @a weapon.mainhand with minecraft:emerald 64");
		// 900 ticks: the lava 180, the anvil 198, the lava 108, the anvil 180, the water 45, the grindstone 189.
		crafting.stallMinutes = 0.75;
		int axe = server.computeOnServer(s -> this.villager(s).getOffers().size() - 1);
		this.buyOut(server, axe);

		int ingotAt = -1;
		int axeAt = -1;
		int doneAt = -1;
		int atLava = 0;
		int atWater = 0;
		boolean lockChecked = false;
		String startedAt = null;
		String ingotWhen = null;
		String axeWhen = null;
		for (int waited = 0; waited < 1500 && doneAt < 0; waited++) {
			context.waitTicks(1);
			Sample sample = server.computeOnServer(s -> Sample.of(this.villager(s), s));
			require(!sample.onStation(), "tick " + waited + ": the villager stands on a station or in it, at " + sample.feet());
			require(!sample.burning(), "tick " + waited + ": the villager is in the lava or burning");
			// The floor is flat: a villager higher than a carpet jumped onto something.
			require(sample.height() < 0.3, "tick " + waited + ": the villager is up at " + sample.where() + ", " + sample.progress());
			if (startedAt == null && sample.atWork()) {
				startedAt = waited + " (" + sample.progress() + ")";
			}

			if (ingotAt < 0 && sample.held().is(Items.IRON_INGOT)) {
				ingotAt = waited;
				ingotWhen = sample.progress();
				require(sample.atWork() && WorkRoutine.isWorkItem(sample.held()), "the ingot is not the villager's work: " + sample.held());
				context.takeScreenshot("fairtrade_forge_ingot");
			} else if (ingotAt >= 0 && axeAt < 0) {
				if (sample.held().is(Items.IRON_AXE)) {
					axeAt = waited;
					axeWhen = sample.progress();
					context.takeScreenshot("fairtrade_forge_axe");
				} else {
					require(sample.held().is(Items.IRON_INGOT), "tick " + waited + ": the ingot left the villager's hand before the axe was made: " + sample.held());
				}

				if (waited == ingotAt + 200) {
					context.takeScreenshot("fairtrade_forge_" + waited);
				}
			} else if (axeAt >= 0 && waited == axeAt + 60) {
				context.takeScreenshot("fairtrade_forge_grinding");
			}

			if (axeAt >= 0 && !sample.outOfStock()) {
				doneAt = waited;
			}

			if (LAVA.equals(sample.station())) {
				atLava++;
			} else if (WATER.equals(sample.station())) {
				atWater++;
			}

			// While it works at the lava, the cauldron is its own: a player's right-click on it does nothing; the barrel
			// nobody works at can be used.
			if (!lockChecked && LAVA.equals(sample.station())) {
				lockChecked = true;
				server.runOnServer(s -> {
					require(this.use(s, LAVA) == InteractionResult.FAIL, "a player could use the lava cauldron the villager works at");
					require(this.use(s, BASE.offset(1, 0, 0)) == InteractionResult.PASS, "a player could not use the barrel nobody works at");
				});
			}
		}

		require(ingotAt >= 0, "the villager never took an ingot at the lava");
		require(axeAt >= 0, "the villager never had the axe in hand");
		require(doneAt >= 0, "the iron axe was not made");
		// Made, not brought back by a restock at the grindstone, which the villager passes by on its round.
		require(server.computeOnServer(s -> Crafting.STATE.get(this.villager(s)).madeToday(axe) == 1), "the iron axe came back with a restock");
		require(lockChecked, "the villager never worked at the lava");
		// Heating and hammering, twice, take most of the making; the quench is a moment.
		require(axeAt - ingotAt >= 400, "the axe came " + (axeAt - ingotAt) + " ticks after the ingot; at work from " + startedAt + ", ingot at "
			+ ingotWhen + ", axe at " + axeWhen);
		require(atLava >= 150, "the ingot was in the fire only " + atLava + " ticks");
		require(atWater > 0 && atWater <= 90, "the quench took " + atWater + " ticks");

		// Held up, then put away.
		require(server.computeOnServer(s -> this.villager(s).getMainHandItem().is(Items.IRON_AXE)), "the villager doesn't hold up the axe it made");
		context.waitTicks(80);
		// Vanilla may show the player its trades now (it holds emeralds): an axe in hand, but not the one it made.
		require(server.computeOnServer(s -> !WorkRoutine.atWork(this.villager(s)) && !WorkRoutine.isWorkItem(this.villager(s).getMainHandItem())),
			"the villager is still at work or holds what it made");
		server.runCommand("item replace entity @a weapon.mainhand with minecraft:air");
	}

	/**
	 * Stations decide what is made: with the forge's lava gone an iron sword isn't made at all and waits for a
	 * restock; with the water gone it is made, but worn and marked "not hardened", until a restock brings a proper one.
	 */
	private void forgeLacks(ClientGameTestContext context, TestServerContext server, FairTradeConfig.Crafting crafting) {
		BlockState water = server.computeOnServer(s -> s.overworld().getBlockState(WATER));
		server.runOnServer(s -> {
			s.overworld().setBlockAndUpdate(LAVA, Blocks.AIR.defaultBlockState());
			this.villager(s).getOffers().add(new MerchantOffer(new ItemCost(Items.EMERALD, 5), new ItemStack(Items.IRON_SWORD), 1, 1, 0.05F));
		});
		int sword = server.computeOnServer(s -> this.villager(s).getOffers().size() - 1);
		this.buyOut(server, sword);
		require(server.computeOnServer(s -> Crafting.jobs(this.villager(s)).isEmpty()), "an iron sword is being made without a forge");
		require(server.computeOnServer(s -> this.villager(s).getOffers().get(sword).isOutOfStock()), "the iron sword came back without a forge");

		// Lava back, the water gone: made, but not hardened.
		server.runOnServer(s -> {
			s.overworld().setBlockAndUpdate(LAVA, Blocks.LAVA_CAULDRON.defaultBlockState());
			s.overworld().setBlockAndUpdate(WATER, Blocks.AIR.defaultBlockState());
			this.villager(s).getOffers().add(new MerchantOffer(new ItemCost(Items.EMERALD, 5), new ItemStack(Items.IRON_SWORD), 1, 1, 0.05F));
		});
		int worn = server.computeOnServer(s -> this.villager(s).getOffers().size() - 1);
		double shop = crafting.shopMinutes;
		crafting.shopMinutes = 0.1;
		crafting.stallMinutes = 0.1;
		try {
			this.buyOut(server, worn);
			require(server.computeOnServer(s -> Crafting.jobs(this.villager(s)).size() == 1), "the sword without water to harden it is not being made");
			boolean made = false;
			for (int waited = 0; waited < 400 && !made; waited += 10) {
				context.waitTicks(10);
				made = server.computeOnServer(s -> !this.villager(s).getOffers().get(worn).isOutOfStock());
			}

			require(made, "the sword without water to harden it was not made");
		} finally {
			crafting.shopMinutes = shop;
		}

		server.runOnServer(s -> {
			Villager villager = this.villager(s);
			ItemStack goods = villager.getOffers().get(worn).getResult();
			require(goods.getDamageValue() > 0, "the sword made without hardening is as good as new");
			String lore = String.valueOf(goods.get(DataComponents.LORE));
			require(lore.contains("not_hardened"), "the sword made without hardening doesn't say so: " + lore);
			// A restock brings a proper one, and the water is back for the next.
			villager.restock();
			require(goods.getDamageValue() == 0 && goods.get(DataComponents.LORE) == null,
				"the restocked sword is still worn: " + goods.getDamageValue() + ", " + goods.get(DataComponents.LORE));
			s.overworld().setBlockAndUpdate(WATER, water);
		});
	}

	/** A diamond sword after that: the diamond is cut at the grindstone and set on the anvil, never heated or quenched. */
	private void diamond(ClientGameTestContext context, TestServerContext server, FairTradeConfig.Crafting crafting) {
		server.runOnServer(s -> this.villager(s).getOffers()
			.add(new MerchantOffer(new ItemCost(Items.EMERALD, 20), new ItemStack(Items.DIAMOND_SWORD), 1, 1, 0.05F)));
		// The forge made the pen a shop by now: short making at every tier.
		double shop = crafting.shopMinutes;
		double store = crafting.storeMinutes;
		crafting.stallMinutes = 0.3;
		crafting.shopMinutes = 0.3;
		crafting.storeMinutes = 0.3;
		try {
			this.diamondSword(context, server);
		} finally {
			crafting.shopMinutes = shop;
			crafting.storeMinutes = store;
		}
	}

	private void diamondSword(ClientGameTestContext context, TestServerContext server) {
		int sword = server.computeOnServer(s -> this.villager(s).getOffers().size() - 1);
		this.buyOut(server, sword);
		boolean diamond = false;
		boolean made = false;
		Sample last = null;
		boolean done = false;
		for (int waited = 0; waited < 900 && !done; waited++) {
			context.waitTicks(1);
			Sample sample = server.computeOnServer(s -> Sample.of(this.villager(s), s));
			require(!LAVA.equals(sample.station()) && !WATER.equals(sample.station()), "tick " + waited + ": the diamond went to the " + sample.station());
			if (!diamond && sample.held().is(Items.DIAMOND)) {
				diamond = true;
				context.takeScreenshot("fairtrade_forge_diamond");
			}

			last = sample;
			made |= sample.held().is(Items.DIAMOND_SWORD);
			done = made && !sample.outOfStock();
		}

		require(diamond, "the villager never had the diamond in hand");
		require(made, "the villager never had the diamond sword in hand; last: " + last.held() + " at " + last.station() + ", " + last.progress() + ", at work " + last.atWork() + ", " + last.where());
		require(done, "the diamond sword was not made");
	}

	/** From one side of the row of stations to the other a villager walks round its east end, not over the cauldrons. */
	private void pathGoesRound(TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			Villager walker = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
			require(walker != null, "villager not created");
			walker.snapTo(BASE.getX() - 1.5, BASE.getY(), BASE.getZ() - 0.5);
			walker.setOnGround(true);
			BlockPos target = BASE.offset(-2, 0, 1);
			Path path = walker.getNavigation().createPath(target, 0);
			require(path != null && path.canReach(), "no way round the row of stations to " + target);
			for (int i = 0; i < path.getNodeCount(); i++) {
				BlockPos node = path.getNodePos(i);
				require(!WorkSteps.workBlock(level.getBlockState(node)) && !WorkSteps.workBlock(level.getBlockState(node.below())),
					"the path goes over a station at " + node);
			}

			require(path.getNodeCount() >= 8, "the path is too short to go round the row: " + path.getNodeCount() + " nodes");
			walker.discard();
		});
	}

	/** A player's right-click on the block, as the game's block use event sees it. */
	private InteractionResult use(MinecraftServer server, BlockPos pos) {
		return WorkRoutine.onUseBlock(Arena.player(server), server.overworld(), InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
	}

	/**
	 * The villager at a tick: what it holds, where its feet are, the station it works at, whether its offer is sold
	 * out still.
	 */
	private record Sample(ItemStack held, BlockPos feet, boolean onStation, boolean burning, boolean atWork, @Nullable BlockPos station, boolean outOfStock,
		String progress, double height, String where) {
		static Sample of(Villager villager, MinecraftServer server) {
			ServerLevel level = server.overworld();
			BlockPos feet = villager.blockPosition();
			boolean onStation = WorkSteps.workBlock(level.getBlockState(feet)) || WorkSteps.workBlock(level.getBlockState(feet.below()));
			MerchantOffer last = villager.getOffers().get(villager.getOffers().size() - 1);
			return new Sample(villager.getMainHandItem().copy(), feet, onStation, villager.isInLava() || villager.isOnFire(), WorkRoutine.atWork(villager),
				WorkRoutine.station(villager), last.isOutOfStock(), level.getGameTime() + ": " + Crafting.jobs(villager), villager.getY() - BASE.getY(),
				villager.position() + " on " + level.getBlockState(feet.below()) + ", path " + pathOf(villager));
		}
	}

	private static String pathOf(Villager villager) {
		Path path = villager.getNavigation().getPath();
		if (path == null) {
			return "none";
		}

		StringBuilder nodes = new StringBuilder("next " + path.getNextNodeIndex() + ":");
		for (int i = 0; i < path.getNodeCount(); i++) {
			BlockPos node = path.getNodePos(i).subtract(BASE);
			nodes.append(' ').append(node.getX()).append(',').append(node.getY()).append(',').append(node.getZ());
		}

		return nodes.toString();
	}

	/** The offer traded until it is sold out, as a trade does it. */
	private void buyOut(TestServerContext server, int offer) {
		server.runOnServer(s -> {
			Villager villager = this.villager(s);
			MerchantOffer merchantOffer = villager.getOffers().get(offer);
			while (!merchantOffer.isOutOfStock()) {
				villager.notifyTrade(merchantOffer);
			}
		});
	}

	private Villager villager(MinecraftServer server) {
		if (server.overworld().getEntity(this.villagerId) instanceof Villager villager) {
			return villager;
		}

		throw new AssertionError("the test villager is gone: removed " + this.ref.getRemovalReason() + ", alive " + this.ref.isAlive() + ", health "
			+ this.ref.getHealth() + ", at " + this.ref.position() + ", last damage " + this.ref.getLastDamageSource());
	}
}
