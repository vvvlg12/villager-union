package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.union.UnionJournal;

import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: the union tablet's detail page, the journal of a village with the player over the last two weeks.
 * The figures come as they are, for the chalk to draw (in survival the board counts them in sticks, in creative it
 * writes the numbers); each entry's line comes written.
 *
 * @param exact    creative: the numbers are shown
 * @param today    the in-game day
 * @param tick     the time of day now
 * @param points   what the village holds against the player now
 * @param limits   the points from which the villagers grumble, and from which they plan a rally
 * @param entries  the journal, oldest first
 */
public record UnionJournalPayload(boolean exact, long today, int tick, int points, List<Integer> limits, List<Line> entries)
	implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<UnionJournalPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("union_journal"));
	private static final int MAX_NUMBERS = 16;

	public static final StreamCodec<RegistryFriendlyByteBuf, UnionJournalPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.BOOL, UnionJournalPayload::exact,
		ByteBufCodecs.VAR_LONG, UnionJournalPayload::today,
		ByteBufCodecs.VAR_INT, UnionJournalPayload::tick,
		ByteBufCodecs.VAR_INT, UnionJournalPayload::points,
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(MAX_NUMBERS)), UnionJournalPayload::limits,
		Line.CODEC.apply(ByteBufCodecs.list(UnionJournal.MAX_ENTRIES)), UnionJournalPayload::entries,
		UnionJournalPayload::new
	);

	public UnionJournalPayload {
		limits = List.copyOf(limits.size() > MAX_NUMBERS ? limits.subList(0, MAX_NUMBERS) : limits);
		entries = List.copyOf(entries.size() > UnionJournal.MAX_ENTRIES ? entries.subList(entries.size() - UnionJournal.MAX_ENTRIES, entries.size())
			: entries);
	}

	/** From the limits: the points from which the villagers grumble. */
	public int murmur() {
		return this.limits.isEmpty() ? 1 : this.limits.getFirst();
	}

	/** From the limits: the points from which they plan a rally. */
	public int rally() {
		return this.limits.size() < 2 ? Math.max(1, this.murmur()) : this.limits.get(1);
	}

	/** The entries as the journal has them (whom they are about is in their lines). */
	public List<UnionJournal.Entry> journal() {
		return this.entries.stream().map(Line::entry).toList();
	}

	/**
	 * An entry of the journal (see {@link UnionJournal.Entry}) and its line, written.
	 *
	 * @param kind  {@link UnionJournal.Kind} ordinal
	 * @param text  what happened: "Traded with a librarian locked up"
	 */
	public record Line(long day, int tick, int kind, int count, int delta, int after, Component text) {
		public static final StreamCodec<RegistryFriendlyByteBuf, Line> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_LONG, Line::day,
			ByteBufCodecs.VAR_INT, Line::tick,
			ByteBufCodecs.VAR_INT, Line::kind,
			ByteBufCodecs.VAR_INT, Line::count,
			ByteBufCodecs.VAR_INT, Line::delta,
			ByteBufCodecs.VAR_INT, Line::after,
			ComponentSerialization.TRUSTED_STREAM_CODEC, Line::text,
			Line::new
		);

		public static Line of(UnionJournal.Entry entry, Component text) {
			return new Line(entry.day(), entry.tick(), entry.kind().ordinal(), entry.count(), entry.delta(), entry.after(), text);
		}

		public UnionJournal.Kind journalKind() {
			UnionJournal.Kind[] kinds = UnionJournal.Kind.values();
			return this.kind >= 0 && this.kind < kinds.length ? kinds[this.kind] : UnionJournal.Kind.DECAY;
		}

		public UnionJournal.Entry entry() {
			return new UnionJournal.Entry(this.day, this.tick, this.journalKind(), "", this.count, this.delta, this.after);
		}
	}

	@Override
	public CustomPacketPayload.Type<UnionJournalPayload> type() {
		return TYPE;
	}
}
