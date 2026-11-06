package com.vvvlg.fairtrade.speech;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.network.SpeechPayload;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.regex.Pattern;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;

import org.jspecify.annotations.Nullable;

/**
 * Everything villagers say goes through here: who says it, what, how it looks and how long it stays, and to whom (the
 * players near the speaker, or one of them). Players with the mod see it over the speaker's head, in chat, or both, as
 * they chose; players without it get the line as it always came, "[Librarian] words" in chat or over the hotbar.
 */
public final class Speech {
	/** Players this close to the speaker hear it. */
	public static final double HEAR = BubbleMath.HEAR;
	private static final LinePicker PICKER = new LinePicker();
	private static final List<Pending> PENDING = new ArrayList<>();

	private Speech() {
	}

	/** Where the line goes for a player who doesn't see bubbles. */
	public enum Fallback {
		CHAT,
		/** Over the hotbar, for a line said in answer to the player (a refusal, a price). */
		OVERLAY
	}

	/**
	 * A line to say.
	 *
	 * @param speaker   who says it
	 * @param text      the words
	 * @param look      how its bubble looks
	 * @param fallback  where it goes without a bubble
	 * @param tone      the words' color in chat or over the hotbar; null for the default
	 * @param note      what goes over the hotbar with it (a price); empty for nothing
	 * @param ticks     how long the bubble stays
	 */
	public record Line(Entity speaker, Component text, SpeechStyle.Look look, Fallback fallback, @Nullable ChatFormatting tone, Component note,
		int ticks) {
		public Line look(SpeechStyle.Look look) {
			return new Line(this.speaker, this.text, look, this.fallback, this.tone, this.note, this.ticks);
		}

		/** Over the hotbar rather than in chat, for a player without bubbles. */
		public Line overlay() {
			return new Line(this.speaker, this.text, this.look, Fallback.OVERLAY, this.tone, this.note, this.ticks);
		}

		public Line tone(ChatFormatting tone) {
			return new Line(this.speaker, this.text, this.look, this.fallback, tone, this.note, this.ticks);
		}

		public Line note(Component note) {
			return new Line(this.speaker, this.text, this.look, this.fallback, this.tone, note, this.ticks);
		}

		/** The whole line, as chat or the hotbar shows it: "[Librarian] words", and the note after it. */
		public Component full() {
			MutableComponent words = this.text.copy();
			if (this.tone != null) {
				words.withStyle(this.tone);
			}

			MutableComponent line = ServerText.tr("fairtrade.speech.line", name(this.speaker), words);
			if (!this.note.getString().isEmpty()) {
				line = Component.empty().append(line).append(" ").append(this.note);
			}

			return line;
		}
	}

	/** A line the speaker says, as it looks by default: said, in chat, for about three seconds. */
	public static Line line(Entity speaker, Component text) {
		return new Line(speaker, text, SpeechStyle.Look.SAY, Fallback.CHAT, null, Component.empty(), BubbleMath.ticks(text.getString().length()));
	}

	/** One of the family's lines, not the one picked last time. */
	public static MutableComponent pick(SpeechLines.Family family, RandomSource random, Object... args) {
		return ServerText.tr(family.key(PICKER.pick(family.prefix(), family.variants(), random::nextInt)), args);
	}

	/** The speaker's name as the line starts with it, in its profession's color. */
	public static MutableComponent name(Entity speaker) {
		return speaker.getDisplayName().copy().withColor(SpeechStyle.professionColor(profession(speaker)));
	}

	/** The speaker's profession as the union's journal writes it ("minecraft:librarian"; "" for none, a child, a trader). */
	private static String profession(Entity speaker) {
		if (!(speaker instanceof Villager villager) || villager.isBaby()) {
			return "";
		}

		return villager.getVillagerData().profession().unwrapKey().map(key -> key.identifier().toString()).orElse("");
	}

	/** Says the line to every player near the speaker. */
	public static void say(Line line) {
		if (!(line.speaker().level() instanceof ServerLevel level)) {
			return;
		}

		boolean immersive = immersive();
		if (immersive) {
			sound(level, line);
		}

		for (ServerPlayer player : level.players()) {
			if (hears(player, line.speaker())) {
				if (immersive) {
					sendNeutral(player, line);
				} else {
					send(player, line);
				}
			}
		}
	}

	/** Says the line to the player alone (an answer to them), wherever they are. */
	public static void sayTo(ServerPlayer player, Line line) {
		if (!immersive()) {
			send(player, line);
			return;
		}

		if (line.speaker().level() instanceof ServerLevel level) {
			sound(level, line);
		}

		sendNeutral(player, line);
	}

	/** Villagers make sounds instead of speaking (messages.speech_style IMMERSIVE). */
	public static boolean immersive() {
		return ConfigManager.get().messages.speechStyle == SpeechVoice.IMMERSIVE;
	}

