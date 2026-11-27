package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.jobsite.DecorProtection;
import com.vvvlg.fairtrade.jobsite.JobSite;
import com.vvvlg.fairtrade.jobsite.JobSites;
import com.vvvlg.fairtrade.jobsite.LedgerBinding;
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
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;

/**
 * Workstations in a shop's decoration and sending villagers with the ledger:
 * <ul>
 * <li>a barrel next to a working librarian (its storage) is not taken by a jobless villager; with the setting off
 * it is (the villager becomes a fisherman there);</li>
 * <li>Shift+right-click with the ledger, through real client input, on such a barrel and then on a jobless villager:
 * it becomes a fisherman there, bound to it;</li>
 * <li>a lectern the player placed is theirs; a librarian that has traded moves to it with its offers, and refuses a
 * barrel (another profession); doing it again for the villager working there unbinds it;</li>
 * <li>a bound villager that dies frees its workstation;</li>
 * <li>two shops side by side don't share decoration: bookshelves count for the nearer one.</li>
 * </ul>
 */
public class JobSitesTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 0);
	private static final BlockPos BELL = CENTER.offset(0, 0, 8);
	private static final BlockPos LECTERN = CENTER.offset(-4, 0, 0);
	/** The librarian's storage (librarian rule: chests or barrels within 4 blocks). */
	private static final BlockPos BARREL = LECTERN.offset(0, 0, 2);
	private static final BlockPos SECOND_BARREL = LECTERN.offset(0, 0, -2);
	private static final BlockPos THIRD_BARREL = LECTERN.offset(-2, 0, 0);
	private static final BlockPos NEW_LECTERN = CENTER.offset(6, 0, 0);

	private UUID librarianId;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 16, false);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				level.setBlockAndUpdate(LECTERN, Blocks.LECTERN.defaultBlockState());
				for (BlockPos barrel : new BlockPos[] {BARREL, SECOND_BARREL, THIRD_BARREL}) {
					level.setBlockAndUpdate(barrel, Blocks.BARREL.defaultBlockState());
				}
			});
			server.runCommand("gamemode survival @a");
			server.runCommand("tp @a 0.5 200 -6.5 0 20");
			context.waitTicks(20);
			server.runOnServer(s -> this.librarianId = Arena.spawnVillager(s.overworld(), -3.5, 200, 1.5, VillagerProfession.LIBRARIAN,
				LECTERN, PoiTypes.LIBRARIAN, true).getUUID());

			this.decorStaysFree(context, server);
			this.ledgerSendsVillager(context, server);
			this.librarianMoves(context, server);
			this.sharedDecoration(server);
			this.ownKindIsNoDecoration(server);
			System.out.println("[fairtrade] job sites: decoration kept, ledger sent a villager, a librarian moved with its offers, neighbours share no decoration");
		}
	}

	/** A jobless villager next to the librarian's barrel leaves it alone; with protection off it takes it. */
	private void decorStaysFree(ClientGameTestContext context, TestServerContext server) {
		UUID jobless = this.spawnJobless(server, -2.5, 3.5, false);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			require(DecorProtection.decorOf(level, BARREL).equals(Optional.of(LECTERN)), "the barrel is not the librarian's decoration");
			require(!JobSites.mayAcquire(level, Arena.villager(s, jobless), BARREL), "a jobless villager may take the librarian's barrel");
		});
		context.waitTicks(400);
		server.runOnServer(s -> {
			Villager villager = Arena.villager(s, jobless);
			require(villager.getVillagerData().profession().is(VillagerProfession.NONE), "the jobless villager took a job: " + villager.getVillagerData().profession());
			require(isFree(s.overworld(), BARREL), "the librarian's barrel was taken");
		});

		ConfigManager.get().shops.protectDecor = false;
		try {
			this.waitFor(context, server, 800, s -> Arena.villager(s, jobless).getVillagerData().profession().is(VillagerProfession.FISHERMAN),
				"with protection off the jobless villager did not take the barrel");
		} finally {
			ConfigManager.get().shops.protectDecor = true;
		}

		server.runOnServer(s -> Arena.villager(s, jobless).discard());
		context.waitTicks(5);
	}

	/** Shift+right-click on the second barrel, then on a jobless villager: it works there, bound to it. */
	private void ledgerSendsVillager(ClientGameTestContext context, TestServerContext server) {
		// Within reach of both: 4.5 blocks for blocks, 3 for villagers in survival.
		UUID jobless = this.spawnJobless(server, -0.5, -3.5, true);
		server.runCommand("give @a fairtrade:ledger");
		server.runCommand("tp @a -2.5 200 -4.5 0 20");
		context.waitTicks(10);
		context.getInput().holdKey(options -> options.keyShift);
		context.waitTicks(2);
		context.getInput().lookAt(SECOND_BARREL);
		context.waitTicks(2);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(5);
		server.runOnServer(s -> require(SECOND_BARREL.equals(LedgerBinding.selected(player(s))), "Shift+right-click did not select the barrel"));
		context.getInput().lookAt(BlockPos.containing(-0.5, 201.5, -3.5));
		context.waitTicks(2);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(5);
		context.getInput().releaseKey(options -> options.keyShift);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			Villager villager = Arena.villager(s, jobless);
			require(villager.getVillagerData().profession().is(VillagerProfession.FISHERMAN), "the sent villager is no fisherman: " + villager.getVillagerData().profession());
			require(jobSite(villager).equals(Optional.of(GlobalPos.of(level.dimension(), SECOND_BARREL))), "the sent villager's job site: " + jobSite(villager));
			JobSite site = JobSites.get(level, SECOND_BARREL);
			require(site != null && site.isBoundTo(jobless), "the barrel is not bound to the sent villager: " + site);
			villager.setNoAi(false);
		});
		context.takeScreenshot("fairtrade_ledger_sent");

		// With its brain running it keeps the job, then its death frees the barrel.
		context.waitTicks(100);
		server.runOnServer(s -> {
			Villager villager = Arena.villager(s, jobless);
			require(jobSite(villager).isPresent(), "the sent villager dropped its job");
			villager.kill(s.overworld());
		});
		context.waitTicks(5);
		server.runOnServer(s -> {
			JobSite site = JobSites.get(s.overworld(), SECOND_BARREL);
			require(site == null || site.bound().isEmpty(), "a dead villager still holds its workstation: " + site);
		});
	}

	/**
	 * The player places a lectern (theirs) and sends the librarian, which has traded, over: it keeps its offers.
	 * A barrel is refused (it would have to become a fisherman). Sending it again where it works unbinds it.
	 */
	private void librarianMoves(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("clear @a");
		server.runCommand("give @a minecraft:lectern");
		server.runCommand("give @a fairtrade:ledger");
		server.runCommand("tp @a 6.5 200 -1.5 0 40");
		context.waitTicks(10);
		context.getInput().lookAt(NEW_LECTERN.below());
		context.waitTicks(2);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(5);
		String offersBefore = server.computeOnServer(s -> {
			ServerLevel level = s.overworld();
			require(level.getBlockState(NEW_LECTERN).is(Blocks.LECTERN), "the lectern was not placed: " + level.getBlockState(NEW_LECTERN));
			JobSite site = JobSites.get(level, NEW_LECTERN);
			require(site != null && site.isOwner(player(s).getUUID()), "the placed lectern is not the player's: " + site);
			Villager librarian = Arena.villager(s, this.librarianId);
			librarian.setVillagerXp(10);
			return offers(librarian);
		});

		// Select with the ledger (second hotbar slot), then send the librarian.
		context.getInput().pressKey(options -> options.keyHotbarSlots[1]);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			LedgerBinding.select(player(s), level, NEW_LECTERN);
			LedgerBinding.bind(player(s), Arena.villager(s, this.librarianId));
		});
		context.waitTicks(5);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			Villager librarian = Arena.villager(s, this.librarianId);
			require(jobSite(librarian).equals(Optional.of(GlobalPos.of(level.dimension(), NEW_LECTERN))), "the librarian did not move: " + jobSite(librarian));
			require(librarian.getVillagerData().profession().is(VillagerProfession.LIBRARIAN), "the librarian changed profession");
			require(offers(librarian).equals(offersBefore), "the librarian's offers changed:\n" + offersBefore + "\n" + offers(librarian));
			require(isFree(level, LECTERN), "the old lectern was not freed");

			// Another profession's workstation: refused, it stays where it is.
			LedgerBinding.select(player(s), level, THIRD_BARREL);
			LedgerBinding.bind(player(s), librarian);
			require(jobSite(librarian).equals(Optional.of(GlobalPos.of(level.dimension(), NEW_LECTERN))), "a librarian that traded became a fisherman");

			// Again where it works: unbinds.
			LedgerBinding.select(player(s), level, NEW_LECTERN);
			LedgerBinding.bind(player(s), librarian);
			JobSite site = JobSites.get(level, NEW_LECTERN);
			require(site != null && site.bound().isEmpty() && site.isOwner(player(s).getUUID()), "sending it again did not unbind it: " + site);
		});
	}

	/**
	 * Two librarians four blocks apart, a wall of 12 bookshelves next to the first: the library counts for the
	 * nearer shop only, so the second doesn't get a store out of its neighbour's bookshelves.
	 */
	private void sharedDecoration(TestServerContext server) {
		BlockPos first = CENTER.offset(-2, 0, 12);
		BlockPos second = CENTER.offset(2, 0, 12);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			level.setBlockAndUpdate(first, Blocks.LECTERN.defaultBlockState());
			level.setBlockAndUpdate(second, Blocks.LECTERN.defaultBlockState());
			for (int z = 11; z <= 13; z++) {
				for (int y = 0; y <= 3; y++) {
					level.setBlockAndUpdate(CENTER.offset(-1, y, z), Blocks.BOOKSHELF.defaultBlockState());
				}
			}

			Arena.spawnVillager(level, first.getX() + 0.5, 200, first.getZ() - 0.5, VillagerProfession.LIBRARIAN, first, PoiTypes.LIBRARIAN, true);
			Arena.spawnVillager(level, second.getX() + 0.5, 200, second.getZ() - 0.5, VillagerProfession.LIBRARIAN, second, PoiTypes.LIBRARIAN, true);
			Holder<VillagerProfession> librarian = level.registryAccess().lookupOrThrow(Registries.VILLAGER_PROFESSION).getOrThrow(VillagerProfession.LIBRARIAN);
			require(library(ShopEvaluator.evaluate(level, first, librarian)), "the bookshelves next to the first librarian don't count for it");
			require(!library(ShopEvaluator.evaluate(level, second, librarian)), "the second librarian counted its neighbour's bookshelves");
		});
	}

	/**
	 * Found in the 0.4.2 review: a fisherman's rule counts barrels, its own workstation, as decoration, so a second
	 * barrel by its shop was kept from the next fisherman. A workstation of the shop's own kind is a place of work.
	 */
	private void ownKindIsNoDecoration(TestServerContext server) {
		BlockPos first = CENTER.offset(10, 0, -10);
		BlockPos second = first.offset(0, 0, 2);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			level.setBlockAndUpdate(first, Blocks.BARREL.defaultBlockState());
			level.setBlockAndUpdate(second, Blocks.BARREL.defaultBlockState());
			Arena.spawnVillager(level, first.getX() + 0.5, 200, first.getZ() - 0.5, VillagerProfession.FISHERMAN, first, PoiTypes.FISHERMAN, true);
			require(DecorProtection.decorOf(level, second).isEmpty(), "the fisherman keeps the second barrel as decoration");
			Holder<VillagerProfession> fisherman = level.registryAccess().lookupOrThrow(Registries.VILLAGER_PROFESSION).getOrThrow(VillagerProfession.FISHERMAN);
			require(DecorProtection.protectedIn(level, ShopEvaluator.evaluate(level, first, fisherman)) == 0, "the fisherman's shop protects a barrel");
		});
	}

	private static boolean library(ShopEvaluation shop) {
		return shop.scored().stream()
			.filter(report -> report.condition() instanceof BlockCountCondition count && count.label().equals(Optional.of("fairtrade.label.library")))
			.allMatch(ShopEvaluation.Report::passed);
	}

	private UUID spawnJobless(TestServerContext server, double x, double z, boolean noAi) {
		return server.computeOnServer(s -> {
			ServerLevel level = s.overworld();
			Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
			require(villager != null, "villager not created");
			villager.snapTo(x, 200, z);
			villager.setNoAi(noAi);
			level.addFreshEntity(villager);
			villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
			return villager.getUUID();
		});
	}

	private static Optional<GlobalPos> jobSite(Villager villager) {
		return villager.getBrain().getMemory(MemoryModuleType.JOB_SITE);
	}

	private static boolean isFree(ServerLevel level, BlockPos pos) {
		return level.getPoiManager().getInRange(type -> true, pos, 0, PoiManager.Occupancy.HAS_SPACE).anyMatch(poi -> poi.getPos().equals(pos));
	}

	private static String offers(Villager villager) {
		StringBuilder text = new StringBuilder();
		for (MerchantOffer offer : villager.getOffers()) {
			text.append(offer.getBaseCostA()).append(" -> ").append(offer.getResult()).append('\n');
		}

		return text.toString();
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
}
