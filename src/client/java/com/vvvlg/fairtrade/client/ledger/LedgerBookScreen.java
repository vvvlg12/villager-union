package com.vvvlg.fairtrade.client.ledger;

import com.mojang.blaze3d.platform.InputConstants;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.blueprint.BlueprintShape;
import com.vvvlg.fairtrade.blueprint.BlueprintSummary;
import com.vvvlg.fairtrade.client.blueprint.BlueprintGhost;
import com.vvvlg.fairtrade.client.platform.ClientPlatform;
import com.vvvlg.fairtrade.core.Compass;
import com.vvvlg.fairtrade.ledger.ProfessionInfo;
import com.vvvlg.fairtrade.ledger.VillageInfo;
import com.vvvlg.fairtrade.network.BlueprintPlanPayload;
import com.vvvlg.fairtrade.network.BlueprintRequestPayload;
import com.vvvlg.fairtrade.network.LedgerBookPayload;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;

import org.jspecify.annotations.Nullable;

/**
 * The ledger as a book: an album with four tabs (guide, professions, village, blueprints) and pages turned with the
 * arrows, the mouse wheel or the arrow keys. Content flows over the pages by itself (see {@link Flow}). The
 * texture and its layout come from tools/LedgerBookTexture.java; the numbers here must match it.
 */
public class LedgerBookScreen extends Screen {
	static final Identifier TEXTURE = FairTrade.id("textures/gui/ledger_book.png");
	static final int TEXTURE_W = 512;
	static final int TEXTURE_H = 256;
	static final int SPREAD_W = 396;
	static final int SPREAD_H = 200;
	/** The ribbon hangs this far below the cover. */
	static final int RIBBON_H = 8;
	static final int TAB_W = 26;
	static final int TAB_H = 20;
	static final int TAB_SELECTED_H = 23;
	static final int TAB_U = 404;
	static final int TAB_STEP = 30;
	static final int TAB_LEFT = 14;
	/** How far the tabs stick out over the cover. */
	static final int TAB_RISE = 19;
	static final int ARROW_U = 404;
	static final int ARROW_V = 52;
	static final int ARROW_W = 18;
	static final int ARROW_H = 11;
	static final int PHOTO_U = 404;
	static final int PHOTO_V = 84;
	static final int PHOTO_W = 64;
	static final int PHOTO_H = 80;
	static final int SLOT_U = 450;
	static final int SLOT_V = 52;
	/** Ids of the photo villagers, which are never in the world. */
	static final int PHOTO_ID = -1_000_000;

	/** The text area of each page, in book coordinates. */
	static final int LEFT_TEXT_X = 20;
	static final int RIGHT_TEXT_X = 218;
	static final int TEXT_W = 164;
	static final int TEXT_TOP = 17;
	static final int TEXT_BOTTOM = 174;
	static final int ARROW_Y = 178;

	static final int INK = 0xFF3B3326;
	static final int INK_MUTED = 0xFF7A705C;
	static final int HEADING = 0xFF25306A;
	static final int LINK = 0xFF2E5AA8;
	static final int GOOD = 0xFF2E7D32;
	/** Points of what a tier can't do without. */
	static final int MUST = 0xFFB8862B;
	static final int BAD = 0xFFA83232;
	static final int LINE_H = 9;
	static final int HOVER = 0x30465E9C;

	/** Where the book was left, so the next opening continues there. */
	private static Tab lastTab = Tab.GUIDE;
	private static @Nullable Identifier lastProfession;
	private static int lastSpread;
	private static int lastVillager = -1;
	private static @Nullable Identifier lastBlueprint;
	private static int lastLayer;

	private final LedgerBookPayload data;
	private final Map<Identifier, Villager> photos = new HashMap<>();
	/** Blocks of the blueprints opened, as the server sent them. */
	private final Map<Identifier, BlueprintShape> plans = new HashMap<>();
	private final Set<Identifier> requested = new HashSet<>();
	private Tab tab = lastTab;
	private @Nullable ProfessionInfo profession;
	private VillageInfo.@Nullable Villager villager;
	private @Nullable BlueprintSummary blueprint;
	/** The blueprint's layer shown on its plan, 0 at the ground. */
	private int layer;
	private int spread;
	private List<Page> pages = List.of();
	private float scale = 1.0F;
	private int left;
	private int top;

