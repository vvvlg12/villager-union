package com.vvvlg.fairtrade.client.union;

import com.mojang.blaze3d.platform.InputConstants;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.market.MarketView;
import com.vvvlg.fairtrade.network.ElderSlatePayload;
import com.vvvlg.fairtrade.union.ChalkMath;
import com.vvvlg.fairtrade.union.ChalkSchedule;
import com.vvvlg.fairtrade.trust.ElderGifts;
import com.vvvlg.fairtrade.trust.ElderSlate;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import org.jspecify.annotations.Nullable;

/**
 * The elder's slate: a chalk board like the union tablet's. "The village": who keeps its laws, the goods it lacks
 * today and those dearer for being bought a lot, as items under chalk lines. "You": the player's step with a hatched
 * bar to the next, the friends, the deeds and what is held against the player, in words in survival and in numbers in
 * creative. The chalk is drawn stroke by stroke; a click or a key shows it all at once.
 */
public class ElderSlateScreen extends Screen {
	private static final int BOARD_W = 300;
	private static final int BOARD_H = 210;
	private static final int PAD = 10;
	private static final int LINE = 11;
	private static final int BUTTON_W = 80;
	private static final int BUTTON_H = 16;
	private static final int TITLE_Y = 8;
	private static final int CONTENT_Y = 26;
	private static final int ICON = 18;
	private static final int STEP_BAR = 100;

	private final ElderSlatePayload data;
	private final ChalkBoard chalkBoard = new ChalkBoard();
	private final long opened = System.nanoTime();
	private boolean you;
	private boolean skipped;
	private double pageStart;
	private double lastSound = -ChalkSchedule.SOUND_MS;
	private List<ChalkSketch.Mark> marks = List.of();
	private List<ChalkSketch.Hint> hints = List.of();
	private ChalkSchedule schedule = new ChalkSchedule(List.of());
	/** The items to draw over the chalk, once it is drawn: {x, y} by item. */
	private final List<ItemStack> items = new ArrayList<>();
	private final List<int[]> itemAt = new ArrayList<>();
	private @Nullable Button toggle;

	public ElderSlateScreen(ElderSlatePayload data) {
		super(Component.translatable("fairtrade.elder.slate.title"));
		this.data = data;
	}

	/** What the slate shows, for tests. */
	public ElderSlatePayload data() {
		return this.data;
	}

	/** Which page is shown, for tests. */
	public boolean showsYou() {
		return this.you;
	}

	private double now() {
		return (System.nanoTime() - this.opened) / 1.0E6;
	}

	private double drawTime() {
		return this.skipped ? ChalkSchedule.DRAW_MS : Math.max(0.0, this.now() - this.pageStart);
	}

	public boolean animating() {
		return !this.skipped && !ChalkSchedule.drawn(this.drawTime());
	}

	public void skipAnimation() {
		this.skipped = true;
	}

	private int left() {
		return (this.width - BOARD_W) / 2;
	}

	private int top() {
		return Math.max(ChalkBoard.FRAME + 2, (this.height - BOARD_H) / 2);
	}

