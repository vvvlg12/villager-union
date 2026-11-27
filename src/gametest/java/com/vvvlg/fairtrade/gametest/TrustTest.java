package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.affinity.Affinity;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.trust.VillageTrust;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.UnionState;

import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.Blocks;

/**
 * Village trust: a village of three thinks of the player what its three villagers do. One friend makes an acquaintance,
 * three make one of the village's own, deeds on top a keeper of the bell; a grievance takes a step away, a friend's
 * death lowers the bonds, another player has a standing of their own, the bell tells Jade only the step of the
 * player who looks, and a bell broken and put up elsewhere keeps what the village knew.
 */
public class TrustTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 0);
	private static final BlockPos BELL = CENTER.offset(3, 0, 3);
	private static final BlockPos NEW_BELL = CENTER.offset(-3, 0, -3);
	private static final int VILLAGERS = 3;
	private static final double EPSILON = 1e-6;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("tp @a 0 200 -2 0 0");
			context.waitTicks(5);
			UUID[] id = new UUID[VILLAGERS];
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				// Walled: the villagers walk about once they get their AI.
				Arena.build(level, CENTER, 8, true);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				for (int i = 0; i < VILLAGERS; i++) {
					BlockPos station = CENTER.offset(-4 + 3 * i, 0, 2);
					level.setBlockAndUpdate(station, Blocks.COMPOSTER.defaultBlockState());
					Villager villager = Arena.spawnVillager(level, station.getX() + 0.5, station.getY(), station.getZ() - 0.5, VillagerProfession.FARMER, station,
						PoiTypes.FARMER, true);
					villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
					id[i] = villager.getUUID();
				}
			});
			context.waitTicks(5);
			// The player stands on the floor only now: put there before it was built, they fell to their death halfway
			// through the test.
			server.runCommand("tp @a 0 200 -2 0 0");
			server.runCommand("gamemode survival @a");
			context.waitTicks(5);

			FairTradeConfig config = ConfigManager.get();
			TrustMath math = config.trust.math();
			double cap = config.affinity.cap;
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				ServerPlayer player = player(s);

				// Nobody knows the player: a stranger, and nothing is kept of them.
				VillageTrust.View view = VillageTrust.refresh(level, BELL, player.getUUID(), player, null);
				require(view != null, "no standing at a bell with villagers");
				require(view.adults() == VILLAGERS, "the village counted " + view.adults() + " grown-ups");
				require(view.step() == TrustMath.Step.STRANGER && view.trust() == 0.0, "a newcomer is " + view.step() + " with trust " + view.trust());

				// One close friend in a village of three: a third of the bonds, an acquaintance.
				Affinity.setPoints(Arena.villager(s, id[0]), player.getUUID(), cap);
				view = VillageTrust.view(level, BELL, player);
				double third = math.trust(100.0 / 3.0, 0.0, 0);
				require(Math.abs(view.trust() - third) < EPSILON, "one friend of three gives trust " + view.trust() + ", expected " + third);
				require(view.step() == math.step(third) && view.step() == TrustMath.Step.ACQUAINTANCE, "one friend of three makes " + view.step());

				// All three: the village's own.
				Affinity.setPoints(Arena.villager(s, id[1]), player.getUUID(), cap);
				Affinity.setPoints(Arena.villager(s, id[2]), player.getUUID(), cap);
				view = VillageTrust.view(level, BELL, player);
				require(Math.abs(view.standing().bonds() - 100.0) < EPSILON, "three friends of three give bonds " + view.standing().bonds());
				require(view.step() == TrustMath.Step.ONE_OF_US, "three friends of three make " + view.step() + " with trust " + view.trust());

				// Deeds on top, no more than their cap: a keeper of the bell.
				view = VillageTrust.deed(level, BELL, player, 1000.0);
				require(view.standing().deeds() == config.trust.deedsCap, "deeds went to " + view.standing().deeds());
				require(view.step() == TrustMath.Step.KEEPER, "friends and deeds make " + view.step() + " with trust " + view.trust());

				// The bell tells Jade the step of the player who looks, and no number in survival.
				CompoundTag data = new CompoundTag();
				VillageTrust.describe(data, level, BELL, player);
				require(data.getStringOr(VillageTrust.STEP, "").equals(TrustMath.Step.KEEPER.key()), "Jade hears " + data);
				require(!data.contains(VillageTrust.TRUST), "the number is told in survival: " + data);

				// Something held against the player takes trust, and with it the step.
				double before = view.trust();
				require(Union.debugOffend(level, BELL, player, UnionState.Reason.KILLING, UnionState.Cause.KILLING, 20, null), "the village holds nothing");
				view = VillageTrust.refresh(level, BELL, player.getUUID(), player, null);
				require(view.grievance() > 0 && Math.abs(view.trust() - (before - config.trust.grievanceWeight * view.grievance())) < EPSILON,
					"a grievance of " + view.grievance() + " left trust " + view.trust() + " of " + before);
				require(view.step().ordinal() < TrustMath.Step.KEEPER.ordinal(), "still a keeper with " + view.grievance() + " points against");

				// Another player has a standing of their own.
				UUID other = UUID.randomUUID();
				Affinity.setPoints(Arena.villager(s, id[0]), other, cap);
				VillageTrust.View theirs = VillageTrust.refresh(level, BELL, other, null, null);
				require(theirs != null && theirs.step() == TrustMath.Step.ACQUAINTANCE && theirs.grievance() == 0, "the other player is " + theirs);
				require(VillageTrust.view(level, BELL, player).trust() == view.trust(), "another player's standing changed this one");

				// A friend dies: the friendship is gone, and the village is one fewer.
				Arena.villager(s, id[2]).kill(level);
			});
			context.waitTicks(30);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				ServerPlayer player = player(s);
				VillageTrust.View view = VillageTrust.view(level, BELL, player);
				require(view.adults() == VILLAGERS - 1, "after a death the village counts " + view.adults());
				// Two friends left, and a village never asks for fewer than friends_min.
				double bonds = math.bonds(java.util.List.of(100.0, 100.0), VILLAGERS - 1);
				require(Math.abs(view.standing().bonds() - bonds) < EPSILON, "after a friend's death the bonds are " + view.standing().bonds() + ", expected " + bonds);
			});

			// The bell broken and put up a few blocks off: the villagers bring the village's memory along. Villagers look
			// for their bell only while they think, so the two left get their AI now, and first look at the bell once, so
			// each knows which it had.
			server.runOnServer(s -> {
				Arena.villager(s, id[0]).setNoAi(false);
				Arena.villager(s, id[1]).setNoAi(false);
			});
			context.waitTicks(110);
			double[] deeds = new double[1];
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				deeds[0] = VillageTrust.view(level, BELL, player(s)).standing().deeds();
				require(deeds[0] > 0.0, "no deeds to carry");
				level.setBlockAndUpdate(BELL, Blocks.AIR.defaultBlockState());
				require(VillageTrust.view(level, BELL, player(s)) == null, "a standing where no bell is");
				level.setBlockAndUpdate(NEW_BELL, Blocks.BELL.defaultBlockState());
			});
			// A villager looks for a bell every few seconds.
			context.waitTicks(220);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				VillageTrust.View view = VillageTrust.view(level, NEW_BELL, player(s));
				require(view != null && view.standing().deeds() == deeds[0], "after the bell moved the standing is " + view + ", deeds were " + deeds[0]);
				// Nothing is left behind: a bell back on the old spot knows nothing of the deeds.
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				VillageTrust.View old = VillageTrust.view(level, BELL, player(s));
				require(old != null && old.standing().deeds() == 0.0, "the old spot kept the standing too: " + old);
				level.setBlockAndUpdate(BELL, Blocks.AIR.defaultBlockState());
			});

			// In creative mode Jade gets the number too.
			server.runCommand("gamemode creative @a");
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				ServerPlayer player = player(s);
				CompoundTag data = new CompoundTag();
				VillageTrust.describe(data, level, NEW_BELL, player);
				VillageTrust.View view = VillageTrust.view(level, NEW_BELL, player);
				require(data.getIntOr(VillageTrust.TRUST, Integer.MIN_VALUE) == (int) Math.floor(view.trust()), "Jade hears " + data + ", trust is " + view.trust());

				// With the setting off nothing is told.
				config.trust.enabled = false;
				try {
					CompoundTag off = new CompoundTag();
					VillageTrust.describe(off, level, NEW_BELL, player);
					require(off.isEmpty() && VillageTrust.view(level, NEW_BELL, player) == null, "the bell tells of trust with it off: " + off);
				} finally {
					config.trust.enabled = true;
				}
			});
		}
	}
}
