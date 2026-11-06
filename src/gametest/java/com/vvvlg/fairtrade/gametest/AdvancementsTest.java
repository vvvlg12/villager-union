package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;

import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.client.speech.SpeechBubbles;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.speech.SpeechMode;
import com.vvvlg.fairtrade.speech.SpeechStyle;
import com.vvvlg.fairtrade.speech.SpeechVoice;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.UnionState;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Predicate;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.multiplayer.ClientAdvancements;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The "Bellringer" tab. Every advancement loads (its file parses, its conditions hold with the mod's items
 * registered) and is granted by its criterion; the one for being thanked three times counts up. The advancements the
 * other scenarios bring about are checked there, as they happen (RallyTest, EscalationTest, OrdersTest, ContractTest,
 * TradingScenariosTest, LawsTest, TabletTest, BlueprintsTest); here the thanks at the bell and a quiet week of trading.
 * On the way, for screenshots: the speech of thanks in a bubble over the giver's head, a rally's chant, and the tab.
 */
public class AdvancementsTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 1700);
	private static final BlockPos BELL = CENTER;
	private static final BlockPos LECTERN = CENTER.offset(-5, 0, -4);
	private static final BlockPos COMPOSTER = CENTER.offset(5, 0, -4);
	private static final BlockPos BREWING_STAND = CENTER.offset(-5, 0, 4);
	private static final BlockPos BLAST_FURNACE = CENTER.offset(5, 0, 4);

	private UUID librarianId;

	/** Fails unless the player has every one of the advancements; for the other scenarios too. */
	static void require(ServerPlayer player, Identifier... advancements) {
		for (Identifier advancement : advancements) {
			Arena.require(FairTradeAdvancements.isDone(player, advancement), "the advancement " + advancement + " wasn't granted");
		}
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		FairTradeConfig config = ConfigManager.get();
		int chantSeconds = config.rallies.chantSeconds;
		SpeechMode speech = config.client.speech;
		SpeechVoice voice = config.messages.speechStyle;
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			config.client.speech = SpeechMode.BUBBLES;
			// The bubbles of the speech of thanks and of the chants: villagers say their lines.
			config.messages.speechStyle = SpeechVoice.NORMAL;
			this.build(context, server);

			this.everyAdvancementLoads(server);
			if (Arena.runs("thanksAtTheBell")) {
				this.thanksAtTheBell(context, server);
			}
			config.rallies.chantSeconds = 2;
			if (Arena.runs("rallyChants")) {
				this.rallyChants(context, server);
			}
			if (Arena.runs("quietWeek")) {
				this.quietWeek(context, server);
			}
			if (Arena.runs("everyCriterionGrants")) {
				this.everyCriterionGrants(context, server);
			}
			this.theTab(context);
		} finally {
			config.rallies.chantSeconds = chantSeconds;
			config.client.speech = speech;
			config.messages.speechStyle = voice;
		}
	}

	private void build(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			Arena.build(level, CENTER, 12, true);
			level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
			level.setBlockAndUpdate(LECTERN, Blocks.LECTERN.defaultBlockState());
			level.setBlockAndUpdate(COMPOSTER, Blocks.COMPOSTER.defaultBlockState());
			level.setBlockAndUpdate(BREWING_STAND, Blocks.BREWING_STAND.defaultBlockState());
			level.setBlockAndUpdate(BLAST_FURNACE, Blocks.BLAST_FURNACE.defaultBlockState());
		});
		server.runCommand(String.format(Locale.ROOT, "tp @a %d %d %d", BELL.getX(), BELL.getY(), BELL.getZ() + 6));
		context.waitTicks(5);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			this.librarianId = villager(level, LECTERN.east(), VillagerProfession.LIBRARIAN, LECTERN, PoiTypes.LIBRARIAN);
			villager(level, COMPOSTER.west(), VillagerProfession.FARMER, COMPOSTER, PoiTypes.FARMER);
			villager(level, BREWING_STAND.east(), VillagerProfession.CLERIC, BREWING_STAND, PoiTypes.CLERIC);
			villager(level, BLAST_FURNACE.west(), VillagerProfession.ARMORER, BLAST_FURNACE, PoiTypes.ARMORER);
		});
		context.waitTicks(20);
	}

	private static UUID villager(ServerLevel level, BlockPos at, ResourceKey<VillagerProfession> profession, BlockPos jobSite, ResourceKey<PoiType> poi) {
		Villager villager = Arena.spawnVillager(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, profession, jobSite, poi, false);
		villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
		return villager.getUUID();
	}

	/** Every advancement of the tab is there: its file parsed, its icon's item registered. */
	private void everyAdvancementLoads(TestServerContext server) {
		server.runOnServer(s -> {
			Arena.require(s.getAdvancements().get(FairTradeAdvancements.ROOT) != null, "the tab's root didn't load");
			for (Identifier id : FairTradeAdvancements.ALL) {
				Arena.require(s.getAdvancements().get(id) != null, "the advancement " + id + " didn't load");
			}
		});
	}

	/**
	 * The village gathers to thank the player; the villager nearest them comes up and says its speech, a bubble over
	 * its head for each line; the gift given, the player has the advancement, and one of three towards the challenge.
	 */
	private void thanksAtTheBell(ClientGameTestContext context, TestServerContext server) {
		server.runCommand(String.format(Locale.ROOT, "fairtrade rally %d %d %d thanks @p", BELL.getX(), BELL.getY(), BELL.getZ()));
		server.runOnServer(s -> player(s).teleportTo(BELL.getX() + 0.5, BELL.getY(), BELL.getZ() + 3.5));
		for (int waited = 0; !context.computeOnClient(mc -> SpeechBubbles.showing().contains(SpeechStyle.Look.SAY)); waited += 5) {
			Arena.require(waited < 20 * 60, "no villager said its speech of thanks in a bubble");
			context.waitTicks(5);
		}

		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			Villager giver = s.overworld().getEntitiesOfClass(Villager.class, new AABB(player.blockPosition()).inflate(4.0), Villager::isAlive).stream()
				.min(Comparator.comparingDouble(villager -> villager.distanceToSqr(player)))
				.orElseThrow(() -> new AssertionError("no villager came up with the speech"));
			player.lookAt(EntityAnchorArgument.Anchor.EYES, giver.getEyePosition().add(0.0, 0.8, 0.0));
		});
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
		context.waitTicks(5);
		context.takeScreenshot("fairtrade_speech_bubble");

		this.waitFor(context, server, 20 * 40, s -> FairTradeAdvancements.isDone(player(s), FairTradeAdvancements.THANKED), "the gift given, no advancement");
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			AdvancementHolder thrice = s.getAdvancements().get(FairTradeAdvancements.THREE_THANKS);
			AdvancementProgress progress = player.getAdvancements().getOrStartProgress(thrice);
			int done = 0;
			for (String criterion : progress.getCompletedCriteria()) {
				done++;
			}

			Arena.require(!progress.isDone() && done == 1, "one thanks isn't one of three towards the challenge: " + done);
		});
	}

	/** A rally: the villagers gather at the bell and chant, now and then in chorus, in big red bubbles. */
	private void rallyChants(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("time set 3000");
		// Something that can't be put right (a killing), or the rally is over the moment it starts: nobody is locked up here.
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			UnionState state = Union.at(level, BELL);
			Arena.require(state != null, "no bell");
			Union.STATE.set(level.getBlockEntity(BELL), state.withGrievance(player.getUUID(), new UnionState.Grievance(player.getScoreboardName(), 20,
				java.util.Set.of(UnionState.Reason.KILLING), state.day(), 0, 0L)));
		});
		server.runCommand(String.format(Locale.ROOT, "fairtrade rally %d %d %d start @p", BELL.getX(), BELL.getY(), BELL.getZ()));
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			player.teleportTo(BELL.getX() + 0.5, BELL.getY(), BELL.getZ() + 7.5);
			player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(BELL).add(0.0, 1.0, 0.0));
		});
		for (int waited = 0; !context.computeOnClient(mc -> SpeechBubbles.showing().contains(SpeechStyle.Look.CHANT)); waited += 5) {
			Arena.require(waited < 20 * 60, "the rally never chanted");
			context.waitTicks(5);
		}

		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
		context.waitTicks(10);
		context.takeScreenshot("fairtrade_rally_chant");
		server.runOnServer(s -> {
			Union.stop(s.overworld(), BELL);
			Union.forgive(s.overworld(), BELL, player(s).getUUID());
		});
		context.waitTicks(20);
	}

	/** Trading with the village a week with nothing held against the player: the challenge. */
	private void quietWeek(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			Union.onTradeCompleted(Arena.villager(s, this.librarianId), s.overworld(), player);
			Arena.require(!FairTradeAdvancements.isDone(player, FairTradeAdvancements.QUIET_WEEK), "the quiet week granted on the first day");
		});
		server.runCommand("time add 168000");
		context.waitTicks(60);
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			Union.onTradeCompleted(Arena.villager(s, this.librarianId), s.overworld(), player);
			require(player, FairTradeAdvancements.QUIET_WEEK);
		});
	}

	/**
	 * Each advancement given as the code gives it (its criterion's name right), the union tablet's by having one, the
	 * thrice-thanked one a time at a time.
	 */
	private void everyCriterionGrants(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			player.getInventory().add(new ItemStack(FairTradeContent.unionTablet()));
			for (Identifier id : FairTradeAdvancements.ALL) {
				if (!id.equals(FairTradeAdvancements.UNION_TABLET) && !id.equals(FairTradeAdvancements.THREE_THANKS)) {
					FairTradeAdvancements.award(player, id);
				}
			}

			FairTradeAdvancements.awardNext(player, FairTradeAdvancements.THREE_THANKS);
			Arena.require(!FairTradeAdvancements.isDone(player, FairTradeAdvancements.THREE_THANKS), "thanked twice made the challenge");
			FairTradeAdvancements.awardNext(player, FairTradeAdvancements.THREE_THANKS);
		});
		context.waitTicks(5);
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			List<Identifier> missing = FairTradeAdvancements.ALL.stream().filter(id -> !FairTradeAdvancements.isDone(player, id)).toList();
			Arena.require(missing.isEmpty(), "not granted: " + missing);
		});
	}

	/** The tab, every advancement of it done. */
	private void theTab(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.gui.setScreen(new AdvancementsScreen(mc.player.connection.getAdvancements())));
		context.waitTicks(5);
		context.runOnClient(mc -> {
			ClientAdvancements advancements = mc.player.connection.getAdvancements();
			advancements.setSelectedTab(advancements.get(FairTradeAdvancements.ROOT), true);
		});
		context.waitTicks(5);
		context.takeScreenshot("fairtrade_advancements");
		context.runOnClient(mc -> mc.gui.setScreen(null));
	}

	private void waitFor(ClientGameTestContext context, TestServerContext server, int maxTicks, Predicate<MinecraftServer> condition, String failure) {
		for (int waited = 0; !server.computeOnServer(condition::test); waited += 5) {
			Arena.require(waited < maxTicks, failure);
			context.waitTicks(5);
		}
	}
}
