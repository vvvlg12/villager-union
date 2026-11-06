package com.vvvlg.fairtrade.client.ledger;

import com.vvvlg.fairtrade.blueprint.BlueprintMaterials;
import com.vvvlg.fairtrade.blueprint.BlueprintShape;
import com.vvvlg.fairtrade.blueprint.BlueprintSummary;
import com.vvvlg.fairtrade.client.blueprint.BlueprintGhost;
import com.vvvlg.fairtrade.client.ledger.LedgerBookScreen.Element;
import com.vvvlg.fairtrade.client.ledger.LedgerBookScreen.Flow;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.core.MarketMath;
import com.vvvlg.fairtrade.ledger.ProfessionInfo;
import com.vvvlg.fairtrade.ledger.VillageInfo;
import com.vvvlg.fairtrade.market.MarketListing;
import com.vvvlg.fairtrade.market.MarketView;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

import org.jspecify.annotations.Nullable;

/** What the ledger book's pages say, tab by tab, and the pieces they are made of. */
final class LedgerPages {
	/** Guide chapters after the introduction, in order; texts under fairtrade.ledger.guide.<key>. */
	static final List<String> CHAPTERS = List.of("shops", "prices", "laws", "schedule", "calendar", "leisure", "market", "tips",
		"showcase", "contract", "speech", "tools");

	private LedgerPages() {
	}

	/** The introduction and contents on the first spread, then a chapter from each left page. */
	static void guide(LedgerBookScreen screen, Flow flow) {
		flow.add(new Heading(Component.translatable("fairtrade.ledger.guide.intro.title")));
		paragraphs(flow, "fairtrade.ledger.guide.intro.body");
		flow.breakPage();
		flow.add(new Heading(Component.translatable("fairtrade.ledger.contents")));
		int[] starts = new int[CHAPTERS.size()];
		for (int i = 0; i < CHAPTERS.size(); i++) {
			int chapter = i;
			flow.add(new Link(Component.translatable("fairtrade.ledger.guide." + CHAPTERS.get(i) + ".title"), null,
				() -> screen.jumpToPage(starts[chapter])));
		}

		for (int i = 0; i < CHAPTERS.size(); i++) {
			flow.breakSpread();
			starts[i] = flow.page();
			flow.add(new Heading(Component.translatable("fairtrade.ledger.guide." + CHAPTERS.get(i) + ".title")));
			paragraphs(flow, "fairtrade.ledger.guide." + CHAPTERS.get(i) + ".body");
		}
	}

	/** Every profession, with its workstation; a click opens its pages. */
	static void professions(LedgerBookScreen screen, Flow flow, List<ProfessionInfo> professions) {
		flow.add(new Heading(Component.translatable("fairtrade.ledger.tab.professions")));
		flow.text(Component.translatable("fairtrade.ledger.professions.hint"), LedgerBookScreen.INK_MUTED);
		flow.gap(4);
		for (ProfessionInfo profession : professions) {
			flow.add(new Link(profession.name(), profession.workstation(), () -> screen.openProfession(profession.id())));
		}
	}

	/**
	 * One profession: its photo and workstation, what its shop needs and what a better shop gives, then what it
	 * trades at each level from the next spread on.
	 */
	static void profession(LedgerBookScreen screen, Flow flow, ProfessionInfo profession) {
		flow.add(new Link(Component.translatable("fairtrade.ledger.back"), null, screen::backToProfessions));
		flow.add(new PhotoBlock(profession.id(), profession.name(), profession.workstation(), -1));
		ProfessionInfo.ShopRequirements shop = profession.shop();
		flow.add(new Heading(Component.translatable("fairtrade.ledger.shop")));
		flow.add(new SubHeading(Component.translatable("fairtrade.ledger.shop.always")));
		for (Component required : shop.required()) {
			flow.bullet(Component.literal("•"), LedgerBookScreen.INK_MUTED, required, LedgerBookScreen.INK);
		}

		// Points for any better shop first, then those only a store counts; a "!" marks what a tier can't do without.
		List<ProfessionInfo.Scored> any = shop.scored().stream().filter(scored -> scored.fromTier() <= 2).toList();
		List<ProfessionInfo.Scored> storeOnly = shop.scored().stream().filter(scored -> scored.fromTier() > 2).toList();
		flow.gap(2);
		flow.add(new SubHeading(Component.translatable("fairtrade.ledger.shop.points", tier(2), shop.tier2(), tier(3), shop.tier3())));
		// A shop of the second tier has no must of its own, only points: say so, or it reads like a stall's list.
		flow.text(Component.translatable("fairtrade.ledger.shop.tiers", tier(2), shop.tier2(), tier(3), shop.tier3()), LedgerBookScreen.INK_MUTED);
		any.forEach(scored -> scoredLine(flow, scored));
		if (!storeOnly.isEmpty()) {
			flow.gap(2);
			flow.add(new SubHeading(Component.translatable("fairtrade.ledger.shop.only_for", tier(3))));
			storeOnly.forEach(scored -> scoredLine(flow, scored));
		}

		int must = shop.scored().stream().mapToInt(ProfessionInfo.Scored::requiredFor).max().orElse(0);
		if (must > 0) {
			flow.gap(2);
			flow.bullet(Component.literal("!"), LedgerBookScreen.MUST, Component.translatable("fairtrade.ledger.shop.must_for", tier(must)),
				LedgerBookScreen.INK_MUTED);
		}

		flow.gap(4);
		flow.add(new Heading(Component.translatable("fairtrade.ledger.tiers")));
		flow.add(new TierTable(screen.data().tierPrices(), screen.data().tierXp()));
		flow.breakSpread();
		flow.add(new Heading(Component.translatable("fairtrade.ledger.trades")));
		if (profession.levels().isEmpty()) {
			flow.text(Component.translatable("fairtrade.ledger.trades.none"), LedgerBookScreen.INK_MUTED);
		}

		for (ProfessionInfo.LevelTrades level : profession.levels()) {
			flow.gap(2);
			flow.add(new SubHeading(Component.translatable("fairtrade.ledger.trades.level",
				Component.translatable("merchant.level." + Mth.clamp(level.level(), 1, 5)), level.picked(), level.offers().size())));
			List<MerchantOffer> offers = level.offers();
			for (int i = 0; i < offers.size(); i += 2) {
				flow.add(new OfferRow(LedgerBookScreen.offers(offers, i, 2)));
			}
		}
	}

