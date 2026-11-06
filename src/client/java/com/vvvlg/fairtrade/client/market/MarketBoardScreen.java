package com.vvvlg.fairtrade.client.market;

import com.vvvlg.fairtrade.client.platform.ClientPlatform;
import com.vvvlg.fairtrade.core.Compass;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.PriceMath;
import com.vvvlg.fairtrade.core.SearchQuery;
import com.vvvlg.fairtrade.market.MarketListing;
import com.vvvlg.fairtrade.market.MarketView;
import com.vvvlg.fairtrade.network.LocateTraderPayload;
import com.vvvlg.fairtrade.network.MarketBoardPayload;

import it.unimi.dsi.fastutil.objects.Object2IntMap;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * The market board: every trader around the board with its shop, status, distance and offers. Enchanted books are
 * spelled out, the search box filters by item, enchantment, profession or name, and clicking a trader makes it glow.
 */
public class MarketBoardScreen extends Screen {
	private static final Component SEARCH_HINT = Component.translatable("fairtrade.board.search").withStyle(EditBox.SEARCH_HINT_STYLE);
	private static final Component HINT = Component.translatable("fairtrade.board.hint");
	private static final Component OPEN = Component.translatable("fairtrade.board.open");
	private static final Component CLOSED = Component.translatable("fairtrade.board.closed");
	private static final Component NEEDS = Component.translatable("fairtrade.board.market.needs");
	private static final Component NO_NEEDS = Component.translatable("fairtrade.board.market.no_needs");
	private static final Component EMPTY_WAREHOUSE = Component.translatable("fairtrade.board.market.empty");

	private static final int WHITE = 0xFFFFFFFF;
	private static final int GRAY = 0xFFAAAAAA;
	private static final int GREEN = 0xFF55FF55;
	private static final int RED = 0xFFFF5555;
	private static final int YELLOW = 0xFFFFFF55;
	private static final int GOLD = 0xFFFFAA00;
	private static final int PURPLE = 0xFFFF55FF;
	private static final int OUT_OF_STOCK = 0xFF7F2020;

	private static final int MAX_ROW_WIDTH = 380;
	private static final int LIST_TOP = 44;
	/** The village warehouse strip between the search box and the list. */
	private static final int MARKET_HEIGHT = 22;
	private static final int LIST_BOTTOM_MARGIN = 40;
	private static final int ROW_HEIGHT = 44;
	private static final int ROW_HEIGHT_WITH_BOOKS = 54;
	private static final int TEXT_LEFT = 20;
	private static final int SLOT = 18;
	/** A trader this many blocks above or below the player gets an "N up" / "N down" note. */
	private static final int NOTABLE_HEIGHT = 4;

	private final MarketBoardPayload data;
	private final List<Row> rows;
	private @Nullable EditBox search;
	private @Nullable TraderList list;
	private String queryText = "";
	private SearchQuery query = SearchQuery.parse("");

	public MarketBoardScreen(MarketBoardPayload data) {
		super(Component.translatable("block.fairtrade.market_board"));
		this.data = data;
		this.rows = data.listings().stream().map(Row::of).toList();
	}

