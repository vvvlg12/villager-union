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
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/**
 * Taking a village's bell, with the server's rule (ownership.solo FULL): a stranger may neither save the laws of a free
 * village bell nor break it; One of us with trust enough may, once the elder is by the bell, and then owns it. A bell
 * with no villagers is the founder's at once. Cheats in a world of one pass nothing; creative may still take a bell
 * down. A bell command pointed at the block above the bell finds the bell. The keepers of a bell from an older version
 * start trusted; an elder away from a free bell is called from the bell screen and walks over to hand it over.
 */
public class OwnershipTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 3800);
	private static final BlockPos BELL = CENTER.offset(0, 0, 3);
	/** A bell nobody meets at, far enough not to be the village's. */
	private static final BlockPos LONE_BELL = CENTER.offset(-7, 0, -7);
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
				require(!LawActions.canBreak(level, player, BELL, level.getBlockState(BELL), level.getBlockEntity(BELL)), "a stranger may break the village's bell");
				require(BellProtection.isProtected(level, BELL, level.getBlockState(BELL)) == ConfigManager.get().laws.explosionProofOwnedBells,
					"the village's bell isn't guarded against explosions like an owned one");

				// Cheats on in a world of one: still a stranger to the village.
				s.getPlayerList().op(player.nameAndId());
				require(Ownership.isOperator(player), "the test player isn't an operator");
				LawActions.save(player, new SaveLawsPayload(BELL, -1, LAW, false, true));
				require(Laws.villageLaws(level, BELL) == null, "cheats took the village's bell in single player");
				require(!LawActions.canBreak(level, player, BELL, level.getBlockState(BELL), level.getBlockEntity(BELL)),
					"cheats broke the village's bell in single player");
				s.getPlayerList().deop(player.nameAndId());
				// A builder in creative may take it down, but not take it over.
				player.setGameMode(GameType.CREATIVE);
				require(LawActions.canBreak(level, player, BELL, level.getBlockState(BELL), level.getBlockEntity(BELL)), "creative may not take the bell down");
				require(Ownership.mayClaim(player, level, BELL) != OwnershipMath.Verdict.ALLOWED, "creative was handed the village's bell");
				player.setGameMode(GameType.SURVIVAL);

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
				require(LawActions.canBreak(level, player, BELL, level.getBlockState(BELL), level.getBlockEntity(BELL)), "one of the village's own may not break its bell");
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
		for (int waited = 0; !owned[0]; waited += 10) {
			require(waited < 600, "the called elder didn't hand the bell over");
			context.waitTicks(10);
			server.runOnServer(s -> {
				VillageLaws laws = Laws.villageLaws(s.overworld(), BELL);
				owned[0] = laws != null && laws.isOwner(player(s).getUUID());
			});
		}

		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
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