	/**
	 * The village around the player, as it was when the book opened: the bell and its laws and warehouse on the left,
	 * the traders on the right; a click on one opens its page.
	 */
	static void village(LedgerBookScreen screen, Flow flow, VillageInfo village) {
		flow.add(new Heading(Component.translatable("fairtrade.ledger.tab.village")));
		// Today in the calendar: the date, and at a bell that keeps the calendar what day it is and what comes.
		for (Component line : village.calendar()) {
			flow.text(Component.literal(line.getString()), LedgerBookScreen.INK);
		}

		if (village.bell().isEmpty()) {
			flow.text(Component.translatable("fairtrade.ledger.village.no_bell"), LedgerBookScreen.INK_MUTED);
		} else {
			flow.text(Component.translatable("fairtrade.ledger.village.bell", screen.distance(village.bell().get())), LedgerBookScreen.INK);
			flow.text(village.owner().isEmpty() ? Component.translatable("fairtrade.ledger.village.unowned")
				: Component.translatable("fairtrade.ledger.village.owner", village.owner()), LedgerBookScreen.INK);
			if (!village.council().isEmpty()) {
				flow.text(Component.translatable("fairtrade.ledger.village.council", String.join(", ", village.council())), LedgerBookScreen.INK);
			}

			village.laws().ifPresentOrElse(
				laws -> flow.text(Component.translatable("fairtrade.ledger.village.work_hours", laws.workSpans(), laws.workHours(), laws.bedtime()), LedgerBookScreen.INK),
				() -> flow.text(Component.translatable("fairtrade.ledger.village.no_laws"), LedgerBookScreen.INK_MUTED));
		}

		if (!village.union().isEmpty()) {
			flow.gap(3);
			flow.add(new SubHeading(Component.translatable("fairtrade.ledger.village.union")));
			for (Component line : village.union()) {
				// The server's colours are for chat; on paper the plain ink reads better.
				flow.text(Component.literal(line.getString()), LedgerBookScreen.INK);
			}
		}

		village.market().ifPresent(market -> {
			flow.gap(3);
			flow.add(new SubHeading(Component.translatable("fairtrade.ledger.village.warehouse", market.villagers())));
			if (market.goods().isEmpty()) {
				flow.text(Component.translatable("fairtrade.board.market.empty"), LedgerBookScreen.INK_MUTED);
			}

			for (MarketView.Good good : market.goods()) {
				flow.add(new GoodLine(good));
			}

			if (!market.demand().isEmpty()) {
				flow.gap(3);
				flow.add(new SubHeading(Component.translatable("fairtrade.ledger.village.demand")));
				for (MarketView.Hot hot : market.demand()) {
					flow.text(Component.translatable("fairtrade.ledger.village.demand.line", hot.item().getHoverName(), hot.percent(), hot.days()),
						LedgerBookScreen.BAD);
				}
			}
		});

		flow.breakPage();
		flow.add(new Heading(Component.translatable("fairtrade.ledger.village.traders", village.villagers().size())));
		if (village.villagers().isEmpty()) {
			flow.text(Component.translatable("fairtrade.ledger.village.no_traders"), LedgerBookScreen.INK_MUTED);
		}

		for (VillageInfo.Villager villager : village.villagers()) {
			MarketListing listing = villager.listing();
			MutableComponent text = Component.empty().append(name(listing));
			text.append(Component.literal(" · ").withColor(LedgerBookScreen.INK_MUTED));
			text.append(listing.open() ? Component.translatable("fairtrade.board.open").withColor(LedgerBookScreen.GOOD)
				: Component.translatable("fairtrade.state." + listing.traderState().key()).withColor(LedgerBookScreen.BAD));
			flow.add(new Link(text, listing.icon(), () -> screen.openVillager(listing.entityId())));
		}
	}