	public LedgerBookScreen(LedgerBookPayload data) {
		super(Component.translatable("item.fairtrade.ledger"));
		this.data = data;
		this.profession = this.find(data.open().isEmpty() ? lastProfession : Identifier.tryParse(data.open()));
		if (!data.open().isEmpty() && this.profession != null) {
			this.tab = Tab.PROFESSIONS;
		}

		this.villager = this.findVillager(lastVillager);
		this.blueprint = this.findBlueprint(lastBlueprint);
		this.layer = lastLayer;
		if (data.open().startsWith("villager:")) {
			this.tab = Tab.VILLAGE;
			this.profession = null;
			this.villager = this.findVillager(parseId(data.open().substring("villager:".length())));
		}

		this.spread = data.open().isEmpty() ? lastSpread : 0;
	}

	private static int parseId(String text) {
		try {
			return Integer.parseInt(text);
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	private VillageInfo.@Nullable Villager findVillager(int entityId) {
		return this.data.village().villagers().stream().filter(v -> v.listing().entityId() == entityId).findFirst().orElse(null);
	}

	private @Nullable BlueprintSummary findBlueprint(@Nullable Identifier id) {
		return id == null ? null : this.data.blueprints().stream().filter(b -> b.id().equals(id)).findFirst().orElse(null);
	}

	/** The book's sections. */
	enum Tab {
		GUIDE("guide", Items.BOOK),
		PROFESSIONS("professions", Items.EMERALD),
		VILLAGE("village", Items.BELL),
		BLUEPRINTS("blueprints", Items.FILLED_MAP);

		final String key;
		final ItemStack icon;

		Tab(String key, net.minecraft.world.item.Item icon) {
			this.key = key;
			this.icon = new ItemStack(icon);
		}
	}

	@Override
	protected void init() {
		// The whole album with its tabs and ribbon must fit; on a small screen it is drawn smaller.
		int needW = SPREAD_W + 8;
		int needH = SPREAD_H + TAB_RISE + RIBBON_H + 8;
		this.scale = Math.min(1.0F, Math.min(this.width / (float) needW, this.height / (float) needH));
		this.left = Math.round((this.width - SPREAD_W * this.scale) / 2.0F);
		this.top = Math.round((this.height - (SPREAD_H + RIBBON_H - TAB_RISE) * this.scale) / 2.0F);
		this.rebuild();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		lastTab = this.tab;
		lastProfession = this.profession != null ? this.profession.id() : null;
		lastSpread = this.spread;
		lastVillager = this.villager != null ? this.villager.listing().entityId() : -1;
		lastBlueprint = this.blueprint != null ? this.blueprint.id() : null;
		lastLayer = this.layer;
		super.onClose();
	}

	/** The tab shown, for tests. */
	public String tabKey() {
		return this.tab.key;
	}

	/** The spread shown and how many there are, for tests. */
	public int[] spreads() {
		return new int[] {this.spread, this.spreadCount()};
	}

	/** Opens a tab, for tests and the tab buttons. */
	public void openTab(String key) {
		for (Tab candidate : Tab.values()) {
			if (candidate.key.equals(key)) {
				this.tab = candidate;
				this.profession = null;
				this.villager = null;
				this.blueprint = null;
				this.spread = 0;
				this.rebuild();
			}
		}
	}

	/** Opens a profession's pages, for tests and the professions list. */
	public void openProfession(Identifier id) {
		ProfessionInfo info = this.find(id);
		if (info != null) {
			this.tab = Tab.PROFESSIONS;
			this.profession = info;
			this.spread = 0;
			this.rebuild();
		}
	}

	/** Turns to the next (1) or previous (-1) spread, for tests and the arrows. */
	public void turn(int direction) {
		int next = Math.clamp(this.spread + direction, 0, this.spreadCount() - 1);
		if (next != this.spread) {
			this.spread = next;
			this.playPageSound();
		}
	}

	private @Nullable ProfessionInfo find(@Nullable Identifier id) {
		return id == null ? null : this.data.professions().stream().filter(p -> p.id().equals(id)).findFirst().orElse(null);
	}

	private int spreadCount() {
		return Math.max(1, (this.pages.size() + 1) / 2);
	}

	private void rebuild() {
		Flow flow = new Flow(this.font);
		switch (this.tab) {
			case GUIDE -> LedgerPages.guide(this, flow);
			case PROFESSIONS -> {
				if (this.profession != null) {
					LedgerPages.profession(this, flow, this.profession);
				} else {
					LedgerPages.professions(this, flow, this.data.professions());
				}
			}
			case VILLAGE -> {
				if (this.villager != null) {
					LedgerPages.villager(this, flow, this.villager);
				} else {
					LedgerPages.village(this, flow, this.data.village());
				}
			}
			case BLUEPRINTS -> {
				if (this.blueprint != null) {
					this.requestPlan(this.blueprint.id());
					LedgerPages.blueprint(this, flow, this.blueprint);
				} else {
					LedgerPages.blueprints(this, flow, this.data.blueprints());
				}
			}
		}

		this.pages = flow.pages();
		this.spread = Math.clamp(this.spread, 0, this.spreadCount() - 1);
	}

	/** Turns straight to the spread that holds this page. */
	void jumpToPage(int page) {
		this.spread = Math.clamp(page / 2, 0, this.spreadCount() - 1);
		this.playPageSound();
	}

	/** Opens a villager's page in the village tab, for tests and the villager list. */
	public void openVillager(int entityId) {
		VillageInfo.Villager found = this.findVillager(entityId);
		if (found != null) {
			this.tab = Tab.VILLAGE;
			this.profession = null;
			this.villager = found;
			this.spread = 0;
			this.rebuild();
		}
	}

	void backToVillage() {
		this.villager = null;
		this.spread = 0;
		this.rebuild();
		this.playPageSound();
	}

	/** The villager whose page is open, -1 if none, for tests. */
	public int villagerShown() {
		return this.villager != null ? this.villager.listing().entityId() : -1;
	}

	/** Opens a blueprint's pages, for tests and the blueprint list; its blocks come from the server. */
	public void openBlueprint(Identifier id) {
		BlueprintSummary found = this.findBlueprint(id);
		if (found != null) {
			this.tab = Tab.BLUEPRINTS;
			this.profession = null;
			this.villager = null;
			this.blueprint = found;
			this.layer = BlueprintGhost.of(id).map(BlueprintGhost::layer).orElse(0);
			this.spread = 0;
			this.rebuild();
		}
	}

	void backToBlueprints() {
		this.blueprint = null;
		this.spread = 0;
		this.rebuild();
		this.playPageSound();
	}

	/** The blueprint whose pages are open, null if none, for tests. */
	public @Nullable Identifier blueprintShown() {
		return this.blueprint != null ? this.blueprint.id() : null;
	}

	private void requestPlan(Identifier id) {
		if (!this.plans.containsKey(id) && this.requested.add(id) && ClientPlatform.INSTANCE.canSend(BlueprintRequestPayload.TYPE)) {
			ClientPlatform.INSTANCE.send(new BlueprintRequestPayload(id));
		}
	}

	/** The server sent a blueprint's blocks. */
	public void acceptPlan(BlueprintPlanPayload payload) {
		this.plans.put(payload.id(), payload.shape());
		this.layer = Math.clamp(this.layer, 0, payload.shape().height() - 1);
	}

	/** The blocks of a blueprint, null until the server has sent them. */
	public @Nullable BlueprintShape plan(Identifier id) {
		return this.plans.get(id);
	}

	/** The layer the plan shows, 0 at the ground. */
	public int layer() {
		return this.layer;
	}

	/** Shows the layer above (1) or below (-1), for tests, the plan's arrows, the wheel and the up and down keys. */
	public void changeLayer(int direction) {
		BlueprintShape shape = this.blueprint != null ? this.plans.get(this.blueprint.id()) : null;
		if (shape == null) {
			return;
		}

		int next = Math.clamp(this.layer + direction, 0, shape.height() - 1);
		if (next != this.layer) {
			this.layer = next;
			BlueprintGhost.of(this.blueprint.id()).ifPresent(ghost -> ghost.setLayer(next));
			this.minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT,
				1.6F, 0.25F));
		}
	}

