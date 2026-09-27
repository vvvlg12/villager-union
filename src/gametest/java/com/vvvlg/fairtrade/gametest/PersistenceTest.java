package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.contract.Contracts;
import com.vvvlg.fairtrade.contract.Employment;
import com.vvvlg.fairtrade.core.PriceMath;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.laws.FatigueState;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.trader.FairTradeMerchant;
import com.vvvlg.fairtrade.trader.TradeSession;

import java.util.Optional;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;

/**
 * Everything the mod keeps in the world survives closing and reopening it: the bell's owner and laws, a personal
 * schedule, fatigue and a collapse, and a labor contract.
 */
public class PersistenceTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 0);
	private static final BlockPos BELL = CENTER.offset(0, 0, 3);
	private static final BlockPos LECTERN = CENTER.offset(-4, 0, 0);
	private static final WorkSchedule VILLAGE = new WorkSchedule(5, 7, 19, 22);
	private static final WorkSchedule PERSONAL = new WorkSchedule(7, 9, 13, 21);

	private UUID librarianId;
	private UUID hiredId;
	private UUID playerId;

	@Override
	public void runTest(ClientGameTestContext context) {
		TestWorldSave save;
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("tp @a 0.5 200 -2.5");
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 12, false);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				level.setBlockAndUpdate(LECTERN, Blocks.LECTERN.defaultBlockState());
				level.setBlockAndUpdate(LECTERN.offset(8, 0, 0), Blocks.LECTERN.defaultBlockState());
			});
			context.waitTicks(20);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				this.playerId = player(s).getUUID();
				Villager librarian = Arena.spawnVillager(level, -2.5, 200, 0.5, VillagerProfession.LIBRARIAN, LECTERN, PoiTypes.LIBRARIAN, true);
				librarian.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
				librarian.setAttached(Laws.PERSONAL_SCHEDULE, PERSONAL);
				Laws.setFatigue(librarian, new FatigueState(77.5, true));
				this.librarianId = librarian.getUUID();

				Villager hired = Arena.spawnVillager(level, 2.5, 200, 0.5, VillagerProfession.LIBRARIAN, LECTERN.offset(8, 0, 0), PoiTypes.LIBRARIAN, true);
				Contracts.hire(hired, player(s));
				this.hiredId = hired.getUUID();

				Laws.setVillageLaws(level, BELL, new VillageLaws(VILLAGE, Optional.of(this.playerId), "Owner"));
			});
			context.waitTicks(20);
			save = singleplayer.getWorldSave();
		}

		try (TestSingleplayerContext singleplayer = save.open()) {
			TestServerContext server = singleplayer.getServer();
			server.waitFor(s -> s.overworld().getEntity(this.librarianId) != null && s.overworld().getEntity(this.hiredId) != null, 400);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				VillageLaws laws = Laws.villageLaws(level, BELL);
				require(laws != null && laws.schedule().equals(VILLAGE), "village laws lost: " + laws);
				require(laws.isOwner(this.playerId) && laws.ownerName().equals("Owner"), "bell owner lost: " + laws);

				Villager librarian = Arena.villager(s, this.librarianId);
				require(PERSONAL.equals(librarian.getAttached(Laws.PERSONAL_SCHEDULE)), "personal schedule lost");
				FatigueState fatigue = Laws.fatigue(librarian);
				require(Math.abs(fatigue.value() - 77.5) < 1.0 && fatigue.collapsed(), "fatigue lost: " + fatigue);

				Employment employment = Contracts.employment(Arena.villager(s, this.hiredId));
				require(employment != null && employment.employer().equals(this.playerId), "labor contract lost: " + employment);
				require(employment.formerJobSite().map(site -> site.pos().equals(LECTERN.offset(8, 0, 0))).orElse(false), "former job site lost");
			});
			System.out.println("[fairtrade] persistence: laws, owner, schedule, fatigue and contract survived a reload");

			// The owner is gone for good: an operator frees the bell, the laws stay.
			server.runCommand("fairtrade laws release " + BELL.getX() + " " + BELL.getY() + " " + BELL.getZ());
			server.runOnServer(s -> {
				VillageLaws laws = Laws.villageLaws(s.overworld(), BELL);
				require(laws != null && laws.owner().isEmpty() && laws.schedule().equals(VILLAGE), "release did not free the bell: " + laws);
			});
			server.runCommand("fairtrade laws clear " + BELL.getX() + " " + BELL.getY() + " " + BELL.getZ());
			server.runOnServer(s -> require(Laws.villageLaws(s.overworld(), BELL) == null, "clear did not remove the laws"));

			this.wandererLeftovers(context, server);
		}
	}

	/**
	 * A wandering trader saved in the middle of a trade (autosave, then a crash) keeps the price change in its
	 * offers. The next trade must start from its real prices, not add another change on top.
	 */
	private void wandererLeftovers(ClientGameTestContext context, TestServerContext server) {
		FairTradeConfig config = ConfigManager.get();
		boolean affect = config.pricing.affectWanderingTrader;
		config.pricing.affectWanderingTrader = true;
		try {
			server.runOnServer(s -> {
				WanderingTrader trader = EntityTypes.WANDERING_TRADER.create(s.overworld(), EntitySpawnReason.COMMAND);
				require(trader != null, "wandering trader not created");
				trader.snapTo(0.5, 200, -1.0);
				trader.setNoAi(true);
				s.overworld().addFreshEntity(trader);
				MerchantOffer offer = trader.getOffers().getFirst();
				offer.setSpecialPriceDiff(10);
				int base = offer.getBaseCostA().getCount();
				trader.mobInteract(player(s), InteractionHand.MAIN_HAND);
				TradeSession session = ((FairTradeMerchant) trader).fairtrade$getSession();
				require(session != null, "the wandering trader did not trade");
				int expected = PriceMath.delta(base, session.multiplier());
				require(offer.getSpecialPriceDiff() == expected,
					"a leftover price change added up: diff " + offer.getSpecialPriceDiff() + ", expected " + expected);
				player(s).closeContainer();
				require(offer.getSpecialPriceDiff() == 0, "the price change stayed after the trade");
				trader.discard();
			});
		} finally {
			config.pricing.affectWanderingTrader = affect;
		}
	}
}