	/** One trader: its photo, how it is doing, the report on its shop, then its offers. */
	static void villager(LedgerBookScreen screen, Flow flow, VillageInfo.Villager villager) {
		MarketListing listing = villager.listing();
		flow.add(new Link(Component.translatable("fairtrade.ledger.village.back"), null, screen::backToVillage));
		flow.add(new PhotoBlock(null, name(listing), listing.icon(), listing.entityId()));
		flow.text(Component.translatable("fairtrade.ledger.villager.level", Component.translatable("merchant.level." + Mth.clamp(listing.villagerLevel(), 1, 5)),
			listing.tier() > 0 ? tier(listing.tier()) : Component.translatable("fairtrade.board.no_shop")), LedgerBookScreen.INK);
		flow.text(Component.translatable("fairtrade.ledger.villager.now", listing.open() ? Component.translatable("fairtrade.board.open")
			: Component.translatable("fairtrade.state." + listing.traderState().key()), screen.distance(listing.pos())),
			listing.open() ? LedgerBookScreen.GOOD : LedgerBookScreen.BAD);
		if (listing.fatigueLevel() != FatigueMath.Level.RESTED) {
			flow.text(Component.translatable("fairtrade.ledger.villager.fatigue", Component.translatable("fairtrade.fatigue." + listing.fatigueLevel().key())),
				LedgerBookScreen.BAD);
		}

		LeisureMath.Mood mood = mood(villager.mood());
		if (mood != LeisureMath.Mood.FINE) {
			flow.text(Component.translatable("fairtrade.ledger.villager.mood", Component.translatable("fairtrade.mood." + mood.key()), villager.bored()),
				LedgerBookScreen.MUST);
		}

		flow.gap(3);
		flow.add(new Heading(Component.translatable("fairtrade.ledger.villager.report")));
		for (Component line : villager.report()) {
			// The report is written for the chat: its first line is the title, and its colors are for a dark background.
			String plain = line.getString();
			if (plain.startsWith("==")) {
				continue;
			}

			// "  [+] ..." and "  [-] ..." become list lines with the mark in a column of its own.
			if (plain.startsWith("  [+] ") || plain.startsWith("  [-] ")) {
				MutableComponent rest = Component.empty();
				line.getSiblings().forEach(rest::append);
				boolean passed = plain.startsWith("  [+] ");
				flow.bullet(Component.literal(passed ? "+" : "-"), passed ? LedgerBookScreen.GOOD : LedgerBookScreen.BAD, ink(rest), LedgerBookScreen.INK);
			} else {
				flow.text(ink(line), LedgerBookScreen.INK);
			}
		}

		flow.breakSpread();
		flow.add(new Heading(Component.translatable("fairtrade.ledger.trades")));
		List<MerchantOffer> offers = listing.offers();
		if (offers.isEmpty()) {
			flow.text(Component.translatable("fairtrade.ledger.trades.none"), LedgerBookScreen.INK_MUTED);
		}

		for (int i = 0; i < offers.size(); i += 2) {
			flow.add(new OfferRow(LedgerBookScreen.offers(offers, i, 2)));
		}
	}

	/** Every blueprint, with its profession's workstation; a click opens its pages. */
	static void blueprints(LedgerBookScreen screen, Flow flow, List<BlueprintSummary> blueprints) {
		flow.add(new Heading(Component.translatable("fairtrade.ledger.tab.blueprints")));
		flow.text(Component.translatable("fairtrade.ledger.blueprints.hint"), LedgerBookScreen.INK_MUTED);
		flow.gap(4);
		if (blueprints.isEmpty()) {
			flow.text(Component.translatable("fairtrade.ledger.blueprints.none"), LedgerBookScreen.INK_MUTED);
		}

		for (BlueprintSummary blueprint : blueprints) {
			MutableComponent text = Component.empty().append(blueprintName(blueprint));
			Component author = Component.literal(" · " + blueprint.author()).withColor(LedgerBookScreen.INK_MUTED);
			// The author only where the line has room for it; the blueprint's page names them anyway.
			if (!blueprint.author().isEmpty() && flow.font().width(text) + flow.font().width(author) <= LedgerBookScreen.TEXT_W - 22) {
				text.append(author);
			}

			flow.add(new Link(text, blueprint.icon(), () -> screen.openBlueprint(blueprint.id())));
		}

		flow.gap(6);
		flow.text(Component.translatable("fairtrade.ledger.blueprints.own"), LedgerBookScreen.INK_MUTED);
	}

	/**
	 * One blueprint: who drew it and what for on the left, its plan layer by layer on the right, the materials from
	 * the next spread on.
	 */
	static void blueprint(LedgerBookScreen screen, Flow flow, BlueprintSummary blueprint) {
		flow.add(new Link(Component.translatable("fairtrade.ledger.blueprints.back"), null, screen::backToBlueprints));
		flow.add(new Heading(blueprintName(blueprint)));
		flow.text(blueprint.author().isEmpty() ? Component.translatable("fairtrade.ledger.blueprint.no_author")
			: Component.translatable("fairtrade.ledger.blueprint.author", blueprint.author()), LedgerBookScreen.INK);
		blueprint.profession().ifPresentOrElse(id -> {
			Component profession = screen.data().professions().stream().filter(p -> p.id().equals(id)).findFirst()
				.map(ProfessionInfo::name).orElse(Component.literal(id.getPath()));
			flow.add(new Link(Component.translatable("fairtrade.ledger.blueprint.for", profession, tier(blueprint.tier())), blueprint.icon(),
				() -> screen.openProfession(id)));
		}, () -> flow.text(Component.translatable("fairtrade.ledger.blueprint.no_profession"), LedgerBookScreen.BAD));
		flow.text(Component.translatable("fairtrade.ledger.blueprint.size", blueprint.size().getX(), blueprint.size().getY(), blueprint.size().getZ(),
			blueprint.blocks()), LedgerBookScreen.INK);
		if (blueprint.own()) {
			flow.text(Component.translatable("fairtrade.ledger.blueprint.own"), LedgerBookScreen.INK_MUTED);
		}

		flow.gap(3);
		flow.text(Component.translatable("fairtrade.ledger.blueprint.how"), LedgerBookScreen.INK_MUTED);
		flow.gap(3);
		flow.add(new GhostControls(blueprint));
		flow.breakPage();
		flow.add(new PlanView(blueprint));
		flow.breakSpread();
		flow.add(new Heading(Component.translatable("fairtrade.ledger.blueprint.materials")));
		flow.text(Component.translatable("fairtrade.ledger.blueprint.materials.hint"), LedgerBookScreen.INK_MUTED);
		flow.gap(2);
		List<BlueprintMaterials.Material> materials = blueprint.materials();
		for (int i = 0; i < materials.size(); i += 2) {
			flow.add(new MaterialRow(materials.subList(i, Math.min(materials.size(), i + 2))));
		}
	}

	/** A blueprint's name: the mod's own are language keys. */
	static Component blueprintName(BlueprintSummary blueprint) {
		return Component.translatableWithFallback(blueprint.name(), blueprint.name());
	}