	/**
	 * Shows the open blueprint in the world and closes the book, so the ghost can follow the crosshair.
	 *
	 * @return false while its blocks haven't come yet
	 */
	public boolean showInWorld() {
		BlueprintShape shape = this.blueprint != null ? this.plans.get(this.blueprint.id()) : null;
		if (shape == null) {
			return false;
		}

		BlueprintGhost.show(this.blueprint.id(), LedgerPages.blueprintName(this.blueprint), shape);
		this.onClose();
		return true;
	}

	/** The ghost follows the crosshair again; the book closes so the player can look around. */
	void moveGhost() {
		BlueprintGhost.current().move();
		this.onClose();
	}

	/** The ghost shows every layer, only the plan's, or those up to it. */
	void nextGhostLayers() {
		BlueprintGhost ghost = BlueprintGhost.current();
		ghost.setLayer(this.layer);
		ghost.nextLayers();
		this.layer = ghost.layer();
	}

	/** How many of the item the player carries. */
	int carried(Item item) {
		if (this.minecraft.player == null) {
			return 0;
		}

		Inventory inventory = this.minecraft.player.getInventory();
		int count = 0;
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.is(item)) {
				count += stack.getCount();
			}
		}

		return count;
	}

	void backToProfessions() {
		this.profession = null;
		this.spread = 0;
		this.rebuild();
		this.playPageSound();
	}

	LedgerBookPayload data() {
		return this.data;
	}

	private void playPageSound() {
		this.minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.0F));
	}

	// ---- Drawing -------------------------------------------------------------------------------------------------

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		int bookX = this.bookX(mouseX);
		int bookY = this.bookY(mouseY);
		graphics.pose().pushMatrix();
		graphics.pose().translate(this.left, this.top);
		graphics.pose().scale(this.scale, this.scale);

		this.drawTabs(graphics, bookX, bookY, true);
		graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, 0, 0, 0.0F, 0.0F, SPREAD_W, SPREAD_H + RIBBON_H, TEXTURE_W, TEXTURE_H);
		this.drawTabs(graphics, bookX, bookY, false);

		List<Photo> photosToDraw = new ArrayList<>();
		for (int side = 0; side < 2; side++) {
			int index = this.spread * 2 + side;
			if (index < this.pages.size()) {
				Page page = this.pages.get(index);
				int x = side == 0 ? LEFT_TEXT_X : RIGHT_TEXT_X;
				for (Placed placed : page.elements()) {
					placed.element().draw(this, graphics, x, TEXT_TOP + placed.y(), bookX, bookY);
					if (placed.element() instanceof LedgerPages.PhotoBlock photo) {
						photosToDraw.add(new Photo(photo.profession(), photo.entityId(), x, TEXT_TOP + placed.y()));
					}
				}

				// Page number at the bottom, away from the spine.
				String number = String.valueOf(index + 1);
				int numberX = side == 0 ? LEFT_TEXT_X + 22 : RIGHT_TEXT_X + TEXT_W - 22 - this.font.width(number);
				graphics.text(this.font, number, numberX, ARROW_Y + 2, INK_MUTED, false);
			}
		}

		this.drawArrows(graphics, bookX, bookY);
		graphics.pose().popMatrix();

		// Villagers are drawn by the game's own entity preview, which works in screen coordinates.
		for (Photo photo : photosToDraw) {
			this.drawVillager(graphics, photo, mouseX, mouseY);
		}
	}

	private void drawTabs(GuiGraphicsExtractor graphics, int bookX, int bookY, boolean behind) {
		for (Tab candidate : Tab.values()) {
			boolean selected = candidate == this.tab;
			// The selected tab sits in front of the cover, the others behind it.
			if (selected == behind) {
				continue;
			}

			int x = TAB_LEFT + candidate.ordinal() * TAB_STEP;
			int height = selected ? TAB_SELECTED_H : TAB_H;
			int y = -TAB_RISE - (selected ? 3 : 0);
			graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, TAB_U, selected ? 24 : 0, TAB_W, height, TEXTURE_W, TEXTURE_H);
			graphics.item(candidate.icon, x + 5, y + (selected ? 3 : 2));

			if (this.overTab(candidate, bookX, bookY)) {
				Component name = Component.translatable("fairtrade.ledger.tab." + candidate.key);
				graphics.setComponentTooltipForNextFrame(this.font, List.of(name), this.screenX(bookX), this.screenY(bookY));
			}
		}
	}

	private void drawArrows(GuiGraphicsExtractor graphics, int bookX, int bookY) {
		if (this.spread > 0) {
			int x = LEFT_TEXT_X;
			boolean hovered = this.over(bookX, bookY, x, ARROW_Y, ARROW_W, ARROW_H);
			graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, ARROW_Y, ARROW_U, ARROW_V + (hovered ? 14 : 0), ARROW_W, ARROW_H, TEXTURE_W, TEXTURE_H);
		}

		if (this.spread < this.spreadCount() - 1) {
			int x = RIGHT_TEXT_X + TEXT_W - ARROW_W;
			boolean hovered = this.over(bookX, bookY, x, ARROW_Y, ARROW_W, ARROW_H);
			graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, ARROW_Y, ARROW_U + 22, ARROW_V + (hovered ? 14 : 0), ARROW_W, ARROW_H,
				TEXTURE_W, TEXTURE_H);
		}
	}

	private void drawVillager(GuiGraphicsExtractor graphics, Photo photo, int mouseX, int mouseY) {
		// The villager itself if the client has it, else one of its profession made for the photo.
		Villager villager = photo.entityId() >= 0 && this.minecraft.level != null && this.minecraft.level.getEntity(photo.entityId()) instanceof Villager real
			? real
			: photo.profession() != null ? this.photos.computeIfAbsent(photo.profession(), this::villager) : null;
		if (villager == null) {
			return;
		}

		int x0 = this.screenX(photo.x() + 4);
		int y0 = this.screenY(photo.y() + 4);
		int x1 = this.screenX(photo.x() + PHOTO_W - 4);
		int y1 = this.screenY(photo.y() + PHOTO_H - 6);
		// A window shrunk to nothing (minimised) leaves no room: a picture of no size would crash the renderer.
		if (x1 - x0 < 2 || y1 - y0 < 2) {
			return;
		}

		InventoryScreen.extractEntityInInventoryFollowsMouse(graphics, x0, y0, x1, y1, Math.max(1, Math.round(30 * this.scale)), 0.0625F,
			mouseX, mouseY, villager);
	}

	/** A villager of the profession, only for the photo: never added to the world. */
	private @Nullable Villager villager(Identifier profession) {
		if (this.minecraft.level == null) {
			return null;
		}

		Villager villager = EntityTypes.VILLAGER.create(this.minecraft.level, EntitySpawnReason.LOAD);
		if (villager != null) {
			// Renderers read the entity id; one far from any real entity's.
			villager.setId(PHOTO_ID - this.photos.size());
			try {
				villager.setVillagerData(villager.getVillagerData()
					.withProfession(this.minecraft.level.registryAccess(), ResourceKey.create(Registries.VILLAGER_PROFESSION, profession)));
			} catch (RuntimeException e) {
				// A profession only the server knows: an ordinary villager then.
				FairTrade.debug("Ledger photo without profession {}: {}", profession, e.toString());
			}
		}

		return villager;
	}

	// ---- Input ---------------------------------------------------------------------------------------------------

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		int bookX = this.bookX(event.x());
		int bookY = this.bookY(event.y());
		for (Tab candidate : Tab.values()) {
			if (this.overTab(candidate, bookX, bookY)) {
				if (candidate != this.tab) {
					this.openTab(candidate.key);
					this.playPageSound();
				}

				return true;
			}
		}

		if (this.spread > 0 && this.over(bookX, bookY, LEFT_TEXT_X, ARROW_Y, ARROW_W, ARROW_H)) {
			this.turn(-1);
			return true;
		}

		if (this.spread < this.spreadCount() - 1 && this.over(bookX, bookY, RIGHT_TEXT_X + TEXT_W - ARROW_W, ARROW_Y, ARROW_W, ARROW_H)) {
			this.turn(1);
			return true;
		}

		for (int side = 0; side < 2; side++) {
			int index = this.spread * 2 + side;
			if (index < this.pages.size()) {
				int x = side == 0 ? LEFT_TEXT_X : RIGHT_TEXT_X;
				for (Placed placed : this.pages.get(index).elements()) {
					int y = TEXT_TOP + placed.y();
					if (this.over(bookX, bookY, x, y, TEXT_W, placed.element().height()) && placed.element().click(this, x, y, bookX, bookY)) {
						return true;
					}
				}
			}
		}

		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (scrollY != 0.0 && this.elementAt(this.bookX(x), this.bookY(y)) instanceof LedgerPages.PlanView) {
			this.changeLayer(scrollY > 0.0 ? 1 : -1);
			return true;
		}

		if (scrollY != 0.0) {
			this.turn(scrollY < 0.0 ? 1 : -1);
			return true;
		}

		return super.mouseScrolled(x, y, scrollX, scrollY);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (key == InputConstants.KEY_RIGHT || key == InputConstants.KEY_PAGEDOWN) {
			this.turn(1);
			return true;
		}

		if (key == InputConstants.KEY_LEFT || key == InputConstants.KEY_PAGEUP) {
			this.turn(-1);
			return true;
		}

		if (this.blueprint != null && (key == InputConstants.KEY_UP || key == InputConstants.KEY_DOWN)) {
			this.changeLayer(key == InputConstants.KEY_UP ? 1 : -1);
			return true;
		}

		return super.keyPressed(event);
	}

	/** The element under a point of the open spread, if any. */
	private @Nullable Element elementAt(int bookX, int bookY) {
		for (int side = 0; side < 2; side++) {
			int index = this.spread * 2 + side;
			if (index < this.pages.size()) {
				int x = side == 0 ? LEFT_TEXT_X : RIGHT_TEXT_X;
				for (Placed placed : this.pages.get(index).elements()) {
					if (this.over(bookX, bookY, x, TEXT_TOP + placed.y(), TEXT_W, placed.element().height())) {
						return placed.element();
					}
				}
			}
		}

		return null;
	}

	private boolean overTab(Tab candidate, int bookX, int bookY) {
		int x = TAB_LEFT + candidate.ordinal() * TAB_STEP;
		int y = -TAB_RISE - (candidate == this.tab ? 3 : 0);
		return this.over(bookX, bookY, x, y, TAB_W, TAB_RISE + 3);
	}

	boolean over(int bookX, int bookY, int x, int y, int w, int h) {
		return bookX >= x && bookX < x + w && bookY >= y && bookY < y + h;
	}

	private int bookX(double screenX) {
		return (int) Math.floor((screenX - this.left) / this.scale);
	}

	private int bookY(double screenY) {
		return (int) Math.floor((screenY - this.top) / this.scale);
	}

	int screenX(int bookX) {
		return Math.round(this.left + bookX * this.scale);
	}

	int screenY(int bookY) {
		return Math.round(this.top + bookY * this.scale);
	}

	/** "12 blocks N" from the player, as the market board says it. */
	Component distance(BlockPos pos) {
		if (this.minecraft.player == null) {
			return Component.empty();
		}

		double dx = pos.getX() + 0.5 - this.minecraft.player.getX();
		double dz = pos.getZ() + 0.5 - this.minecraft.player.getZ();
		return Component.translatable("fairtrade.board.distance", Math.round(Math.sqrt(dx * dx + dz * dz)),
			Component.translatable("fairtrade.compass.short." + Compass.of(dx, dz).key()));
	}

	Font font() {
		return this.font;
	}

	/** Tooltip lines of an item, as in inventories. */
	List<Component> itemTooltip(ItemStack stack) {
		return Screen.getTooltipFromItem(this.minecraft, stack);
	}

	// ---- Page model ----------------------------------------------------------------------------------------------

	/** Something drawn on a page, in book coordinates. */
	interface Element {
		int height();

		void draw(LedgerBookScreen screen, GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY);

		/** @return true if the click did something */
		default boolean click(LedgerBookScreen screen, int x, int y, int mouseX, int mouseY) {
			return false;
		}
	}

	record Placed(Element element, int y) {
	}

	record Page(List<Placed> elements) {
	}

	private record Photo(@Nullable Identifier profession, int entityId, int x, int y) {
	}

	/** Lays elements out top to bottom, starting a new page when one doesn't fit. */
	static final class Flow {
		private final Font font;
		private final List<Page> pages = new ArrayList<>();
		private List<Placed> current = new ArrayList<>();
		private int y;

		Flow(Font font) {
			this.font = font;
		}

		Font font() {
			return this.font;
		}

		void add(Element element) {
			// A title keeps at least two lines of what it heads on its page.
			boolean title = element instanceof LedgerPages.Heading || element instanceof LedgerPages.SubHeading;
			int needs = element.height() + (title ? 2 * LINE_H : 0);
			if (this.y > 0 && this.y + needs > TEXT_BOTTOM - TEXT_TOP) {
				this.breakPage();
			}

			this.current.add(new Placed(element, this.y));
			this.y += element.height();
		}

		/** Text wrapped to the page width, a line at a time. */
		void text(Component text, int color) {
			for (FormattedCharSequence line : this.font.split(text, TEXT_W)) {
				this.add(new LedgerPages.Line(line, color));
			}
		}

		/** A list line: the prefix in a column of its own, the text wrapped beside it. */
		void bullet(Component prefix, int prefixColor, Component text, int color) {
			int indent = Math.max(12, this.font.width(prefix) + 4);
			List<FormattedCharSequence> lines = this.font.split(text, TEXT_W - indent);
			for (int i = 0; i < lines.size(); i++) {
				this.add(new LedgerPages.Bullet(i == 0 ? prefix : null, prefixColor, lines.get(i), color, indent));
			}
		}

		void gap(int height) {
			if (this.y > 0) {
				this.y = Math.min(this.y + height, TEXT_BOTTOM - TEXT_TOP);
			}
		}

		/** The next element starts a new page. */
		void breakPage() {
			if (!this.current.isEmpty()) {
				this.pages.add(new Page(List.copyOf(this.current)));
			}

			this.current = new ArrayList<>();
			this.y = 0;
		}

		/** The next element starts on a left page, the start of a spread. */
		void breakSpread() {
			this.breakPage();
			if (this.pages.size() % 2 == 1) {
				this.pages.add(new Page(List.of()));
			}
		}

		/** Index of the page the next element lands on (if it fits). */
		int page() {
			return this.pages.size();
		}

		List<Page> pages() {
			this.breakPage();
			return this.pages.isEmpty() ? List.of(new Page(List.of())) : List.copyOf(this.pages);
		}
	}

	static List<MerchantOffer> offers(List<MerchantOffer> all, int from, int count) {
		return all.subList(from, Math.min(all.size(), from + count));
	}
}
