package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.client.ledger.LedgerBookScreen;
import com.vvvlg.fairtrade.ledger.LedgerCatalog;
import com.vvvlg.fairtrade.ledger.ProfessionInfo;

import java.util.List;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.Blocks;

/**
 * The ledger opens as a book on a right-click in the air, with a guide, the professions (photo, shop rule, trades
 * by level from the trade sets) and turning pages; screenshots of each for a look.
 */
public class LedgerBookTest implements FabricClientGameTest {
	private static final Identifier LIBRARIAN = Identifier.withDefaultNamespace("librarian");
	private static final BlockPos BASE = new BlockPos(0, 200, 0);
	private static final BlockPos LECTERN = BASE.offset(0, 0, 3);
	private static final BlockPos BELL = BASE.offset(5, 0, 0);

	private int villagerId;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			// A small village: a bell, a lectern and its librarian, the player just south of them.
			server.runOnServer(s -> {
				Arena.build(s.overworld(), BASE, 10, false);
				s.overworld().setBlockAndUpdate(LECTERN, Blocks.LECTERN.defaultBlockState());
				s.overworld().setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
			});
			context.waitTicks(5);
			server.runOnServer(s -> {
				Villager villager = Arena.spawnVillager(s.overworld(), 0.5, 200, 2.5, VillagerProfession.LIBRARIAN, LECTERN, PoiTypes.LIBRARIAN, true);
				villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(s.overworld().dimension(), BELL));
				this.villagerId = villager.getId();
			});
			server.runCommand("tp @a 0.5 200 -2.5 0 -90");
			server.runCommand("clear @a");
			server.runCommand("give @a fairtrade:ledger");
			context.waitTicks(20);

			List<ProfessionInfo> catalog = server.computeOnServer(s -> LedgerCatalog.professions(s.overworld()));
			require(catalog.size() >= 13, "the catalog has " + catalog.size() + " professions");
			ProfessionInfo librarian = catalog.stream().filter(p -> p.id().equals(LIBRARIAN)).findFirst()
				.orElseThrow(() -> new AssertionError("no librarian in the catalog"));
			require(librarian.levels().size() == 5 && librarian.levels().stream().allMatch(level -> !level.offers().isEmpty()),
				"the librarian's trades by level: " + librarian.levels().size());
			require(!librarian.shop().scored().isEmpty(), "the librarian's shop rule is empty");

			// Right-click in the air with the ledger.
			context.getInput().pressKey(options -> options.keyUse);
			context.waitTicks(10);
			String tab = context.computeOnClient(mc -> mc.gui.screen() instanceof LedgerBookScreen book ? book.tabKey() : null);
			require(tab != null, "the ledger did not open as a book");
			context.takeScreenshot("fairtrade_ledger_guide");

			context.runOnClient(mc -> book(mc).turn(1));
			context.waitTicks(2);
			context.takeScreenshot("fairtrade_ledger_guide_chapter");

			context.runOnClient(mc -> book(mc).openTab("professions"));
			context.waitTicks(2);
			context.takeScreenshot("fairtrade_ledger_professions");

			context.runOnClient(mc -> book(mc).openProfession(LIBRARIAN));
			context.waitTicks(5);
			context.takeScreenshot("fairtrade_ledger_librarian");
			int[] spreads = context.computeOnClient(mc -> book(mc).spreads());
			require(spreads[1] >= 2, "the librarian's trades don't get pages of their own: " + spreads[1] + " spreads");
			context.runOnClient(mc -> book(mc).turn(1));
			context.waitTicks(2);
			context.takeScreenshot("fairtrade_ledger_librarian_2");
			context.runOnClient(mc -> book(mc).turn(1));
			context.waitTicks(2);
			context.takeScreenshot("fairtrade_ledger_librarian_trades");

			context.runOnClient(mc -> book(mc).openTab("village"));
			context.waitTicks(2);
			context.takeScreenshot("fairtrade_ledger_village");
			context.runOnClient(mc -> book(mc).openVillager(this.villagerId));
			context.waitTicks(5);
			require(context.computeOnClient(mc -> book(mc).villagerShown()) == this.villagerId, "the villager's page did not open");
			context.takeScreenshot("fairtrade_ledger_villager_page");
			context.runOnClient(mc -> book(mc).turn(1));
			context.waitTicks(2);
			context.takeScreenshot("fairtrade_ledger_villager_trades");

			// Closed and opened again: it opens where it was left.
			context.runOnClient(mc -> book(mc).onClose());
			context.waitTicks(5);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitTicks(10);
			String reopened = context.computeOnClient(mc -> mc.gui.screen() instanceof LedgerBookScreen book ? book.tabKey() : null);
			require("village".equals(reopened), "the book reopened at " + reopened + ", not where it was left");
			context.runOnClient(mc -> book(mc).onClose());
			context.waitTicks(5);

			// The ledger on the villager opens its page.
			context.getInput().lookAt(new BlockPos(0, 201, 2));
			context.waitTicks(2);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitTicks(10);
			int shown = context.computeOnClient(mc -> mc.gui.screen() instanceof LedgerBookScreen book ? book.villagerShown() : -2);
			require(shown == this.villagerId, "the ledger on the villager opened " + shown + ", not its page");
			context.runOnClient(mc -> book(mc).onClose());
			context.waitTicks(5);
			server.runCommand("tp @a 0.5 200 -2.5 0 -90");
			context.waitTicks(5);

			// Russian lines are longer: a look at the same pages in Russian.
			language(context, "ru_ru");
			try {
				context.getInput().pressKey(options -> options.keyUse);
				context.waitTicks(10);
				context.runOnClient(mc -> book(mc).openTab("guide"));
				context.waitTicks(2);
				context.takeScreenshot("fairtrade_ledger_guide_ru");
				context.runOnClient(mc -> book(mc).openProfession(LIBRARIAN));
				context.waitTicks(5);
				context.takeScreenshot("fairtrade_ledger_librarian_ru");
				context.runOnClient(mc -> book(mc).onClose());
				context.waitTicks(5);
			} finally {
				language(context, "en_us");
			}
		}
	}

	private static void language(ClientGameTestContext context, String code) {
		context.runOnClient(mc -> {
			mc.getLanguageManager().setSelected(code);
			mc.options.languageCode = code;
			mc.reloadResourcePacks();
		});
		context.waitTicks(5);
		context.waitFor(mc -> mc.gui.overlay() == null);
		context.waitTicks(5);
	}

	private static LedgerBookScreen book(net.minecraft.client.Minecraft minecraft) {
		if (minecraft.gui.screen() instanceof LedgerBookScreen book) {
			return book;
		}

		throw new AssertionError("the ledger book is not open: " + minecraft.gui.screen());
	}
}