	/** "Librarian" or "Librarian \"Bob\"". */
	private static Component name(MarketListing listing) {
		MutableComponent name = listing.profession().copy();
		listing.customName().ifPresent(custom -> name.append(" \"").append(custom).append("\""));
		return name;
	}

	private static LeisureMath.Mood mood(int ordinal) {
		LeisureMath.Mood[] moods = LeisureMath.Mood.values();
		return ordinal >= 0 && ordinal < moods.length ? moods[ordinal] : LeisureMath.Mood.FINE;
	}

	/** Chat colors are meant for a dark background: on the paper they become ink of the same meaning. */
	static Component ink(Component text) {
		MutableComponent out = Component.empty();
		text.visit((style, part) -> {
			out.append(Component.literal(part).setStyle(style.withColor(inkColor(style.getColor()))));
			return java.util.Optional.empty();
		}, Style.EMPTY);
		return out;
	}

	private static int inkColor(@Nullable TextColor color) {
		if (color == null) {
			return LedgerBookScreen.INK & 0xFFFFFF;
		}

		return switch (color.getValue()) {
			case 0x55FF55, 0x00AA00 -> LedgerBookScreen.GOOD & 0xFFFFFF;
			case 0xFF5555, 0xAA0000 -> LedgerBookScreen.BAD & 0xFFFFFF;
			case 0xFFAA00, 0xFFFF55 -> LedgerBookScreen.MUST & 0xFFFFFF;
			case 0x55FFFF, 0x00AAAA, 0x5555FF -> LedgerBookScreen.LINK & 0xFFFFFF;
			case 0xAAAAAA, 0x555555 -> LedgerBookScreen.INK_MUTED & 0xFFFFFF;
			default -> LedgerBookScreen.INK & 0xFFFFFF;
		};
	}

	/** A text from the language file, one paragraph per line of it, with a little space between paragraphs. */
	private static void paragraphs(Flow flow, String key) {
		String[] paragraphs = Component.translatable(key).getString().split("\n");
		for (int i = 0; i < paragraphs.length; i++) {
			if (i > 0) {
				flow.gap(4);
			}

			flow.text(Component.literal(paragraphs[i]), LedgerBookScreen.INK);
		}
	}

	/** "+2 Bookshelves (radius 5)", the points gold and marked with "!" when a tier can't do without it. */
	private static void scoredLine(Flow flow, ProfessionInfo.Scored scored) {
		String prefix = "+" + scored.points() + (scored.requiredFor() > 0 ? "!" : "");
		// A condition that makes the shop a tier by itself (a village house) shows the tier instead of its points.
		Component shown = scored.grantsTier() > 0 && scored.points() == 0 ? tier(scored.grantsTier()) : Component.literal(prefix);
		flow.bullet(shown, scored.requiredFor() > 0 ? LedgerBookScreen.MUST : LedgerBookScreen.GOOD, scored.label(),
			LedgerBookScreen.INK);
	}

	private static Component tier(int tier) {
		return Component.translatable("fairtrade.tier." + Mth.clamp(tier, 0, 3));
	}

	private static String signed(int percent) {
		return (percent > 0 ? "+" : "") + percent + "%";
	}

	// ---- Elements ------------------------------------------------------------------------------------------------

	record Line(FormattedCharSequence text, int color) implements Element {
		@Override
		public int height() {
			return LedgerBookScreen.LINE_H;
		}

		@Override
		public void draw(LedgerBookScreen screen, GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
			graphics.text(screen.font(), this.text, x, y, this.color, false);
		}
	}

	/**
	 * A line of a list: the prefix ("+2", "•") in its own column on the first line, the text wrapped beside it.
	 *
	 * @param prefix  null on the text's following lines
	 */
	record Bullet(@Nullable Component prefix, int prefixColor, FormattedCharSequence text, int color, int indent) implements Element {
		@Override
		public int height() {
			return LedgerBookScreen.LINE_H;
		}

		@Override
		public void draw(LedgerBookScreen screen, GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
			if (this.prefix != null) {
				graphics.text(screen.font(), this.prefix, x, y, this.prefixColor, false);
			}

			graphics.text(screen.font(), this.text, x + this.indent, y, this.color, false);
		}
	}

	/** Price and experience at a stall, a shop and a store, as a small table. */
	record TierTable(List<Integer> prices, List<Integer> xp) implements Element {
		@Override
		public int height() {
			return LedgerBookScreen.LINE_H * 4 + 2;
		}

		@Override
		public void draw(LedgerBookScreen screen, GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
			Font font = screen.font();
			int priceX = x + 70;
			int xpX = x + 118;
			graphics.text(font, Component.translatable("fairtrade.ledger.tiers.price"), priceX, y, LedgerBookScreen.INK_MUTED, false);
			graphics.text(font, Component.translatable("fairtrade.ledger.tiers.xp"), xpX, y, LedgerBookScreen.INK_MUTED, false);
			for (int tier = 1; tier <= 3; tier++) {
				int rowY = y + 2 + tier * LedgerBookScreen.LINE_H;
				int price = this.prices.size() >= tier ? this.prices.get(tier - 1) : 0;
				int experience = this.xp.size() >= tier ? this.xp.get(tier - 1) : 0;
				graphics.text(font, tier(tier), x, rowY, LedgerBookScreen.INK, false);
				graphics.text(font, signed(price), priceX, rowY, price < 0 ? LedgerBookScreen.GOOD : LedgerBookScreen.INK, false);
				graphics.text(font, signed(experience), xpX, rowY, experience > 0 ? LedgerBookScreen.GOOD : LedgerBookScreen.INK, false);
			}
		}
	}

