package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.ai.Counter;
import com.vvvlg.fairtrade.ai.GatePolicy;
import com.vvvlg.fairtrade.ai.Gates;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.shop.ShopEvaluation;
import com.vvvlg.fairtrade.shop.ShopEvaluator;
import com.vvvlg.fairtrade.shop.rule.BlockCountCondition;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * The place behind the counter: found where a wall stands behind the workstation, not at an open stall or a
 * workstation against a wall; a working villager walks there and stays instead of roaming around (and on top
 * of) its workstation. Also the shop rules around the counter: hanging signs count a few blocks away, and only
 * doors villagers can open count as the door.
 */
public class CounterTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 0);
	/** Lectern with a wall two blocks behind it: the place is between them. */
	private static final BlockPos COUNTER = CENTER;
	private static final BlockPos BEHIND = COUNTER.north();
	/** Lectern out in the open. */
	private static final BlockPos STALL = CENTER.offset(-14, 0, 12);
	/** Lectern right against a wall. */
	private static final BlockPos AGAINST_WALL = CENTER.offset(14, 0, 12);
	/** The gate at the end of the counter. */
	private static final BlockPos COUNTER_GATE = COUNTER.offset(2, 0, 0);
	/** Middle of a fenced pen with a gate, 17 blocks from the lectern: farther than the shop's gates reach. */
	private static final BlockPos PEN = CENTER.offset(-14, 0, -12);
	/** A brewing stand on a counter of slabs, a wall three blocks behind it and walls at the counter's ends. */
	private static final BlockPos RAISED = CENTER.offset(14, 1, -12);

	private UUID librarianId;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 20, false);
				for (int x = -3; x <= 3; x++) {
					for (int y = 0; y <= 2; y++) {
						level.setBlockAndUpdate(COUNTER.offset(x, y, -2), Blocks.STONE_BRICKS.defaultBlockState());
						level.setBlockAndUpdate(AGAINST_WALL.offset(x, y, -1), Blocks.STONE_BRICKS.defaultBlockState());
					}
				}

				for (BlockPos lectern : new BlockPos[] {COUNTER, STALL, AGAINST_WALL}) {
					level.setBlockAndUpdate(lectern, Blocks.LECTERN.defaultBlockState());
				}

				level.setBlockAndUpdate(COUNTER.west(), Blocks.OAK_SLAB.defaultBlockState());
				level.setBlockAndUpdate(COUNTER.east(), Blocks.OAK_SLAB.defaultBlockState());
			});
			server.runCommand("tp @a 0.5 200 6.5");
			context.waitTicks(20);

			this.findsThePlace(server);
			this.onTheCounter(server);
			this.standsBehind(context, server);
			this.hangingSigns(server);
			this.doorsVillagersOpen(server);
			this.throughTheCounterGate(context, server);
			this.penFarFromTheShop(context, server);
		}
	}

	private void findsThePlace(TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			Optional<BlockPos> behind = Counter.find(level, COUNTER);
			require(behind.equals(Optional.of(BEHIND)), "the place behind the counter is " + behind + ", expected " + BEHIND);
			require(Counter.find(level, STALL).isEmpty(), "an open stall has a place behind the counter");
			require(Counter.find(level, AGAINST_WALL).isEmpty(), "a lectern against a wall has a place behind it");
		});
		System.out.println("[fairtrade] counter: the place is behind the lectern, none at an open stall or against a wall");
	}

	/** At work, the librarian walks round to the place behind its lectern and stays there. */
	private void standsBehind(ClientGameTestContext context, TestServerContext server) {
		this.librarianId = server.computeOnServer(s -> Arena.spawnVillager(s.overworld(), 0.5, 200, 4.5, VillagerProfession.LIBRARIAN, COUNTER, PoiTypes.LIBRARIAN, false)
			.getUUID());
		int waited = 0;
		while (!server.computeOnServer(s -> Counter.isAt(this.librarian(s), BEHIND))) {
			require(waited < 600, "the librarian did not get behind its counter: at " + server.computeOnServer(s -> this.librarian(s).position()));
			context.waitTicks(10);
			waited += 10;
		}

		int at = 0;
		int samples = 0;
		for (int i = 0; i < 30; i++) {
			context.waitTicks(10);
			samples++;
			boolean[] state = server.computeOnServer(s -> {
				Villager librarian = this.librarian(s);
				return new boolean[] {librarian.getBrain().isActive(Activity.WORK), Counter.isAt(librarian, BEHIND), librarian.getY() > COUNTER.getY() + 0.5};
			});
			require(state[0], "the librarian stopped working");
			require(!state[2], "the librarian climbed onto its counter");
			if (state[1]) {
				at++;
			}
		}

		context.getInput().lookAt(COUNTER);
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_behind_counter");
		require(at >= samples * 8 / 10, "the librarian stood behind its counter only " + at + " of " + samples + " times");
		System.out.println("[fairtrade] counter: the librarian got there after " + waited + " ticks and stood there " + at + " of " + samples + " times");
	}

	/**
	 * The counter closed with fences, a gate at its end and glass over the lectern: the librarian gets behind it
	 * through the gate, which is its shop's, and closes the gate after itself. With gates off it can't get there.
	 */
	private void throughTheCounterGate(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			for (BlockPos fence : new BlockPos[] {COUNTER.offset(-2, 0, 0), COUNTER.west(), COUNTER.east(), COUNTER.offset(-3, 0, -1), COUNTER.offset(3, 0, -1)}) {
				level.setBlockAndUpdate(fence, Blocks.OAK_FENCE.defaultBlockState());
			}

			level.setBlockAndUpdate(COUNTER.above(), Blocks.GLASS.defaultBlockState());
			level.setBlockAndUpdate(COUNTER_GATE, Blocks.OAK_FENCE_GATE.defaultBlockState());
			this.librarian(s).snapTo(0.5, 200, 4.5);
		});
		this.waitBehind(context, server, 600, "the librarian did not get behind its counter through the gate");
		this.waitFor(context, server, 100, s -> !s.overworld().getBlockState(COUNTER_GATE).getValue(FenceGateBlock.OPEN)
			&& Gates.toClose(this.librarian(s)).isEmpty(), "the librarian left the counter gate open");

		FairTradeConfig.Shops shops = ConfigManager.get().shops;
		shops.villagersOpenGates = GatePolicy.NEVER;
		try {
			server.runOnServer(s -> this.librarian(s).snapTo(0.5, 200, 4.5));
			context.waitTicks(300);
			server.runOnServer(s -> require(!this.behindTheCounter(this.librarian(s)),
				"with gates off the librarian still got behind its counter: " + this.librarian(s).position()));
		} finally {
			shops.villagersOpenGates = GatePolicy.OWN_SHOP;
		}

		this.waitBehind(context, server, 600, "the librarian did not get behind its counter once gates were on again");
		System.out.println("[fairtrade] counter: the librarian goes through its counter gate and closes it");
	}

	/**
	 * A pen fenced with a gate far from the shop keeps the librarian in with "own shop" gates; with "always" it walks
	 * out, to its counter.
	 */
	private void penFarFromTheShop(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			for (int x = -2; x <= 2; x++) {
				for (int z = -2; z <= 2; z++) {
					if (Math.abs(x) == 2 || Math.abs(z) == 2) {
						level.setBlockAndUpdate(PEN.offset(x, 0, z), (x == 0 && z == 2 ? Blocks.OAK_FENCE_GATE : Blocks.OAK_FENCE).defaultBlockState());
					}
				}
			}

			this.librarian(s).snapTo(PEN.getX() + 0.5, PEN.getY(), PEN.getZ() + 0.5);
		});
		context.waitTicks(300);
		server.runOnServer(s -> require(this.inPen(this.librarian(s)), "a gate far from its shop let the librarian out: " + this.librarian(s).position()));

		FairTradeConfig.Shops shops = ConfigManager.get().shops;
		shops.villagersOpenGates = GatePolicy.ALWAYS;
		try {
			this.waitBehind(context, server, 900, "with every gate open to it the librarian did not walk out of the pen to its counter");
		} finally {
			shops.villagersOpenGates = GatePolicy.OWN_SHOP;
		}

		System.out.println("[fairtrade] counter: a pen far from the shop keeps the villager in, unless every gate is allowed");
	}

	/** Inside the fenced strip between the counter and the wall (walking round to the back of the wall is fine). */
	private boolean behindTheCounter(Villager villager) {
		double x = villager.getX() - COUNTER.getX();
		double z = villager.getZ() - COUNTER.getZ();
		return x > -2.0 && x < 3.0 && z > -1.0 && z < 0.0;
	}

	private boolean inPen(Villager villager) {
		return Math.abs(villager.getX() - (PEN.getX() + 0.5)) < 2.0 && Math.abs(villager.getZ() - (PEN.getZ() + 0.5)) < 2.0;
	}

	private void waitBehind(ClientGameTestContext context, TestServerContext server, int maxTicks, String failure) {
		this.waitFor(context, server, maxTicks, s -> Counter.isAt(this.librarian(s), BEHIND), failure);
	}

	private void waitFor(ClientGameTestContext context, TestServerContext server, int maxTicks, Predicate<MinecraftServer> condition, String failure) {
		for (int waited = 0; waited <= maxTicks; waited += 10) {
			if (server.computeOnServer(condition::test)) {
				return;
			}

			context.waitTicks(10);
		}

		throw new AssertionError(failure + " (at " + server.computeOnServer(s -> this.librarian(s).position()) + ")");
	}

	/**
	 * A brewing stand on a counter of slabs between two walls: the slabs under it count as the counter, and the
	 * cleric's place is on the floor behind the counter, not on the counter's top beside the stand.
	 */
	private void onTheCounter(TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			BlockPos base = RAISED.below();
			for (int x = -3; x <= 3; x++) {
				for (int z = -4; z <= 0; z++) {
					for (int y = 0; y <= 2; y++) {
						if (Math.abs(x) == 3 || z == -4) {
							level.setBlockAndUpdate(base.offset(x, y, z), Blocks.STONE_BRICKS.defaultBlockState());
						}
					}
				}
			}

			for (int x = -2; x <= 2; x++) {
				level.setBlockAndUpdate(base.offset(x, 0, 0), Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState());
			}

			level.setBlockAndUpdate(RAISED, Blocks.BREWING_STAND.defaultBlockState());
			Optional<BlockPos> behind = Counter.find(level, RAISED);
			require(behind.equals(Optional.of(base.north())), "the place behind a raised stand is " + behind + ", expected " + base.north());
			Holder<VillagerProfession> cleric = level.registryAccess().lookupOrThrow(Registries.VILLAGER_PROFESSION).getOrThrow(VillagerProfession.CLERIC);
			require(passed(level, RAISED, cleric, "fairtrade.label.counter"), "the slabs under the brewing stand do not count as the counter");

			// The workstation counts for its own kind.
			level.setBlockAndUpdate(RAISED, Blocks.BLAST_FURNACE.defaultBlockState());
			Holder<VillagerProfession> armorer = level.registryAccess().lookupOrThrow(Registries.VILLAGER_PROFESSION).getOrThrow(VillagerProfession.ARMORER);
			require(passed(level, RAISED, armorer, "fairtrade.label.furnace"), "the armorer's blast furnace does not count as its furnace");
			level.setBlockAndUpdate(RAISED, Blocks.GRINDSTONE.defaultBlockState());
			Holder<VillagerProfession> weaponsmith = level.registryAccess().lookupOrThrow(Registries.VILLAGER_PROFESSION).getOrThrow(VillagerProfession.WEAPONSMITH);
			require(passed(level, RAISED, weaponsmith, "fairtrade.label.grindstone"), "the weaponsmith's grindstone does not count as its grindstone");
			level.setBlockAndUpdate(RAISED, Blocks.BREWING_STAND.defaultBlockState());
		});
		System.out.println("[fairtrade] counter: a stand on the counter, the place is on the floor behind it and the slabs count");
	}

	/** A hanging sign above the shop's entrance, a few blocks from the lectern, counts as the shop's sign. */
	private void hangingSigns(TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			require(!passed(level, "fairtrade.label.signage"), "a sign counted with no sign around");
			BlockPos sign = COUNTER.offset(4, 3, 2);
			level.setBlockAndUpdate(sign.above(), Blocks.OAK_PLANKS.defaultBlockState());
			level.setBlockAndUpdate(sign, Blocks.OAK_HANGING_SIGN.defaultBlockState());
			require(passed(level, "fairtrade.label.signage"), "a hanging sign 4 blocks away and 3 up does not count");
			level.removeBlock(sign, false);
		});
		System.out.println("[fairtrade] counter: hanging signs count");
	}

	/** An iron door is no door for a villager; a wooden or copper one is, and so is a fence gate (they open those). */
	private void doorsVillagersOpen(TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			BlockPos at = COUNTER.offset(3, 0, 2);
			level.setBlockAndUpdate(at, Blocks.OAK_FENCE_GATE.defaultBlockState());
			require(passed(level, "fairtrade.label.door"), "a fence gate does not count as the door");
			door(level, at, Blocks.IRON_DOOR.defaultBlockState());
			require(!passed(level, "fairtrade.label.door"), "an iron door counts as the door");
			door(level, at, BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace("copper_door")).defaultBlockState());
			require(passed(level, "fairtrade.label.door"), "a copper door does not count as the door");
			door(level, at, Blocks.OAK_DOOR.defaultBlockState());
			require(passed(level, "fairtrade.label.door"), "a wooden door does not count as the door");
		});
		System.out.println("[fairtrade] counter: only doors villagers open count");
	}

	private static void door(ServerLevel level, BlockPos at, BlockState door) {
		BlockState lower = door.setValue(DoorBlock.FACING, Direction.EAST);
		level.setBlockAndUpdate(at.above(), Blocks.AIR.defaultBlockState());
		level.setBlockAndUpdate(at, lower);
		level.setBlockAndUpdate(at.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
	}

	private static boolean passed(ServerLevel level, String label) {
		Holder<VillagerProfession> librarian = level.registryAccess().lookupOrThrow(Registries.VILLAGER_PROFESSION).getOrThrow(VillagerProfession.LIBRARIAN);
		return passed(level, COUNTER, librarian, label);
	}

	private static boolean passed(ServerLevel level, BlockPos anchor, Holder<VillagerProfession> profession, String label) {
		ShopEvaluation shop = ShopEvaluator.evaluate(level, anchor, profession);
		return shop.scored().stream()
			.filter(report -> report.condition() instanceof BlockCountCondition count && count.label().equals(Optional.of(label)))
			.findFirst()
			.orElseThrow(() -> new AssertionError("no condition " + label))
			.passed();
	}

	private Villager librarian(MinecraftServer server) {
		return Arena.villager(server, this.librarianId);
	}
}
