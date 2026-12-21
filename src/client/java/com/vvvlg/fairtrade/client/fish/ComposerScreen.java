package com.vvvlg.fairtrade.client.fish;

import com.mojang.blaze3d.platform.InputConstants;
import com.vvvlg.fairtrade.client.platform.ClientPlatform;
import com.vvvlg.fairtrade.core.CustomSong;
import com.vvvlg.fairtrade.core.FishScore;
import com.vvvlg.fairtrade.network.SaveSongPayload;

import java.util.Arrays;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;

/**
 * The composer: a piano roll for a song of one voice. A column is a step of the song and a row is a note (the top row the
 * highest, as a note block has 25 of them); a click on a cell puts the note on that step, a click on it again takes it
 * away. The song can be listened to, then written on the blank sheet of music in hand (the server checks it again).
 */
public class ComposerScreen extends Screen {
	private static final int WHITE = 0xFFFFFFFF;
	private static final int GRAY = 0xFFAAAAAA;
	private static final int GREEN = 0xFF55FF55;
	private static final int RED = 0xFFFF5555;
	private static final int CELL_WIDTH = 9;
	private static final int CELL_HEIGHT = 5;
	private static final int VISIBLE = 32;
	private static final int ROWS = FishScore.HIGHEST - FishScore.LOWEST + 1;
	private static final int GRID_TOP = 66;
	private static final int[] STEPS = {2, 3, 4, 6, 8};
	private static final int LENGTH_STEP = 8;
	/** The notes of a note block that are the black keys, counting from its lowest (F sharp). */
	private static final int BLACK = 0b01010010101;

	private final int maxSteps;
	/** A note 0 to 24 for each step, or -1. */
	private final int[] notes;
	private int length;
	private int speed = 2;
	private int scroll;
	private EditBox nameBox;
	private Button speedButton;
	private Button saveButton;
	/** The step the listening is at, or -1 when it is not on. */
	private int playing = -1;
	private int playTicks;
	private long flashUntil;
	private Component flash = Component.empty();
	private int flashColor = GREEN;

	public ComposerScreen(int maxSteps) {
		super(Component.translatable("fairtrade.composer.title"));
		this.maxSteps = Math.max(8, maxSteps);
		this.notes = new int[this.maxSteps];
		Arrays.fill(this.notes, -1);
		this.length = Math.min(this.maxSteps, 32);
	}