	/** A good of the village warehouse: the item, how long it lasts, what the stock does to its price. */
	record GoodLine(MarketView.Good good) implements Element {
		@Override
		public int height() {
			return 19;
		}

		@Override
		public void draw(LedgerBookScreen screen, GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
			graphics.blit(RenderPipelines.GUI_TEXTURED, LedgerBookScreen.TEXTURE, x, y, LedgerBookScreen.SLOT_U, LedgerBookScreen.SLOT_V, 18, 18,
				LedgerBookScreen.TEXTURE_W, LedgerBookScreen.TEXTURE_H);
			graphics.item(this.good.item(), x + 1, y + 1);
			MarketMath.Level level = this.good.marketLevel();
			int color = switch (level) {
				case DEFICIT -> LedgerBookScreen.GOOD;
				case SURPLUS -> LedgerBookScreen.MUST;
				case FULL -> LedgerBookScreen.BAD;
				case NORMAL -> LedgerBookScreen.INK;
			};
			MutableComponent text = Component.translatable("fairtrade.ledger.village.good", this.good.item().getHoverName(), this.good.days(),
				Component.translatable("fairtrade.ledger.market." + level.key())).withColor(color);
			if (this.good.percent() != 0) {
				text.append(" " + signed(this.good.percent()));
			}

			if (this.good.needed()) {
				text.append(Component.literal(" ").append(Component.translatable("fairtrade.ledger.market.needed")).withColor(LedgerBookScreen.LINK));
			}

			List<FormattedCharSequence> lines = screen.font().split(text, LedgerBookScreen.TEXT_W - 22);
			for (int i = 0; i < Math.min(2, lines.size()); i++) {
				graphics.text(screen.font(), lines.get(i), x + 22, y + (lines.size() > 1 ? i * 9 : 5), color, false);
			}

			if (screen.over(mouseX, mouseY, x, y, 18, 18)) {
				graphics.setComponentTooltipForNextFrame(screen.font(), screen.itemTooltip(this.good.item()), screen.screenX(mouseX), screen.screenY(mouseY));
			}
		}
	}

	/** A section title with a thin rule under it. */
	record Heading(Component text) implements Element {
		@Override
		public int height() {
			return 15;
		}

		@Override
		public void draw(LedgerBookScreen screen, GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
			graphics.text(screen.font(), this.text, x, y + 1, LedgerBookScreen.HEADING, false);
			graphics.fill(x, y + 11, x + LedgerBookScreen.TEXT_W, y + 12, 0x5025306A);
		}
	}

	record SubHeading(Component text) implements Element {
		@Override
		public int height() {
			return 11;
		}

		@Override
		public void draw(LedgerBookScreen screen, GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
			graphics.text(screen.font(), this.text, x, y + 1, LedgerBookScreen.HEADING, false);
		}
	}

	/** A clickable line, with an item in front if given; highlighted under the mouse. */
	record Link(Component text, @Nullable ItemStack icon, Runnable action) implements Element {
		@Override
		public int height() {
			return this.icon != null ? 18 : 12;
		}

		@Override
		public void draw(LedgerBookScreen screen, GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
			boolean hovered = screen.over(mouseX, mouseY, x, y, LedgerBookScreen.TEXT_W, this.height());
			if (hovered) {
				graphics.fill(x - 2, y, x + LedgerBookScreen.TEXT_W, y + this.height(), LedgerBookScreen.HOVER);
			}

			int textX = x;
			if (this.icon != null) {
				graphics.item(this.icon, x, y + 1);
				textX = x + 20;
			}

			Component shown = hovered ? this.text.copy().withStyle(style -> style.withUnderlined(true)) : this.text;
			graphics.text(screen.font(), shown, textX, y + (this.height() - 8) / 2, LedgerBookScreen.LINK, false);
		}

		@Override
		public boolean click(LedgerBookScreen screen, int x, int y, int mouseX, int mouseY) {
			this.action.run();
			return true;
		}
	}

	/** The profession's photo (the villager is drawn by the screen) with its name and workstation beside it. */
	/**
	 * @param profession  for a photo of a villager of the profession, if the villager itself isn't around
	 * @param entityId    the villager itself, -1 for none
	 */
	record PhotoBlock(@Nullable Identifier profession, Component title, ItemStack workstation, int entityId) implements Element {
		@Override
		public int height() {
			return LedgerBookScreen.PHOTO_H + 2;
		}

		@Override
		public void draw(LedgerBookScreen screen, GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
			graphics.blit(RenderPipelines.GUI_TEXTURED, LedgerBookScreen.TEXTURE, x, y, LedgerBookScreen.PHOTO_U, LedgerBookScreen.PHOTO_V,
				LedgerBookScreen.PHOTO_W, LedgerBookScreen.PHOTO_H, LedgerBookScreen.TEXTURE_W, LedgerBookScreen.TEXTURE_H);
			Font font = screen.font();
			int textX = x + LedgerBookScreen.PHOTO_W + 6;
			int width = LedgerBookScreen.TEXT_W - LedgerBookScreen.PHOTO_W - 6;
			int lineY = y + 4;
			for (FormattedCharSequence line : font.split(this.title, width)) {
				graphics.text(font, line, textX, lineY, LedgerBookScreen.HEADING, false);
				lineY += 10;
			}

			lineY += 6;
			graphics.text(font, Component.translatable("fairtrade.ledger.workstation"), textX, lineY, LedgerBookScreen.INK_MUTED, false);
			lineY += 11;
			graphics.blit(RenderPipelines.GUI_TEXTURED, LedgerBookScreen.TEXTURE, textX, lineY, LedgerBookScreen.SLOT_U, LedgerBookScreen.SLOT_V,
				18, 18, LedgerBookScreen.TEXTURE_W, LedgerBookScreen.TEXTURE_H);
			ItemStack workstation = this.workstation;
			graphics.item(workstation, textX + 1, lineY + 1);
			List<FormattedCharSequence> name = font.split(workstation.getHoverName(), width - 22);
			for (int i = 0; i < Math.min(2, name.size()); i++) {
				graphics.text(font, name.get(i), textX + 22, lineY + (name.size() > 1 ? i * 9 : 5), LedgerBookScreen.INK, false);
			}

			if (screen.over(mouseX, mouseY, textX, lineY, 18, 18)) {
				graphics.setComponentTooltipForNextFrame(font, screen.itemTooltip(workstation), screen.screenX(mouseX), screen.screenY(mouseY));
			}
		}
	}

