package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.contract.Contracts;
import com.vvvlg.fairtrade.contract.Employment;

import java.util.Locale;
import java.util.UUID;
import java.util.function.Predicate;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * The labor contract with a real client and a villager with AI: payment, hiring with a real right-click, a novice
 * keeping its profession on the road, teleporting after the employer, no boats, a new workstation ending the
 * contract, and cancelling it.
 */
public class ContractTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 0);
	private static final BlockPos OLD_LECTERN = CENTER.offset(0, 0, 1);
	private static final BlockPos NEW_LECTERN = new BlockPos(32, 200, -9);

	private UUID villagerId;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 40, false);
				level.setBlockAndUpdate(OLD_LECTERN, Blocks.LECTERN.defaultBlockState());
				level.setBlockAndUpdate(CENTER.offset(8, 0, 0), Blocks.BELL.defaultBlockState());
			});
			server.runCommand("gamemode survival @a");
			server.runCommand("tp @a 0.5 200 -2.5 0 0");
			context.waitTicks(20);
			server.runOnServer(s -> {
				// A novice without experience: vanilla would fire it as soon as it has no job site.
				Villager villager = Arena.spawnVillager(s.overworld(), 0.5, 200, 0.5, VillagerProfession.LIBRARIAN, OLD_LECTERN, PoiTypes.LIBRARIAN, false);
				villager.setVillagerXp(0);
				this.villagerId = villager.getUUID();
			});
			server.runCommand("clear @a");
			server.runCommand("give @a fairtrade:labor_contract 3");
			context.waitTicks(5);

			this.cannotPay(context, server);
			this.hire(context, server);
			this.keepsProfession(context, server);
			this.teleports(context, server);
			this.noBoats(server);
			this.follows(context, server);
			this.newWorkstation(context, server);
			this.cancel(context, server);
		}
	}

	private void cannotPay(ClientGameTestContext context, TestServerContext server) {
		this.clickVillager(context, server);
		server.runOnServer(s -> {
			require(!Contracts.isHired(this.villager(s)), "hired without paying the signing bonus");
			require(emeralds(s) == 0, "emeralds appeared from nowhere");
			require(contracts(s) == 3, "a contract was used up although the signing failed");
		});
	}

	private void hire(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("give @a minecraft:emerald 5");
		context.waitTicks(2);
		this.clickVillager(context, server);
		context.takeScreenshot("fairtrade_contract_signed");
		server.runOnServer(s -> {
			Villager villager = this.villager(s);
			ServerPlayer player = player(s);
			Employment employment = Contracts.employment(villager);
			require(employment != null && employment.employer().equals(player.getUUID()), "the villager was not hired by the player");
			AdvancementsTest.require(player, FairTradeAdvancements.HIRED_HAND);
			require(employment.formerJobSite().map(site -> site.pos().equals(OLD_LECTERN)).orElse(false), "former job site not remembered");
			require(villager.getBrain().getMemory(MemoryModuleType.JOB_SITE).isEmpty(), "the hired villager kept its job site");
			require(this.lecternIsFree(s.overworld(), OLD_LECTERN), "the old lectern is still claimed");
			// Novice: signing bonus 1.
			require(emeralds(s) == 4, "signing bonus not paid: " + emeralds(s) + " emeralds left");
			require(contracts(s) == 2, "the contract was not used up");
		});
	}

	/** The employer stands right next to the old lectern: the villager neither takes it back nor loses its trade. */
	private void keepsProfession(ClientGameTestContext context, TestServerContext server) {
		context.waitTicks(300);
		server.runOnServer(s -> {
			Villager villager = this.villager(s);
			require(villager.getVillagerData().profession().is(VillagerProfession.LIBRARIAN), "the hired novice lost its profession");
			require(!villager.getOffers().isEmpty(), "the hired novice lost its offers");
			require(Contracts.isHired(villager), "the contract ended on its own");
			require(villager.getBrain().getMemory(MemoryModuleType.JOB_SITE).isEmpty(), "the hired villager took its old lectern back");
			require(this.lecternIsFree(s.overworld(), OLD_LECTERN), "the old lectern is claimed while the villager is hired");
		});
	}

	private void teleports(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("tp @a 30.5 200 0.5");
		int ticks = this.waitFor(context, server, 200, s -> this.villager(s).distanceTo(player(s)) <= 6.0,
			"the hired villager did not come after its employer 30 blocks away");
		System.out.println("[fairtrade] contract: villager caught up 30 blocks in " + ticks + " ticks");
		context.takeScreenshot("fairtrade_contract_teleport");
	}

	private void noBoats(TestServerContext server) {
		server.runOnServer(s -> {
			Villager villager = this.villager(s);
			Boat boat = EntityTypes.OAK_BOAT.create(s.overworld(), EntitySpawnReason.COMMAND);
			require(boat != null, "boat not created");
			boat.snapTo(villager.getX(), villager.getY(), villager.getZ());
			s.overworld().addFreshEntity(boat);
			require(!villager.startRiding(boat, false, true), "a hired villager boarded a boat");
			require(!villager.isPassenger(), "a hired villager sits in a boat");
			boat.discard();
		});
	}

	private void follows(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("tp @a 30.5 200 -9.5");
		int ticks = this.waitFor(context, server, 400, s -> this.villager(s).distanceTo(player(s)) <= 4.5,
			"the hired villager did not walk after its employer");
		System.out.println("[fairtrade] contract: villager walked 10 blocks in " + ticks + " ticks");
	}

	/** A free lectern next to the employer: the villager takes it and the contract is fulfilled. */
	private void newWorkstation(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> s.overworld().setBlockAndUpdate(NEW_LECTERN, Blocks.LECTERN.defaultBlockState()));
		int ticks = this.waitFor(context, server, 1200, s -> !Contracts.isHired(this.villager(s)),
			"the hired villager did not take the new lectern");
		System.out.println("[fairtrade] contract: new lectern taken after " + ticks + " ticks");
		context.takeScreenshot("fairtrade_contract_new_lectern");
		server.runOnServer(s -> {
			Villager villager = this.villager(s);
			GlobalPos site = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE).orElse(null);
			require(site != null && site.pos().equals(NEW_LECTERN), "the contract ended but the job site is " + site);
			require(villager.getVillagerData().profession().is(VillagerProfession.LIBRARIAN), "the villager changed profession");
			require(!villager.getOffers().isEmpty(), "the villager lost its offers on the way");
		});
	}

	/** Hire again, then right-click with a contract once more: the contract is cancelled. */
	private void cancel(ClientGameTestContext context, TestServerContext server) {
		this.clickVillager(context, server);
		server.runOnServer(s -> require(Contracts.isHired(this.villager(s)), "second hire failed"));
		context.waitTicks(10);
		this.clickVillager(context, server);
		server.runOnServer(s -> {
			require(!Contracts.isHired(this.villager(s)), "right-clicking with a contract did not cancel it");
			require(contracts(s) == 1, "cancelling used up a contract");
		});
	}

	/** Real right-click on the villager from 2.5 blocks away, from a side where no block (a lectern) is in the way. */
	private void clickVillager(ClientGameTestContext context, TestServerContext server) {
		Vec3 pos = server.computeOnServer(s -> {
			Villager villager = this.villager(s);
			villager.setNoAi(true);
			// lookAt aims at a block center; a villager standing off-center would be missed.
			BlockPos block = villager.blockPosition();
			villager.snapTo(block.getX() + 0.5, block.getY(), block.getZ() + 0.5);
			return villager.position();
		});
		Vec3 stand = server.computeOnServer(s -> {
			for (Vec3 offset : new Vec3[] {new Vec3(0, 0, -2.5), new Vec3(0, 0, 2.5), new Vec3(2.5, 0, 0), new Vec3(-2.5, 0, 0)}) {
				boolean clear = true;
				for (double t = 0.5; t <= 1.0; t += 0.5) {
					BlockPos at = BlockPos.containing(pos.add(offset.scale(t)));
					clear &= s.overworld().getBlockState(at).isAir() && s.overworld().getBlockState(at.above()).isAir();
				}

				if (clear) {
					return pos.add(offset);
				}
			}

			throw new AssertionError("no clear side to click the villager from");
		});
		server.runCommand(String.format(Locale.ROOT, "tp @a %.2f %.2f %.2f", stand.x, stand.y, stand.z));
		context.waitTicks(5);
		context.getInput().lookAt(BlockPos.containing(pos.x, pos.y + 1.0, pos.z));
		context.waitTicks(2);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		server.runOnServer(s -> this.villager(s).setNoAi(false));
	}

	private int waitFor(ClientGameTestContext context, TestServerContext server, int maxTicks, Predicate<MinecraftServer> condition, String failure) {
		for (int waited = 0; waited <= maxTicks; waited += 10) {
			if (server.computeOnServer(condition::test)) {
				return waited;
			}

			context.waitTicks(10);
		}

		throw new AssertionError(failure);
	}

	private boolean lecternIsFree(ServerLevel level, BlockPos pos) {
		return level.getPoiManager().getInRange(type -> type.is(PoiTypes.LIBRARIAN), pos, 0, PoiManager.Occupancy.HAS_SPACE).findAny().isPresent();
	}

	private static int contracts(MinecraftServer server) {
		return ContainerHelper.clearOrCountMatchingItems(player(server).getInventory(), FairTradeContent::isLaborContract, Integer.MAX_VALUE, true);
	}

	private static int emeralds(MinecraftServer server) {
		return ContainerHelper.clearOrCountMatchingItems(player(server).getInventory(), stack -> stack.is(Items.EMERALD), Integer.MAX_VALUE, true);
	}

	private Villager villager(MinecraftServer server) {
		return Arena.villager(server, this.villagerId);
	}
}