	@Override
	protected void init() {
		int left = this.gridLeft();
		String typed = this.nameBox != null ? this.nameBox.getValue() : "";
		this.nameBox = this.addRenderableWidget(new EditBox(this.font, left, 18, 150, 18, Component.translatable("fairtrade.composer.name")));
		this.nameBox.setMaxLength(CustomSong.TITLE_LENGTH);
		this.nameBox.setHint(Component.translatable("fairtrade.composer.name_default"));
		this.nameBox.setValue(typed);
		this.speedButton = this.addRenderableWidget(Button.builder(this.speedLabel(), button -> this.nextSpeed())
			.tooltip(Tooltip.create(Component.translatable("fairtrade.composer.speed.tooltip"))).bounds(left, 40, 80, 20).build());
		this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.composer.less"), button -> this.resize(-LENGTH_STEP))
			.bounds(left + 84, 40, 60, 20).build());
		this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.composer.more"), button -> this.resize(LENGTH_STEP))
			.bounds(left + 148, 40, 60, 20).build());
		int bottom = this.height - 26;
		int third = (VISIBLE * CELL_WIDTH - 8) / 3;
		this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.composer.play"), button -> this.togglePlay())
			.bounds(left, bottom, third, 20).build());
		this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.composer.clear"), button -> this.clear())
			.bounds(left + third + 4, bottom, third, 20).build());
		this.saveButton = this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.composer.save"), button -> this.save())
			.bounds(left + 2 * (third + 4), bottom, third, 20).build());
	}

	private int gridLeft() {
		return (this.width - VISIBLE * CELL_WIDTH) / 2;
	}

	private Component speedLabel() {
		return Component.translatable("fairtrade.composer.speed", String.format(Locale.ROOT, "%.1f/s", 20.0 / STEPS[this.speed]));
	}

	private void nextSpeed() {
		this.speed = (this.speed + 1) % STEPS.length;
		this.speedButton.setMessage(this.speedLabel());
	}

	/** Makes the song longer or shorter by a bar. Public for tests. */
	public void resize(int by) {
		this.length = Math.clamp(this.length + by, LENGTH_STEP, this.maxSteps);
		this.scroll = Math.clamp(this.scroll, 0, Math.max(0, this.length - VISIBLE));
	}

	/** Puts a note on a step, or takes it away if it was there. Public for tests. */
	public void toggle(int step, int note) {
		if (step < 0 || step >= this.length || note < FishScore.LOWEST || note > FishScore.HIGHEST) {
			return;
		}

		this.notes[step] = this.notes[step] == note ? -1 : note;
		if (this.notes[step] >= 0) {
			this.sound(note);
		}
	}

	/** Takes away all notes. Public for tests. */
	public void clear() {
		Arrays.fill(this.notes, -1);
		this.playing = -1;
	}

	/** The note at a step, or -1. Public for tests. */
	public int noteAt(int step) {
		return this.notes[step];
	}

	/** Sets the name, as typing it does. Public for tests. */
	public void name(String title) {
		this.nameBox.setValue(title);
	}

	private void sound(int note) {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(NoteBlockInstrument.HARP.getSoundEvent().value(), FishScore.pitch(note), 0.8F));
	}

	private void togglePlay() {
		this.playing = this.playing >= 0 ? -1 : 0;
		this.playTicks = 0;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.playing < 0) {
			return;
		}

		if (this.playTicks-- > 0) {
			return;
		}

		this.playTicks = STEPS[this.speed] - 1;
		if (this.playing >= this.length) {
			this.playing = -1;
			return;
		}

		if (this.notes[this.playing] >= 0) {
			this.sound(this.notes[this.playing]);
		}

		if (this.playing >= this.scroll + VISIBLE) {
			this.scroll = Math.min(this.playing, Math.max(0, this.length - VISIBLE));
		}

		this.playing++;
	}

	/** The song as it would be saved: its steps, up to the last note. Null without a note. Public for tests. */
	public SaveSongPayload payload() {
		int last = -1;
		for (int i = 0; i < this.length; i++) {
			if (this.notes[i] >= 0) {
				last = i;
			}
		}

		if (last < 0) {
			return null;
		}

		String title = CustomSong.clean(this.nameBox.getValue());
		return new SaveSongPayload(title.isEmpty() ? Component.translatable("fairtrade.composer.name_default").getString() : title, STEPS[this.speed],
			CustomSong.voiceOf(Arrays.copyOf(this.notes, last + 1)));
	}

	/** Sends the song to the server to write on the sheet in hand, and closes. Public for tests. */
	public void save() {
		SaveSongPayload payload = this.payload();
		if (payload == null) {
			this.say(Component.translatable("fairtrade.composer.empty"), RED);
			return;
		}

		if (ClientPlatform.INSTANCE.canSend(SaveSongPayload.TYPE)) {
			ClientPlatform.INSTANCE.send(payload);
		}

		this.onClose();
	}

	private void say(Component message, int color) {
		this.flash = message;
		this.flashColor = color;
		this.flashUntil = System.currentTimeMillis() + 2500L;
	}

	private int stepAt(double x) {
		int column = (int) Math.floor((x - this.gridLeft()) / CELL_WIDTH);
		return column < 0 || column >= VISIBLE ? -1 : column + this.scroll;
	}

	private int noteAtY(double y) {
		int row = (int) Math.floor((y - GRID_TOP) / CELL_HEIGHT);
		return row < 0 || row >= ROWS ? -1 : FishScore.HIGHEST - row;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			int step = this.stepAt(event.x());
			int note = this.noteAtY(event.y());
			if (step >= 0 && note >= 0) {
				this.toggle(step, note);
				return true;
			}
		}

		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (y >= GRID_TOP && this.length > VISIBLE) {
			this.scroll = Math.clamp(this.scroll - (int) Math.signum(scrollY) * 4, 0, this.length - VISIBLE);
			return true;
		}

		return super.mouseScrolled(x, y, scrollX, scrollY);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		int left = this.gridLeft();
		graphics.centeredText(this.font, this.title, this.width / 2, 6, WHITE);
		graphics.text(this.font, Component.translatable("fairtrade.composer.length", this.length, this.maxSteps), left + 216, 46, GRAY);
		int right = left + VISIBLE * CELL_WIDTH;
		graphics.fill(left - 1, GRID_TOP - 1, right, GRID_TOP + ROWS * CELL_HEIGHT + 1, 0xFF101018);
		int hoverStep = this.stepAt(mouseX);
		int hoverNote = this.noteAtY(mouseY);
		for (int column = 0; column < VISIBLE; column++) {
			int step = column + this.scroll;
			int x = left + column * CELL_WIDTH;
			boolean live = step < this.length;
			boolean beat = step % 4 == 0;
			for (int row = 0; row < ROWS; row++) {
				int note = FishScore.HIGHEST - row;
				int y = GRID_TOP + row * CELL_HEIGHT;
				int color = !live ? 0xFF1C1C22 : (BLACK >> (note % 12) & 1) != 0 ? 0xFF24242E : beat ? 0xFF343446 : 0xFF2C2C3A;
				if (live && step == hoverStep && note == hoverNote) {
					color = 0xFF55556E;
				}

				if (live && this.notes[step] == note) {
					color = step == this.playing - 1 ? 0xFFFFF27A : 0xFF3FA34D;
				}

				graphics.fill(x, y, x + CELL_WIDTH - 1, y + CELL_HEIGHT - 1, color);
			}

			if (live && step == this.playing - 1) {
				graphics.outline(x - 1, GRID_TOP - 1, CELL_WIDTH + 1, ROWS * CELL_HEIGHT + 1, WHITE);
			}
		}

		boolean flashing = System.currentTimeMillis() < this.flashUntil;
		graphics.centeredText(this.font, flashing ? this.flash : Component.translatable("fairtrade.composer.hint"), this.width / 2,
			GRID_TOP + ROWS * CELL_HEIGHT + 6, flashing ? this.flashColor : GRAY);
	}
}