	/** Up to two trades side by side: what the villager wants, then what it gives. */
	record OfferRow(List<MerchantOffer> offers) implements Element {
		static final int OFFER_W = LedgerBookScreen.TEXT_W / 2;

		@Override
		public int height() {
			return 20;
		}

		@Override
		public void draw(LedgerBookScreen screen, GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
			for (int i = 0; i < this.offers.size(); i++) {
				this.drawOffer(screen, graphics, this.offers.get(i), x + 1 + i * OFFER_W, y + 2, mouseX, mouseY);
			}
		}

		private void drawOffer(LedgerBookScreen screen, GuiGraphicsExtractor graphics, MerchantOffer offer, int x, int y, int mouseX, int mouseY) {
			List<ItemStack> costs = new ArrayList<>();
			costs.add(offer.getCostA());
			if (!offer.getCostB().isEmpty()) {
				costs.add(offer.getCostB());
			}

			int itemX = x;
			for (ItemStack cost : costs) {
				this.item(screen, graphics, cost, itemX, y, mouseX, mouseY);
				itemX += 19;
			}

			graphics.text(screen.font(), "→", itemX + 1, y + 4, LedgerBookScreen.INK_MUTED, false);
			this.item(screen, graphics, offer.getResult(), itemX + 11, y, mouseX, mouseY);
		}

		private void item(LedgerBookScreen screen, GuiGraphicsExtractor graphics, ItemStack stack, int x, int y, int mouseX, int mouseY) {
			// A sunken slot under each item, so the white counts stay readable on the paper.
			graphics.blit(RenderPipelines.GUI_TEXTURED, LedgerBookScreen.TEXTURE, x - 1, y - 1, LedgerBookScreen.SLOT_U, LedgerBookScreen.SLOT_V, 18, 18,
				LedgerBookScreen.TEXTURE_W, LedgerBookScreen.TEXTURE_H);
			graphics.item(stack, x, y);
			graphics.itemDecorations(screen.font(), stack, x, y);
			if (screen.over(mouseX, mouseY, x, y, 16, 16)) {
				graphics.setComponentTooltipForNextFrame(screen.font(), screen.itemTooltip(stack), screen.screenX(mouseX), screen.screenY(mouseY));
			}
		}
	}

	/**
	 * A blueprint seen from above, one layer at a time, north up: blocks as their items where the cells are big
	 * enough, as map colors where they aren't. The layer below shows faintly through empty cells, and the
	 * workstation has a gold frame. Arrows, the mouse wheel and the up and down keys change the layer.
	 */
	record PlanView(BlueprintSummary blueprint) implements Element {
		private static final int HEADER = 16;
		private static final int FOOTER = 11;
		/** Cells at least this big show items. */
		private static final int ITEM_CELL = 10;

		@Override
		public int height() {
			return LedgerBookScreen.TEXT_BOTTOM - LedgerBookScreen.TEXT_TOP;
		}

		@Override
		public void draw(LedgerBookScreen screen, GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
			Font font = screen.font();
			BlueprintShape shape = screen.plan(this.blueprint.id());
			if (shape == null) {
				Component loading = Component.translatable("fairtrade.ledger.blueprint.loading");
				graphics.text(font, loading, x + (LedgerBookScreen.TEXT_W - font.width(loading)) / 2, y + 70, LedgerBookScreen.INK_MUTED, false);
				return;
			}

			int layer = Math.clamp(screen.layer(), 0, shape.height() - 1);
			this.header(screen, graphics, shape, layer, x, y, mouseX, mouseY);

			int areaW = LedgerBookScreen.TEXT_W;
			int areaH = this.height() - HEADER - FOOTER;
			int cell = Math.max(1, Math.min(16, Math.min(areaW / shape.width(), areaH / shape.depth())));
			int gridX = x + (areaW - cell * shape.width()) / 2;
			int gridY = y + HEADER + (areaH - cell * shape.depth()) / 2;
			graphics.fill(gridX - 1, gridY - 1, gridX + cell * shape.width() + 1, gridY + cell * shape.depth() + 1, 0x603B3326);
			graphics.fill(gridX, gridY, gridX + cell * shape.width(), gridY + cell * shape.depth(), 0xFFEFE6CF);
			for (int z = 0; z < shape.depth(); z++) {
				for (int cx = 0; cx < shape.width(); cx++) {
					this.cell(graphics, shape, cx, layer, z, gridX + cx * cell, gridY + z * cell, cell);
				}
			}

			this.blueprint.workstation().filter(pos -> pos.getY() == layer)
				.ifPresent(pos -> frame(graphics, gridX + pos.getX() * cell, gridY + pos.getZ() * cell, cell, 0xFFD4A020));

			if (screen.over(mouseX, mouseY, gridX, gridY, cell * shape.width(), cell * shape.depth())) {
				int hoverX = (mouseX - gridX) / cell;
				int hoverZ = (mouseY - gridY) / cell;
				frame(graphics, gridX + hoverX * cell, gridY + hoverZ * cell, cell, 0xC0202020);
				BlockState state = shape.get(hoverX, layer, hoverZ);
				if (state != null && !state.isAir()) {
					graphics.setComponentTooltipForNextFrame(font, List.of(state.getBlock().getName()), screen.screenX(mouseX), screen.screenY(mouseY));
				}
			}

			Component hint = Component.translatable("fairtrade.ledger.blueprint.plan_hint");
			graphics.text(font, hint, x + (LedgerBookScreen.TEXT_W - font.width(hint)) / 2, y + this.height() - 9, LedgerBookScreen.INK_MUTED, false);
		}