	/** The number at the end of a numbered line's key: without it, the family the line belongs to. */
	private static final Pattern NUMBER = Pattern.compile("\\.\\d+$");
	private static final String NEUTRAL = "fairtrade.neutral.";
	/** Ticks between the beats of a chant's rhythm. */
	private static final int BEAT_TICKS = 4;
	private static final int BEATS = 3;

	/**
	 * What the player reads instead of the words: a neutral line in the third person ("Librarian: busy with an order,
	 * about 2 min of work left"), from the key fairtrade.neutral.&lt;the line's key without "fairtrade." and its
	 * number&gt; with the line's arguments, and the note after it. Null for a line with nothing the player needs to know
	 * (chants, chatter): those are only heard.
	 */
	public static @Nullable Component neutral(Line line) {
		if (!(line.text().getContents() instanceof TranslatableContents words) || !words.getKey().startsWith("fairtrade.")) {
			return null;
		}

		String key = NEUTRAL + NUMBER.matcher(words.getKey()).replaceFirst("").substring("fairtrade.".length());
		if (ServerText.fallback(key) == null) {
			return null;
		}

		MutableComponent text = ServerText.tr(key, words.getArgs()).withStyle(line.tone() != null ? line.tone() : ChatFormatting.GRAY);
		MutableComponent full = ServerText.tr("fairtrade.speech.neutral_line", name(line.speaker()), text);
		if (!line.note().getString().isEmpty()) {
			full = Component.empty().append(full).append(" ").append(line.note());
		}

		return full;
	}

	private static void sendNeutral(ServerPlayer player, Line line) {
		Component neutral = neutral(line);
		if (neutral == null) {
			return;
		}

		if (line.fallback() == Fallback.OVERLAY) {
			player.sendOverlayMessage(neutral);
		} else {
			player.sendSystemMessage(neutral);
		}
	}

	/** The sound in place of the words: a murmur for a line, a drum rhythm for a chant (its shout plays on top). */
	private static void sound(ServerLevel level, Line line) {
		Entity speaker = line.speaker();
		switch (line.look()) {
			case SAY -> level.playSound(null, speaker.getX(), speaker.getEyeY(), speaker.getZ(), SoundEvents.VILLAGER_TRADE, SoundSource.NEUTRAL,
				0.7F, 0.9F + level.getRandom().nextFloat() * 0.2F);
			case CHANT -> {
				for (int beat = 0; beat < BEATS; beat++) {
					later(speaker, beat * BEAT_TICKS, () -> level.playSound(null, speaker.getX(), speaker.getEyeY(), speaker.getZ(),
						SoundEvents.NOTE_BLOCK_BASEDRUM.value(), SoundSource.NEUTRAL, 1.0F, 0.8F));
				}
			}
			case CHEER -> level.playSound(null, speaker.getX(), speaker.getEyeY(), speaker.getZ(), SoundEvents.NOTE_BLOCK_BELL.value(),
				SoundSource.NEUTRAL, 0.6F, 1.2F + level.getRandom().nextFloat() * 0.3F);
		}
	}

	/** Whether the player is near enough to the speaker to hear it. */
	public static boolean hears(ServerPlayer player, Entity speaker) {
		return player.level() == speaker.level() && player.distanceTo(speaker) <= HEAR;
	}

	/** Does it a few ticks later (the next voice of a chorus), if the speaker is still there then. */
	public static void later(Entity speaker, int ticks, Runnable action) {
		if (speaker.level() instanceof ServerLevel level) {
			PENDING.add(new Pending(speaker, level.getServer().getTickCount() + Math.max(0, ticks), action));
		}
	}

	/** At the end of every server tick: what was put off till now. */
	public static void tick(MinecraftServer server) {
		if (PENDING.isEmpty()) {
			return;
		}

		int now = server.getTickCount();
		List<Pending> due = new ArrayList<>();
		for (Iterator<Pending> it = PENDING.iterator(); it.hasNext(); ) {
			Pending pending = it.next();
			if (pending.at() <= now) {
				it.remove();
				due.add(pending);
			}
		}

		for (Pending pending : due) {
			if (pending.speaker().isAlive() && !pending.speaker().isRemoved()) {
				pending.action().run();
			}
		}
	}

	/** The server stopped. */
	public static void clear() {
		PENDING.clear();
		PICKER.clear();
	}

	private static void send(ServerPlayer player, Line line) {
		if (Platform.INSTANCE.canSend(player, SpeechPayload.TYPE)) {
			Platform.INSTANCE.send(player, SpeechPayload.of(line.speaker().getId(), line.text(), line.full(), line.note(), line.look(),
				line.fallback() == Fallback.OVERLAY, line.ticks()));
		} else if (line.fallback() == Fallback.OVERLAY) {
			player.sendOverlayMessage(line.full());
		} else {
			player.sendSystemMessage(line.full());
		}
	}

	private record Pending(Entity speaker, int at, Runnable action) {
	}
}
