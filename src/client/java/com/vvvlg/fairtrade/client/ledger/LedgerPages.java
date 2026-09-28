package com.vvvlg.fairtrade.client.ledger;

import com.vvvlg.fairtrade.client.ledger.LedgerBookScreen.Element;
import com.vvvlg.fairtrade.client.ledger.LedgerBookScreen.Flow;
import com.vvvlg.fairtrade.ledger.ProfessionInfo;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;

import org.jspecify.annotations.Nullable;

/** What the ledger book's pages say, tab by tab, and the pieces they are made of. */
final class LedgerPages {
	/** Guide chapters after the introduction, in order; texts under fairtrade.ledger.guide.<key>. */
	static final List<String> CHAPTERS = List.of("shops", "prices", "laws", "leisure", "market", "contract", "tools");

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
		flow.add(new PhotoBlock(profession));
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

	/** The village tab: live data about the village around the player comes next. */
	static void village(Flow flow) {
		flow.add(new Heading(Component.translatable("fairtrade.ledger.tab.village")));
		flow.text(Component.translatable("fairtrade.ledger.village.soon"), LedgerBookScreen.INK_MUTED);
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
		flow.bullet(Component.literal(prefix), scored.requiredFor() > 0 ? LedgerBookScreen.MUST : LedgerBookScreen.GOOD, scored.label(),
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
	record PhotoBlock(ProfessionInfo profession) implements Element {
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
			for (FormattedCharSequence line : font.split(this.profession.name(), width)) {
				graphics.text(font, line, textX, lineY, LedgerBookScreen.HEADING, false);
				lineY += 10;
			}

			lineY += 6;
			graphics.text(font, Component.translatable("fairtrade.ledger.workstation"), textX, lineY, LedgerBookScreen.INK_MUTED, false);
			lineY += 11;
			graphics.blit(RenderPipelines.GUI_TEXTURED, LedgerBookScreen.TEXTURE, textX, lineY, LedgerBookScreen.SLOT_U, LedgerBookScreen.SLOT_V,
				18, 18, LedgerBookScreen.TEXTURE_W, LedgerBookScreen.TEXTURE_H);
			ItemStack workstation = this.profession.workstation();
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
}