		/** "Layer 2 of 6" between the arrows down and up. */
		private void header(LedgerBookScreen screen, GuiGraphicsExtractor graphics, BlueprintShape shape, int layer, int x, int y, int mouseX,
			int mouseY) {
			Font font = screen.font();
			Component label = Component.translatable("fairtrade.ledger.blueprint.layer", layer + 1, shape.height());
			graphics.text(font, label, x + (LedgerBookScreen.TEXT_W - font.width(label)) / 2, y + 2, LedgerBookScreen.HEADING, false);
			if (layer > 0) {
				this.arrow(screen, graphics, x, y, false, mouseX, mouseY);
			}

			if (layer < shape.height() - 1) {
				this.arrow(screen, graphics, x + LedgerBookScreen.TEXT_W - LedgerBookScreen.ARROW_W, y, true, mouseX, mouseY);
			}
		}

		private void arrow(LedgerBookScreen screen, GuiGraphicsExtractor graphics, int x, int y, boolean up, int mouseX, int mouseY) {
			boolean hovered = screen.over(mouseX, mouseY, x, y, LedgerBookScreen.ARROW_W, LedgerBookScreen.ARROW_H);
			graphics.blit(RenderPipelines.GUI_TEXTURED, LedgerBookScreen.TEXTURE, x, y, LedgerBookScreen.ARROW_U + (up ? 22 : 0),
				LedgerBookScreen.ARROW_V + (hovered ? 14 : 0), LedgerBookScreen.ARROW_W, LedgerBookScreen.ARROW_H, LedgerBookScreen.TEXTURE_W,
				LedgerBookScreen.TEXTURE_H);
			if (hovered) {
				graphics.setComponentTooltipForNextFrame(screen.font(), List.of(Component.translatable(up ? "fairtrade.ledger.blueprint.up"
					: "fairtrade.ledger.blueprint.down")), screen.screenX(mouseX), screen.screenY(mouseY));
			}
		}

		private void cell(GuiGraphicsExtractor graphics, BlueprintShape shape, int x, int layer, int z, int px, int py, int size) {
			BlockState state = shape.get(x, layer, z);
			if (state == null || state.isAir()) {
				BlockState below = shape.get(x, layer - 1, z);
				if (below != null && !below.isAir()) {
					graphics.fill(px, py, px + size, py + size, 0x30000000 | (mapColor(below) & 0xFFFFFF));
				}

				return;
			}

			// What the block is placed from (a flower pot for a potted fern), else its own item (a door for its upper half).
			ItemStack icon = BlueprintMaterials.items(state).stream().findFirst().orElseGet(() -> new ItemStack(state.getBlock().asItem()));
			if (size >= ITEM_CELL && !icon.isEmpty()) {
				graphics.pose().pushMatrix();
				graphics.pose().translate(px, py);
				graphics.pose().scale(size / 16.0F, size / 16.0F);
				graphics.item(icon, 0, 0);
				graphics.pose().popMatrix();
			} else {
				graphics.fill(px, py, px + size, py + size, mapColor(state));
			}
		}

		private static int mapColor(BlockState state) {
			MapColor color = state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
			// Glass and the like have no map color: a pale blue-grey.
			return 0xFF000000 | (color == MapColor.NONE ? 0xB4C4CC : color.col);
		}

		private static void frame(GuiGraphicsExtractor graphics, int x, int y, int size, int color) {
			graphics.fill(x - 1, y - 1, x + size + 1, y, color);
			graphics.fill(x - 1, y + size, x + size + 1, y + size + 1, color);
			graphics.fill(x - 1, y, x, y + size, color);
			graphics.fill(x + size, y, x + size + 1, y + size, color);
		}

		@Override
		public boolean click(LedgerBookScreen screen, int x, int y, int mouseX, int mouseY) {
			if (screen.over(mouseX, mouseY, x, y, LedgerBookScreen.ARROW_W, LedgerBookScreen.ARROW_H)) {
				screen.changeLayer(-1);
				return true;
			}

			if (screen.over(mouseX, mouseY, x + LedgerBookScreen.TEXT_W - LedgerBookScreen.ARROW_W, y, LedgerBookScreen.ARROW_W, LedgerBookScreen.ARROW_H)) {
				screen.changeLayer(1);
				return true;
			}

			return false;
		}
	}

	/**
	 * The blueprint's ghost in the world: a link to show it, or how far the building is along, with links to move it,
	 * take it away and show it layer by layer as the plan does.
	 */
	record GhostControls(BlueprintSummary blueprint) implements Element {
		private static final int ROW = 11;

		@Override
		public int height() {
			return ROW * 6;
		}