	@Override
	protected void init() {
		int rowWidth = this.rowWidth();
		this.search = this.addRenderableWidget(new EditBox(this.font, (this.width - rowWidth) / 2, 22, rowWidth, 16, SEARCH_HINT));
		this.search.setHint(SEARCH_HINT);
		this.search.setMaxLength(64);
		this.search.setValue(this.queryText);
		this.search.setResponder(this::onSearch);
		this.list = this.addRenderableWidget(new TraderList(this.minecraft, this.width, this.height - this.listTop() - LIST_BOTTOM_MARGIN, this.listTop()));
		this.list.show(this.visibleRows());
		this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
			.bounds(this.width / 2 - 60, this.height - 26, 120, 20)
			.build());
	}

	@Override
	protected void setInitialFocus() {
		if (this.search != null) {
			this.setInitialFocus(this.search);
		} else {
			super.setInitialFocus();
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		Component title = Component.translatable("fairtrade.board.title", this.data.listings().size(), this.data.radius());
		graphics.centeredText(this.font, title, this.width / 2, 8, WHITE);
		if (this.list != null && this.list.children().isEmpty()) {
			Component empty = Component.translatable(this.query.isEmpty() ? "fairtrade.board.empty" : "fairtrade.board.no_match");
			graphics.centeredText(this.font, empty, this.width / 2, this.listTop() + 16, GRAY);
		}

		this.data.market().ifPresent(market -> this.market(graphics, market, mouseX, mouseY));

		// The village calendar's news, when there is some, in the hint's place.
		Component bottom = this.data.news().orElse(HINT);
		graphics.centeredText(this.font, bottom, this.width / 2, this.height - LIST_BOTTOM_MARGIN + 2, this.data.news().isPresent() ? GOLD : GRAY);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Traders currently listed (after the search filter), for tests. */
	public List<MarketListing> visibleListings() {
		return this.list == null ? List.of() : this.list.children().stream().map(entry -> entry.row.listing()).toList();
	}

	/** The village warehouse shown, for tests. */
	public Optional<MarketView> market() {
		return this.data.market();
	}

	/** Middle of the n-th listed trader in GUI coordinates, for tests that click it. */
	public int[] rowCenter(int index) {
		TraderEntry entry = Objects.requireNonNull(this.list).children().get(index);
		return new int[] {entry.getContentXMiddle(), entry.getContentYMiddle()};
	}

	private int rowWidth() {
		return Math.min(this.width - 24, MAX_ROW_WIDTH);
	}

	private int listTop() {
		return LIST_TOP + (this.data.market().isPresent() ? MARKET_HEIGHT : 0);
	}

	/** Today's needs, then the rest of the warehouse, each good outlined by how much of it there is. */
	private void market(GuiGraphicsExtractor graphics, MarketView market, int mouseX, int mouseY) {
		int left = (this.width - this.rowWidth()) / 2;
		int right = left + this.rowWidth();
		int y = LIST_TOP + 2;
		int x = this.label(graphics, NEEDS, left, y, WHITE);
		List<MarketView.Good> needs = market.needs();
		if (needs.isEmpty()) {
			x = this.label(graphics, NO_NEEDS, x, y, GRAY);
		}

		for (MarketView.Good good : needs) {
			x = this.good(graphics, good, x, y, right, mouseX, mouseY);
		}

		if (!market.demand().isEmpty()) {
			x = this.label(graphics, Component.translatable("fairtrade.board.market.demand"), x + 8, y, WHITE);
			for (MarketView.Hot hot : market.demand()) {
				x = this.hot(graphics, hot, x, y, right, mouseX, mouseY);
			}
		}

		x = this.label(graphics, Component.translatable("fairtrade.board.market.stock", market.villagers()), x + 8, y, WHITE);
		if (market.goods().isEmpty()) {
			this.label(graphics, EMPTY_WAREHOUSE, x, y, GRAY);
		}

		for (MarketView.Good good : market.goods()) {
			if (!good.needed()) {
				x = this.good(graphics, good, x, y, right, mouseX, mouseY);
			}
		}
	}

	private int label(GuiGraphicsExtractor graphics, Component text, int x, int y, int color) {
		graphics.text(this.font, text, x, y + 4, color);
		return x + this.font.width(text) + 4;
	}

	private int hot(GuiGraphicsExtractor graphics, MarketView.Hot hot, int x, int y, int right, int mouseX, int mouseY) {
		if (x + 16 > right) {
			return x;
		}

		graphics.outline(x - 1, y - 1, 18, 18, RED);
		graphics.item(hot.item(), x, y);
		if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) {
			graphics.setComponentTooltipForNextFrame(this.font, List.of(hot.item().getHoverName(),
				Component.translatable("fairtrade.board.market.demand.line", hot.percent(), hot.days()).withStyle(ChatFormatting.RED)), mouseX, mouseY);
		}

		return x + SLOT;
	}

	private int good(GuiGraphicsExtractor graphics, MarketView.Good good, int x, int y, int right, int mouseX, int mouseY) {
		if (x + 16 > right) {
			return x;
		}

		int color = switch (good.marketLevel()) {
			case DEFICIT -> GREEN;
			case SURPLUS -> GOLD;
			case FULL -> RED;
			case NORMAL -> 0;
		};
		if (color != 0) {
			graphics.outline(x - 1, y - 1, 18, 18, color);
		}

		graphics.item(good.item(), x, y);
		if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) {
			graphics.setComponentTooltipForNextFrame(this.font, goodTooltip(good), mouseX, mouseY);
		}

		return x + SLOT;
	}

	private static List<Component> goodTooltip(MarketView.Good good) {
		List<Component> lines = new ArrayList<>();
		lines.add(good.item().getHoverName());
		if (good.needed()) {
			lines.add(Component.translatable("fairtrade.board.market.needed").withStyle(ChatFormatting.YELLOW));
		}

		ChatFormatting color = switch (good.marketLevel()) {
			case DEFICIT -> ChatFormatting.GREEN;
			case SURPLUS -> ChatFormatting.GOLD;
			case FULL -> ChatFormatting.RED;
			case NORMAL -> ChatFormatting.GRAY;
		};
		lines.add(Component.translatable("fairtrade.board.market.level." + good.marketLevel().key()).withStyle(color));
		lines.add(Component.translatable("fairtrade.board.market.days", good.days()).withStyle(ChatFormatting.GRAY));
		if (good.percent() != 0) {
			lines.add(Component.translatable("fairtrade.board.market.price", PriceMath.percentText(1.0 + good.percent() / 100.0)).withStyle(ChatFormatting.GRAY));
		}

		return lines;
	}

	private List<Row> visibleRows() {
		return this.rows.stream().filter(row -> this.query.matches(row.texts())).toList();
	}

	private void onSearch(String text) {
		this.queryText = text;
		this.query = SearchQuery.parse(text);
		if (this.list != null) {
			this.list.show(this.visibleRows());
		}
	}

	private void locate(Row row) {
		if (ClientPlatform.INSTANCE.canSend(LocateTraderPayload.TYPE)) {
			ClientPlatform.INSTANCE.send(new LocateTraderPayload(this.data.board(), row.listing().entityId()));
		}

		this.onClose();
	}

	/**
	 * A trader prepared for display and search.
	 *
	 * @param name        profession, own name and level
	 * @param books       enchantments of the enchanted books it sells, empty if none
	 * @param texts       everything the search looks at
	 * @param offerTexts  per offer: result, costs and enchantment names
	 */
	private record Row(MarketListing listing, Component name, Component books, List<String> texts, List<List<String>> offerTexts) {
		static Row of(MarketListing listing) {
			MutableComponent name = listing.profession().copy();
			listing.customName().ifPresent(custom -> name.append(" \"").append(custom).append("\""));
			name.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
				.append(Component.translatable("merchant.level." + Mth.clamp(listing.villagerLevel(), 1, 5)).withStyle(ChatFormatting.GRAY));

			List<String> texts = new ArrayList<>();
			texts.add(listing.profession().getString());
			listing.customName().ifPresent(custom -> texts.add(custom.getString()));

			MutableComponent books = Component.empty();
			List<List<String>> offerTexts = new ArrayList<>();
			for (MerchantOffer offer : listing.offers()) {
				List<String> offerText = new ArrayList<>();
				ItemStack result = offer.getResult();
				offerText.add(result.getHoverName().getString());
				offerText.add(offer.getCostA().getHoverName().getString());
				if (!offer.getCostB().isEmpty()) {
					offerText.add(offer.getCostB().getHoverName().getString());
				}

				for (Component enchantment : enchantmentNames(result.get(DataComponents.ENCHANTMENTS))) {
					offerText.add(enchantment.getString());
				}

				for (Component enchantment : enchantmentNames(result.get(DataComponents.STORED_ENCHANTMENTS))) {
					offerText.add(enchantment.getString());
					if (!books.getSiblings().isEmpty()) {
						books.append(", ");
					}

					books.append(enchantment.getString());
				}

				texts.addAll(offerText);
				offerTexts.add(offerText);
			}

			return new Row(listing, name, books, texts, offerTexts);
		}

		boolean hasBooks() {
			return !this.books.getSiblings().isEmpty();
		}

		private static List<Component> enchantmentNames(@Nullable ItemEnchantments enchantments) {
			List<Component> names = new ArrayList<>();
			if (enchantments != null) {
				for (Object2IntMap.Entry<Holder<Enchantment>> entry : enchantments.entrySet()) {
					names.add(Enchantment.getFullname(entry.getKey(), entry.getIntValue()));
				}
			}

			return names;
		}
	}

	private class TraderList extends ObjectSelectionList<TraderEntry> {
		TraderList(Minecraft minecraft, int width, int height, int y) {
			super(minecraft, width, height, y, ROW_HEIGHT);
		}

		void show(List<Row> rows) {
			this.clearEntries();
			for (Row row : rows) {
				this.addEntry(new TraderEntry(row), row.hasBooks() ? ROW_HEIGHT_WITH_BOOKS : ROW_HEIGHT);
			}

			this.setScrollAmount(0.0);
		}

		@Override
		public int getRowWidth() {
			return MarketBoardScreen.this.rowWidth();
		}
	}

	private class TraderEntry extends ObjectSelectionList.Entry<TraderEntry> {
		private final Row row;

		TraderEntry(Row row) {
			this.row = row;
		}

		@Override
		public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
			Font font = MarketBoardScreen.this.font;
			MarketListing listing = this.row.listing();
			int x = this.getContentX();
			int y = this.getContentY();
			int right = this.getContentRight();
			int textX = x + TEXT_LEFT;

			if (hovered) {
				graphics.fill(x - 1, y - 1, right + 1, this.getContentBottom() + 1, 0x20FFFFFF);
			}

			graphics.item(listing.icon(), x, y + 2);
			Component status = listing.open() ? OPEN : CLOSED;
			int statusWidth = font.width(status);
			graphics.text(font, status, right - statusWidth, y + 2, listing.open() ? GREEN : RED);
			text(graphics, font, this.row.name(), textX, y + 2, right - statusWidth - 6 - textX, WHITE);
			text(graphics, font, details(listing), textX, y + 13, right - textX, GRAY);

			int offersY = y + 24;
			if (this.row.hasBooks()) {
				text(graphics, font, this.row.books(), textX, y + 24, right - textX, PURPLE);
				offersY = y + 35;
			}

			this.offers(graphics, font, textX, offersY, right, mouseX, mouseY);
		}

		private void offers(GuiGraphicsExtractor graphics, Font font, int left, int top, int right, int mouseX, int mouseY) {
			List<MerchantOffer> offers = this.row.listing().offers();
			int x = left;
			for (int i = 0; i < offers.size() && x + 16 <= right; i++, x += SLOT) {
				MerchantOffer offer = offers.get(i);
				ItemStack result = offer.getResult();
				if (offer.isOutOfStock()) {
					graphics.outline(x - 1, top - 1, 18, 18, OUT_OF_STOCK);
				} else if (!MarketBoardScreen.this.query.isEmpty() && this.row.offerTexts().get(i).stream().anyMatch(MarketBoardScreen.this.query::matchesAny)) {
					graphics.outline(x - 1, top - 1, 18, 18, YELLOW);
				}

				graphics.item(result, x, top);
				graphics.itemDecorations(font, result, x, top);
				if (mouseX >= x && mouseX < x + 16 && mouseY >= top && mouseY < top + 16) {
					graphics.setComponentTooltipForNextFrame(font, tooltip(offer), mouseX, mouseY);
				}
			}
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
			MarketBoardScreen.this.locate(this.row);
			return true;
		}

		@Override
		public Component getNarration() {
			return Component.translatable("narrator.select", this.row.name());
		}
	}

	private List<Component> tooltip(MerchantOffer offer) {
		List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(this.minecraft, offer.getResult()));
		MutableComponent price = cost(offer.getCostA());
		if (!offer.getCostB().isEmpty()) {
			price.append(" + ").append(cost(offer.getCostB()));
		}

		lines.add(Component.translatable("fairtrade.board.price", price).withStyle(ChatFormatting.GREEN));
		if (offer.isOutOfStock()) {
			lines.add(Component.translatable("fairtrade.board.out_of_stock").withStyle(ChatFormatting.RED));
		}

		return lines;
	}

	private static MutableComponent cost(ItemStack stack) {
		return Component.literal(stack.getCount() + " ").append(stack.getHoverName());
	}

	private Component details(MarketListing listing) {
		MutableComponent details = Component.empty();
		if (listing.tier() > 0) {
			details.append(Component.translatable("fairtrade.board.tier", Component.translatable("fairtrade.tier." + listing.tier())).withColor(tierColor(listing.tier())));
		} else {
			details.append(Component.translatable("fairtrade.board.no_shop"));
		}

		details.append(" · ").append(this.distance(listing.pos()));
		FatigueMath.Level fatigue = listing.fatigueLevel();
		if (listing.striking()) {
			// The rally explains a closed shop better than the state it causes (off hours).
			details.append(" · ").append(Component.translatable("fairtrade.board.striking"));
		} else if (fatigue == FatigueMath.Level.COLLAPSED) {
			// Sick leave explains a closed shop better than the state it causes (off hours).
			details.append(" · ").append(Component.translatable("fairtrade.fatigue.collapsed"));
		} else {
			if (!listing.open()) {
				details.append(" · ").append(Component.translatable("fairtrade.state." + listing.traderState().key()));
			}

			if (fatigue != FatigueMath.Level.RESTED) {
				details.append(" · ").append(Component.translatable("fairtrade.fatigue." + fatigue.key()));
			}
		}

		return details;
	}

	private Component distance(BlockPos pos) {
		Vec3 player = this.minecraft.player != null ? this.minecraft.player.position() : Vec3.atCenterOf(this.data.board());
		double dx = pos.getX() + 0.5 - player.x;
		double dz = pos.getZ() + 0.5 - player.z;
		long blocks = Math.round(Math.sqrt(dx * dx + dz * dz));
		Component direction = Component.translatable("fairtrade.compass.short." + Compass.of(dx, dz).key());
		MutableComponent text = Component.translatable("fairtrade.board.distance", blocks, direction);
		int dy = pos.getY() - Mth.floor(player.y);
		if (dy >= NOTABLE_HEIGHT) {
			text.append(" ").append(Component.translatable("fairtrade.board.above", dy));
		} else if (dy <= -NOTABLE_HEIGHT) {
			text.append(" ").append(Component.translatable("fairtrade.board.below", -dy));
		}

		return text;
	}

	private static int tierColor(int tier) {
		return switch (tier) {
			case 3 -> GOLD;
			case 2 -> YELLOW;
			default -> WHITE;
		};
	}

	/** Draws a line of text cut to the given width, with "..." when it doesn't fit. */
	private static void text(GuiGraphicsExtractor graphics, Font font, Component text, int x, int y, int width, int color) {
		if (width <= 0) {
			return;
		}

		FormattedText shown = text;
		if (font.width(text) > width) {
			String ellipsis = "...";
			shown = FormattedText.composite(font.substrByWidth(text, width - font.width(ellipsis)), FormattedText.of(ellipsis));
		}

		graphics.text(font, Language.getInstance().getVisualOrder(shown), x, y, color);
	}
}