	@Override
	protected void init() {
		int y = this.top() + BOARD_H - PAD - BUTTON_H + 2;
		this.toggle = this.addRenderableWidget(Button.builder(this.toggleLabel(), button -> this.flip())
			.bounds(this.left() + PAD, y, BUTTON_W, BUTTON_H).build());
		this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
			.bounds(this.left() + BOARD_W - PAD - BUTTON_W, y, BUTTON_W, BUTTON_H).build());
		this.layOut();
	}

	private Component toggleLabel() {
		return Component.translatable(this.you ? "fairtrade.elder.slate.village" : "fairtrade.elder.slate.you_page");
	}

	/** Turns to the other page; it is drawn anew. */
	public void flip() {
		this.you = !this.you;
		this.skipped = false;
		this.pageStart = this.now();
		this.lastSound = -ChalkSchedule.SOUND_MS;
		if (this.toggle != null) {
			this.toggle.setMessage(this.toggleLabel());
		}

		this.layOut();
	}

	private int width(String text) {
		return this.font.width(Component.literal(text));
	}

	private String fit(String text, int width) {
		return ChalkMath.fit(text, width, this::width);
	}

	private void layOut() {
		ChalkSketch sketch = new ChalkSketch(this.you ? 6L : 5L);
		this.items.clear();
		this.itemAt.clear();
		int x = this.left() + PAD;
		int width = BOARD_W - 2 * PAD;
		int y = this.top() + TITLE_Y;
		String page = Component.translatable(this.you ? "fairtrade.elder.slate.you_page" : "fairtrade.elder.slate.village").getString();
		sketch.text(page, x, y, Chalk.WHITE);
		String elder = this.fit(this.data.elder().getString(), width - this.width(page) - 12);
		sketch.text(elder, x + width - this.width(elder), y, Chalk.WHITE);
		sketch.stroke(x - 2, y + 11, x + width + 2, y + 11, Chalk.WHITE);
		if (this.you) {
			this.youPage(sketch, x, this.top() + CONTENT_Y, width);
		} else {
			this.villagePage(sketch, x, this.top() + CONTENT_Y, width);
		}

		this.marks = sketch.marks();
		this.hints = sketch.hints();
		this.schedule = new ChalkSchedule(sketch.weights());
	}

	private int lines(ChalkSketch sketch, String text, int x, int y, int width, int rgb) {
		for (String line : ChalkMath.wrap(text, width, this::width)) {
			sketch.text(line, x, y, rgb);
			y += LINE;
		}

		return y;
	}

	private void villagePage(ChalkSketch sketch, int x, int y, int width) {
		y = this.lines(sketch, this.data.where().getString(), x, y, width, Chalk.WHITE) + 2;
		Component keeper = this.data.keeper().getString().isEmpty() ? Component.translatable("fairtrade.elder.slate.no_keeper")
			: Component.translatable("fairtrade.elder.slate.keeper", this.data.keeper());
		y = this.lines(sketch, keeper.getString(), x, y, width, Chalk.WHITE) + 6;

		String needs = Component.translatable("fairtrade.elder.slate.needs").getString().strip();
		if (this.data.needs().isEmpty()) {
			needs = needs + " " + Component.translatable("fairtrade.elder.slate.needs.none").getString();
		}

		y = this.lines(sketch, needs, x, y, width, Chalk.WHITE) + 2;
		// While the elder takes parcels: how many of each make one, in chalk under it, and how many more today.
		int gifts = this.data.gifts();
		List<String> parcels = new ArrayList<>();
		if (gifts > 0) {
			for (ItemStack good : this.data.needs()) {
				parcels.add("x" + good.getCount());
			}
		}

		y = this.icons(sketch, this.data.needs(), parcels, Chalk.GREEN, x, y, width) + 4;
		if (!this.data.needs().isEmpty() && gifts != ElderGifts.NOT_TAKEN) {
			Component line = gifts > 0 ? Component.translatable("fairtrade.elder.slate.gifts.how", gifts)
				: Component.translatable(gifts == ElderGifts.FULL ? "fairtrade.gift.full" : "fairtrade.gift.day_done");
			y = this.lines(sketch, line.getString(), x, y, width, gifts > 0 ? Chalk.GREEN : Chalk.WHITE) + 4;
		}

		if (!this.data.penance().isEmpty()) {
			// What the village lacks today is not what an outcast was asked for: say where that is.
			y = this.lines(sketch, Component.translatable("fairtrade.elder.slate.penance.see").getString(), x, y, width, Chalk.RED) + 4;
		}

		if (!this.data.demand().isEmpty()) {
			y = this.lines(sketch, Component.translatable("fairtrade.elder.slate.demand").getString(), x, y, width, Chalk.WHITE) + 2;
			List<ItemStack> hot = new ArrayList<>();
			List<String> labels = new ArrayList<>();
			for (MarketView.Hot good : this.data.demand()) {
				hot.add(good.item());
				labels.add("+" + good.percent() + "%");
			}

			this.icons(sketch, hot, labels, Chalk.RED, x, y, width);
		}
	}

	/** A row of goods, each under a chalk box (the item itself is drawn once the chalk is), a label under it if given. */
	private int icons(ChalkSketch sketch, List<ItemStack> goods, List<String> labels, int rgb, int x, int y, int width) {
		int step = labels.isEmpty() ? ICON + 4 : ICON + 16;
		int perRow = Math.max(1, width / step);
		int bottom = y;
		for (int i = 0; i < goods.size(); i++) {
			int cellX = x + i % perRow * step;
			int cellY = y + i / perRow * (ICON + (labels.isEmpty() ? 4 : 14));
			sketch.box(cellX, cellY, ICON, ICON, Chalk.WHITE);
			this.items.add(goods.get(i));
			this.itemAt.add(new int[] {cellX + 1, cellY + 1});
			sketch.hint(cellX, cellY, ICON, ICON, List.of(goods.get(i).getHoverName()));
			if (i < labels.size()) {
				sketch.text(labels.get(i), cellX, cellY + ICON + 2, rgb);
			}

			bottom = cellY + ICON + (labels.isEmpty() ? 0 : 12);
		}

		// Goods are drawn one apiece: a count, if there is one to tell, is in chalk under each.
		for (int i = this.items.size() - goods.size(); i < this.items.size(); i++) {
			this.items.set(i, this.items.get(i).copyWithCount(1));
		}

		return bottom;
	}

	private void youPage(ChalkSketch sketch, int x, int y, int width) {
		ElderSlatePayload.You you = this.data.you();
		boolean exact = this.data.exact();
		if (you.step().isEmpty()) {
			this.lines(sketch, Component.translatable("fairtrade.elder.slate.how").getString(), x, y, width, Chalk.WHITE);
			return;
		}

		TrustMath.Step step = TrustMath.Step.byKey(you.step());
		boolean top = step == TrustMath.Step.KEEPER;
		int rgb = step == TrustMath.Step.OUTCAST ? Chalk.RED : top ? Chalk.GREEN : Chalk.WHITE;
		String name = Component.translatable("fairtrade.trust.step." + you.step()).getString();
		sketch.text(name, x, y, rgb);
		y += LINE + 2;
		sketch.hatch(x, y, STEP_BAR, 7, you.progress() / 100.0, rgb);
		sketch.stroke(x, y + 8, x + STEP_BAR, y + 8, Chalk.WHITE);
		Component next = top ? Component.translatable("fairtrade.tablet.villages.top")
			: exact ? Component.literal(you.trust() + " / " + you.nextAt())
			: Component.translatable("fairtrade.tablet.villages.next", Component.translatable("fairtrade.trust.step." + step.next().key()));
		sketch.text(this.fit(next.getString(), width - STEP_BAR - 8), x + STEP_BAR + 8, y, Chalk.WHITE);
		y += LINE + 8;

		y = this.lines(sketch, Component.translatable("fairtrade.elder.slate.friends", you.friends(), you.of()).getString(), x, y, width, Chalk.WHITE) + 2;
		Component deeds = exact ? Component.translatable("fairtrade.elder.slate.deeds.exact", you.deeds(), you.deedsCap())
			: Component.translatable("fairtrade.elder.slate.deeds", Component.translatable("fairtrade.elder.slate.deeds." + ElderSlate.deedsWord(you.deeds(), you.deedsCap())));
		y = this.lines(sketch, deeds.getString(), x, y, width, you.deeds() < 0 ? Chalk.RED : Chalk.WHITE) + 2;
		String word = ElderSlate.grievanceWord(you.grievance(), you.threshold());
		Component grievance = exact ? Component.translatable("fairtrade.elder.slate.grievance.exact", you.grievance())
			: Component.translatable("fairtrade.elder.slate.grievance", Component.translatable("fairtrade.elder.slate.grievance." + word));
		y = this.lines(sketch, grievance.getString(), x, y, width, word.equals("nothing") ? Chalk.WHITE : Chalk.RED) + 2;
		if (you.remembered()) {
			y = this.lines(sketch, Component.translatable("fairtrade.elder.slate.remembered").getString(), x, y, width, Chalk.GREEN) + 2;
		}

		y += 6;
		if (!this.data.penance().isEmpty()) {
			// An outcast: what to bring the elder to be taken back, the count still missing under each.
			y = this.lines(sketch, Component.translatable("fairtrade.elder.slate.penance").getString(), x, y, width, Chalk.RED) + 2;
			List<String> counts = new ArrayList<>();
			for (ItemStack good : this.data.penance()) {
				counts.add(Integer.toString(good.getCount()));
			}

			this.icons(sketch, this.data.penance(), counts, Chalk.RED, x, y, width);
			return;
		}

		if (this.data.scarDays() > 0) {
			y = this.lines(sketch, Component.translatable("fairtrade.elder.slate.scar", this.data.scarDays()).getString(), x, y, width, Chalk.WHITE) + 4;
		}

		this.lines(sketch, Component.translatable("fairtrade.elder.slate.how").getString(), x, y, width, Chalk.WHITE);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (this.animating()) {
			this.skipAnimation();
			return true;
		}

		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (this.animating() && event.key() != InputConstants.KEY_ESCAPE) {
			this.skipAnimation();
			return true;
		}

		return super.keyPressed(event);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		this.chalkBoard.draw(graphics, this.left(), this.top(), BOARD_W, BOARD_H);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		double drawMs = this.drawTime();
		Chalk chalk = new Chalk(graphics, this.font);
		for (int i = 0; i < this.marks.size(); i++) {
			double progress = this.schedule.progress(i, drawMs);
			if (progress <= 0.0) {
				break;
			}

			this.marks.get(i).draw().draw(chalk, progress);
		}

		if (!this.skipped && ChalkSchedule.soundDue(this.lastSound, drawMs)) {
			this.lastSound = drawMs;
			this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BRUSH_GENERIC, 1.35F, 0.15F));
		}

		if (this.animating()) {
			return;
		}

		for (int i = 0; i < this.items.size(); i++) {
			graphics.item(this.items.get(i), this.itemAt.get(i)[0], this.itemAt.get(i)[1]);
		}

		for (ChalkSketch.Hint hint : this.hints) {
			if (hint.over(mouseX, mouseY)) {
				graphics.setComponentTooltipForNextFrame(this.font, hint.lines(), mouseX, mouseY);
				break;
			}
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