		@Override
		public void draw(LedgerBookScreen screen, GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
			Font font = screen.font();
			BlueprintGhost ghost = BlueprintGhost.of(this.blueprint.id()).orElse(null);
			if (ghost == null) {
				boolean ready = screen.plan(this.blueprint.id()) != null;
				this.link(screen, graphics, Component.translatable("fairtrade.ledger.blueprint.show"), x, y, ready, mouseX, mouseY);
				List<FormattedCharSequence> hint = font.split(Component.translatable("fairtrade.ledger.blueprint.show_hint"), LedgerBookScreen.TEXT_W);
				for (int i = 0; i < Math.min(3, hint.size()); i++) {
					graphics.text(font, hint.get(i), x, y + ROW + 1 + i * 9, LedgerBookScreen.INK_MUTED, false);
				}

				return;
			}

			if (ghost.following()) {
				graphics.text(font, Component.translatable("fairtrade.ledger.blueprint.following"), x, y + 2, LedgerBookScreen.MUST, false);
			} else {
				MutableComponent progress = Component.translatable("fairtrade.ledger.blueprint.progress", ghost.done(), ghost.total())
					.withColor(ghost.done() == ghost.total() ? LedgerBookScreen.GOOD : LedgerBookScreen.INK);
				if (ghost.wrong() > 0) {
					progress.append(Component.translatable("fairtrade.ledger.blueprint.in_the_way", ghost.wrong()).withColor(LedgerBookScreen.BAD));
				}

				graphics.text(font, progress, x, y + 2, LedgerBookScreen.INK, false);
			}

			this.link(screen, graphics, Component.translatable("fairtrade.ledger.blueprint.move"), x, y + ROW, true, mouseX, mouseY);
			this.link(screen, graphics, Component.translatable("fairtrade.ledger.blueprint.hide"), x, y + ROW * 2, true, mouseX, mouseY);
			this.link(screen, graphics, Component.translatable("fairtrade.ledger.blueprint.layers", ghost.layersText()), x, y + ROW * 3, true, mouseX, mouseY);
			if (creative()) {
				this.link(screen, graphics, Component.translatable("fairtrade.ledger.blueprint.build_now"), x, y + ROW * 4,
					!ghost.following() && ghost.done() < ghost.total(), mouseX, mouseY);
				this.link(screen, graphics, Component.translatable("fairtrade.ledger.blueprint.build_style",
					Component.translatable(ConfigManager.get().client.animatedBuild ? "fairtrade.ledger.blueprint.build_style.animated"
						: "fairtrade.ledger.blueprint.build_style.instant")), x, y + ROW * 5, true, mouseX, mouseY);
			}
		}

		/** Block by block or all at once: the player's own setting, saved like the settings screen saves it. */
		private static void toggleBuildStyle() {
			FairTradeConfig edited = ConfigManager.copy();
			edited.client.animatedBuild = !edited.client.animatedBuild;
			IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
			if (server != null) {
				server.execute(() -> ConfigManager.apply(edited));
			} else {
				ConfigManager.apply(edited);
			}
		}

		private static boolean creative() {
			Minecraft minecraft = Minecraft.getInstance();
			return minecraft.player != null && minecraft.player.isCreative();
		}

		private void link(LedgerBookScreen screen, GuiGraphicsExtractor graphics, Component text, int x, int y, boolean enabled, int mouseX, int mouseY) {
			boolean hovered = enabled && screen.over(mouseX, mouseY, x, y, LedgerBookScreen.TEXT_W, ROW);
			if (hovered) {
				graphics.fill(x - 2, y, x + LedgerBookScreen.TEXT_W, y + ROW, LedgerBookScreen.HOVER);
			}

			Component shown = hovered ? text.copy().withStyle(style -> style.withUnderlined(true)) : text;
			graphics.text(screen.font(), shown, x, y + 2, enabled ? LedgerBookScreen.LINK : LedgerBookScreen.INK_MUTED, false);
		}

		@Override
		public boolean click(LedgerBookScreen screen, int x, int y, int mouseX, int mouseY) {
			int row = (mouseY - y) / ROW;
			BlueprintGhost ghost = BlueprintGhost.of(this.blueprint.id()).orElse(null);
			if (ghost == null) {
				return row == 0 && screen.showInWorld();
			}

			switch (row) {
				case 1 -> screen.moveGhost();
				case 2 -> BlueprintGhost.hide();
				case 3 -> screen.nextGhostLayers();
				case 4 -> {
					if (!creative() || ghost.following()) {
						return false;
					}

					ghost.buildNow();
				}
				case 5 -> {
					if (!creative()) {
						return false;
					}

					toggleBuildStyle();
				}
				default -> {
					return false;
				}
			}

			return true;
		}
	}

	/** Up to two materials side by side: the item, then how many the player carries of how many it takes. */
	record MaterialRow(List<BlueprintMaterials.Material> materials) implements Element {
		private static final int COLUMN_W = LedgerBookScreen.TEXT_W / 2;

		@Override
		public int height() {
			return 20;
		}

		@Override
		public void draw(LedgerBookScreen screen, GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY) {
			for (int i = 0; i < this.materials.size(); i++) {
				BlueprintMaterials.Material material = this.materials.get(i);
				int columnX = x + i * COLUMN_W;
				ItemStack stack = new ItemStack(material.item());
				graphics.blit(RenderPipelines.GUI_TEXTURED, LedgerBookScreen.TEXTURE, columnX, y + 1, LedgerBookScreen.SLOT_U, LedgerBookScreen.SLOT_V, 18, 18,
					LedgerBookScreen.TEXTURE_W, LedgerBookScreen.TEXTURE_H);
				graphics.item(stack, columnX + 1, y + 2);
				int carried = screen.carried(material.item());
				String count = carried + "/" + material.count();
				graphics.text(screen.font(), count, columnX + 22, y + 6, carried >= material.count() ? LedgerBookScreen.GOOD : LedgerBookScreen.BAD, false);
				if (screen.over(mouseX, mouseY, columnX, y + 1, 18, 18)) {
					List<Component> tooltip = new ArrayList<>(screen.itemTooltip(stack));
					tooltip.add(Component.translatable("fairtrade.ledger.blueprint.material", material.count(), carried));
					graphics.setComponentTooltipForNextFrame(screen.font(), tooltip, screen.screenX(mouseX), screen.screenY(mouseY));
				}
			}
		}
	}
}
