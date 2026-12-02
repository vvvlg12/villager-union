package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.affinity.Affinity;
import com.vvvlg.fairtrade.client.laws.LawsScreen;
import com.vvvlg.fairtrade.client.union.ElderSlateScreen;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.OwnershipMath;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.laws.BellProtection;
import com.vvvlg.fairtrade.laws.LawActions;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.Ownership;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.network.LawsScreenPayload;
import com.vvvlg.fairtrade.network.SaveLawsPayload;
import com.vvvlg.fairtrade.trust.ElderCall;
import com.vvvlg.fairtrade.trust.Elders;
import com.vvvlg.fairtrade.trust.VillageTrust;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/**
 * Taking a village's bell, with the server's rule (ownership.solo FULL): a stranger may not save the laws of a free
 * village bell, nor of a new bell put up in the village, though anybody may break a free bell; One of us with trust
 * enough may take it, once the elder is by the bell, and then owns it. A bell with no villagers about is the founder's at
 * once. Cheats in a world of one pass nothing. Another player's bell gives way to nobody but its keepers. A bell command
 * pointed at the block above the bell finds the bell. The keepers of a bell from an older version start trusted; an
 * elder away from a free bell is called from the bell screen and walks over to hand it over.
 */
public class OwnershipTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 3800);
	private static final BlockPos BELL = CENTER.offset(0, 0, 3);
	/** A bell nobody meets at, far enough not to be the village's. */
	private static final BlockPos LONE_BELL = CENTER.offset(-60, 0, -7);
	/** More bells nobody meets at: one owned since an older version, one taken now. */
	private static final BlockPos OLD_BELL = CENTER.offset(7, 0, -7);
	private static final BlockPos NEW_BELL = CENTER.offset(7, 0, 7);
	private static final WorkSchedule LAW = new WorkSchedule(6, 8, 14, 20);

	@Override
	public void runTest(ClientGameTestContext context) {
		FairTradeConfig.Ownership config = ConfigManager.get().ownership;
		OwnershipMath.Solo solo = config.solo;
		int radius = config.elderRadius;
		config.solo = OwnershipMath.Solo.FULL;
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("tp @a 0 200 3801 0 0");
			context.waitTicks(5);
			UUID[] id = new UUID[3];
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 9, true);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				level.setBlockAndUpdate(LONE_BELL.below(), Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(LONE_BELL, Blocks.BELL.defaultBlockState());
				for (int i = 0; i < 3; i++) {
					BlockPos station = CENTER.offset(-3 + 3 * i, 0, -2);
					level.setBlockAndUpdate(station, Blocks.COMPOSTER.defaultBlockState());
					Villager villager = Arena.spawnVillager(level, station.getX() + 0.5, station.getY(), station.getZ() + 1.5, VillagerProfession.FARMER, station,
						PoiTypes.FARMER, true);
					villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
					id[i] = villager.getUUID();
				}
			});
			// Again, now the floor is there.
			server.runCommand("tp @a 0 200 3801 0 0");
			server.runCommand("gamemode survival @a");
			context.waitTicks(5);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				ServerPlayer player = player(s);
				require(Elders.update(level, BELL) != null, "the village has no elder");

				// A stranger: neither the laws nor the bell.
				LawActions.save(player, new SaveLawsPayload(BELL, -1, LAW, false, true));
				require(Laws.villageLaws(level, BELL) == null, "a stranger took the village's bell");
				require(!Ownership.lockedReason(player, level, BELL, null).getString().isEmpty(), "the laws screen gives the stranger no reason");
				// A free bell is anybody's to break, and nothing shields it.
				require(LawActions.canBreak(level, player, BELL, level.getBlockState(BELL), level.getBlockEntity(BELL)), "a free bell can't be broken");
				require(level.getBlockState(BELL).getDestroyProgress(player, level, BELL) > 0.0F, "a free bell makes no way under blows");
				require(!BellProtection.isProtected(level, BELL, level.getBlockState(BELL)), "a free bell is shielded from explosions");
				// A new bell put up in the village is not its builder's for the asking.
				level.setBlockAndUpdate(NEW_BELL.below(), Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(NEW_BELL, Blocks.BELL.defaultBlockState());
				require(Ownership.mayClaim(player, level, NEW_BELL) == OwnershipMath.Verdict.NEEDS_TRUST, "a new bell in the village is anybody's: "
					+ Ownership.mayClaim(player, level, NEW_BELL));

				// Cheats on in a world of one: still a stranger to the village.
				s.getPlayerList().op(player.nameAndId());
				require(Ownership.isOperator(player), "the test player isn't an operator");
				LawActions.save(player, new SaveLawsPayload(BELL, -1, LAW, false, true));
				require(Laws.villageLaws(level, BELL) == null, "cheats took the village's bell in single player");
				s.getPlayerList().deop(player.nameAndId());
				// A builder in creative is not handed it either.
				player.setGameMode(GameType.CREATIVE);
				require(Ownership.mayClaim(player, level, BELL) != OwnershipMath.Verdict.ALLOWED, "creative was handed the village's bell");
				player.setGameMode(GameType.SURVIVAL);

				// One of us, yet short of the trust a bell takes (50 of 60): the screen says so, not "you are X, it takes X".
				VillageTrust.View granted = VillageTrust.grant(level, BELL, player, ConfigManager.get().trust.oneOfUsAt);
				require(granted != null && granted.step() == TrustMath.Step.ONE_OF_US, "grant didn't make the player One of us: " + granted);
				require(Ownership.mayClaim(player, level, BELL) == OwnershipMath.Verdict.NEEDS_TRUST, "50 trust took the bell");
				String reason = Ownership.lockedReason(player, level, BELL, null).getString();
				require(reason.contains(Integer.toString((int) config.claimTrustMin)) && !reason.contains("it takes One of us"), "the reason is: " + reason);
				VillageTrust.grant(level, BELL, player, 0.0);

				// A bell nobody meets at: the founder's at once.
				player.teleportTo(LONE_BELL.getX() + 0.5, LONE_BELL.getY(), LONE_BELL.getZ() + 1.5);
				LawActions.save(player, new SaveLawsPayload(LONE_BELL, -1, LAW, false, true));
				player.teleportTo(BELL.getX() + 0.5, BELL.getY(), BELL.getZ() - 1.5);
				VillageLaws lone = Laws.villageLaws(level, LONE_BELL);
				require(lone != null && lone.isOwner(player.getUUID()), "a bell with no villagers wasn't the founder's: " + lone);
				require(!FairTradeAdvancements.isDone(player, FairTradeAdvancements.BELL_GIVEN), "no elder handed that bell over, yet the advancement came");

				// Three friends of three: One of us, trust 60.
				for (UUID villager : id) {
					Affinity.setPoints(Arena.villager(s, villager), player.getUUID(), ConfigManager.get().affinity.cap);
				}

				// The elder away from the bell: it can't hand it over.
				Villager elder = Elders.loaded(level, BELL);
				require(elder != null, "the elder isn't loaded");
				elder.snapTo(CENTER.getX() + 30.5, CENTER.getY(), CENTER.getZ() + 0.5);
				require(Ownership.mayClaim(player, level, BELL) == OwnershipMath.Verdict.NEEDS_ELDER, "the bell was handed over without the elder: "
					+ Ownership.mayClaim(player, level, BELL));
				elder.snapTo(BELL.getX() + 1.5, BELL.getY(), BELL.getZ() + 0.5);

				LawActions.save(player, new SaveLawsPayload(BELL, -1, LAW, false, true));
				VillageLaws laws = Laws.villageLaws(level, BELL);
				require(laws != null && laws.isOwner(player.getUUID()) && laws.schedule().equals(LAW), "One of us didn't get the bell: " + laws);
				require(FairTradeAdvancements.isDone(player, FairTradeAdvancements.BELL_GIVEN), "the elder handed the bell over without the advancement");
			});

			// "~ ~ ~" of somebody standing on the bell is the block above it.
			server.runCommand("fairtrade laws clear " + BELL.getX() + " " + (BELL.getY() + 1) + " " + BELL.getZ());
			context.waitTicks(5);
			server.runOnServer(s -> require(Laws.villageLaws(s.overworld(), BELL) == null, "the command didn't find the bell under the position it was given"));
			server.runOnServer(s -> oldKeepers(s.overworld(), player(s)));
			keptBell(context, server);
			calledElder(context, server, config, id);
		} finally {
			config.solo = solo;
			config.elderRadius = radius;
		}
	}

	/**
	 * A world from an older version: the owner of a bell is One of us to its village from the start, a council member a
	 * regular. A bell taken now gives no such start.
	 */
	private static void oldKeepers(ServerLevel level, ServerPlayer player) {
		FairTradeConfig.Trust trust = ConfigManager.get().trust;
		UUID member = UUID.randomUUID();
		level.setBlockAndUpdate(OLD_BELL.below(), Blocks.STONE.defaultBlockState());
		level.setBlockAndUpdate(OLD_BELL, Blocks.BELL.defaultBlockState());
		// As an older version left it: laws on the bell, no village memory yet.
		trust.enabled = false;
		Laws.setVillageLaws(level, OLD_BELL, new VillageLaws(LAW, Optional.of(player.getUUID()), player.getScoreboardName(),
			List.of(new VillageLaws.Member(member, "Alex")), true));
		trust.enabled = true;
		VillageTrust.View owner = VillageTrust.view(level, OLD_BELL, player);
		require(owner != null && owner.step() == TrustMath.Step.ONE_OF_US, "the old owner starts as " + owner);
		require(owner.standing().floor() == trust.oneOfUsAt, "the old owner's floor is " + owner.standing().floor());
		VillageTrust.View council = VillageTrust.refresh(level, OLD_BELL, member, null, null);
		require(council != null && council.step() == TrustMath.Step.REGULAR, "the old council member starts as " + council);

		// A bell taken after the village began to keep standings, here by laws set at once on a new one.
		level.setBlockAndUpdate(NEW_BELL.below(), Blocks.STONE.defaultBlockState());
		level.setBlockAndUpdate(NEW_BELL, Blocks.BELL.defaultBlockState());
		Laws.setVillageLaws(level, NEW_BELL, new VillageLaws(LAW, Optional.of(player.getUUID()), player.getScoreboardName()));
		VillageTrust.View taken = VillageTrust.view(level, NEW_BELL, player);
		require(taken != null && taken.standing().floor() == 0.0, "a bell just taken gave a start: " + taken);
		// Nor did the bells taken in this world: the founder's and the one the elder handed over.
		require(VillageTrust.view(level, LONE_BELL, player).standing().floor() == 0.0, "the founder was given a start");
		require(VillageTrust.view(level, BELL, player).standing().floor() == 0.0, "the new owner was given a start");
	}

	/**
	 * Another player's bell makes no way under the player's blows, nor does the block it stands on, on the server and on
	 * the client alike; a member of its council breaks it.
	 */
	private static void keptBell(ClientGameTestContext context, TestServerContext server) {
		UUID other = UUID.randomUUID();
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			Laws.setVillageLaws(level, OLD_BELL, new VillageLaws(LAW, Optional.of(other), "Alex"));
			for (BlockPos pos : new BlockPos[] {OLD_BELL, OLD_BELL.below()}) {
				require(level.getBlockState(pos).getDestroyProgress(player, level, pos) == 0.0F, "another's bell gives way at " + pos);
				require(!LawActions.canBreak(level, player, pos, level.getBlockState(pos), level.getBlockEntity(pos)), "another's bell may be broken at " + pos);
			}
		});
		context.waitTicks(5);
		require(clientProgress(context, OLD_BELL) == 0.0F && clientProgress(context, OLD_BELL.below()) == 0.0F, "the client breaks another's bell");

		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			Laws.setVillageLaws(level, OLD_BELL, new VillageLaws(LAW, Optional.of(other), "Alex",
				List.of(new VillageLaws.Member(player.getUUID(), player.getScoreboardName())), true));
			require(level.getBlockState(OLD_BELL).getDestroyProgress(player, level, OLD_BELL) > 0.0F, "a council member can't break the bell");
		});
		context.waitTicks(5);
		require(clientProgress(context, OLD_BELL) > 0.0F, "the client holds the bell against a council member");
		// Given up, it is anybody's again.
		server.runOnServer(s -> Laws.setVillageLaws(s.overworld(), OLD_BELL, null));
		context.waitTicks(5);
		require(clientProgress(context, OLD_BELL) > 0.0F, "the client holds a free bell");
	}

	private static float clientProgress(ClientGameTestContext context, BlockPos pos) {
		return context.computeOnClient(mc -> mc.level.getBlockState(pos).getDestroyProgress(mc.player, mc.level, pos));
	}

	/**
	 * The elder away from the free bell: the screen offers to call it, it walks over and hands the bell to the player. The
	 * screen of the owned bell offers the elder's slate.
	 */
	private static void calledElder(ClientGameTestContext context, TestServerContext server, FairTradeConfig.Ownership config, UUID[] id) {
		config.elderRadius = 4;
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			Villager elder = Elders.loaded(level, BELL);
			require(elder != null, "the elder isn't loaded");
			for (UUID villager : id) {
				Affinity.setPoints(Arena.villager(s, villager), player.getUUID(), ConfigManager.get().affinity.cap);
			}

			elder.snapTo(CENTER.getX() - 5.5, CENTER.getY(), CENTER.getZ() - 5.5);
			elder.setNoAi(false);
			require(Ownership.mayClaim(player, level, BELL) == OwnershipMath.Verdict.NEEDS_ELDER, "no need to call the elder: "
				+ Ownership.mayClaim(player, level, BELL));
			require(LawActions.openBell(player, BELL), "the bell screen didn't open");
		});
		LawsScreenPayload screen = waitForLaws(context);
		require(screen.rights().call() && screen.rights().slate() && !screen.rights().canEdit(), "the screen of the free bell offers " + screen.rights());
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_laws_call_elder");
		context.runOnClient(mc -> ((LawsScreen) mc.gui.screen()).callElder());

		boolean[] owned = new boolean[1];
		boolean[] glowed = new boolean[1];
		for (int waited = 0; !owned[0]; waited += 10) {
			require(waited < 600, "the called elder didn't hand the bell over");
			context.waitTicks(10);
			server.runOnServer(s -> {
				VillageLaws laws = Laws.villageLaws(s.overworld(), BELL);
				owned[0] = laws != null && laws.isOwner(player(s).getUUID());
				Villager coming = Elders.loaded(s.overworld(), BELL);
				glowed[0] |= coming != null && coming.hasEffect(MobEffects.GLOWING);
			});
		}

		require(glowed[0], "the elder didn't glow on its way");
		// It stays by the bell for the ceremony, facing the player, then goes.
		server.runOnServer(s -> require(ElderCall.ceremony(s.overworld(), BELL), "no ceremony after the bell was handed over"));
		context.waitTicks(40);
		server.runOnServer(s -> {
			Villager elder = Elders.loaded(s.overworld(), BELL);
			require(elder != null && elder.blockPosition().closerThan(BELL, 6.0), "the elder left in the middle of the ceremony");
		});
		context.waitTicks(20 * (config.ceremonySeconds + 2));
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			require(!ElderCall.ceremony(level, BELL), "the ceremony goes on");
			require(!ElderCall.coming(level, BELL), "the call goes on after the bell was handed over");
			Villager elder = Elders.loaded(level, BELL);
			require(elder != null && elder.blockPosition().closerThan(BELL, 6.0), "the elder handed the bell over from " + elder);
			require(LawActions.openBell(player(s), BELL), "the bell screen didn't open");
		});
		LawsScreenPayload after = waitForLaws(context);
		require(!after.rights().call() && after.rights().slate() && after.rights().canEdit(), "the screen of the owned bell offers " + after.rights());
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_laws_elder_button");
		context.runOnClient(mc -> ((LawsScreen) mc.gui.screen()).elderSlate());
		for (int waited = 0; !context.computeOnClient(mc -> mc.gui.screen() instanceof ElderSlateScreen); waited += 2) {
			require(waited < 100, "the elder's slate didn't open from the bell screen");
			context.waitTicks(2);
		}

		context.runOnClient(mc -> mc.gui.setScreen(null));
	}

	private static LawsScreenPayload waitForLaws(ClientGameTestContext context) {
		for (int waited = 0; !context.computeOnClient(mc -> mc.gui.screen() instanceof LawsScreen); waited += 2) {
			require(waited < 100, "the laws screen didn't open");
			context.waitTicks(2);
		}

		return context.computeOnClient(mc -> ((LawsScreen) mc.gui.screen()).data());
	}
}
