package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.union.GrievanceHistory;
import com.vvvlg.fairtrade.union.TabletWords;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: open the union tablet, a chalk board. The figures come as they are, for the chalk to draw (in
 * survival the board shows the shapes and words only, in creative the numbers too); the short lines under the chart
 * come written, in words or numbers as the player's game mode says.
 *
 * @param bell       the bell it is about, to ask for its journal ({@link UnionJournalRequestPayload})
 * @param village    which village: the bell it is about
 * @param exact      creative: the numbers are shown
 * @param history    what the village held against the player at the end of each of the last six days, then now
 *                   ({@link GrievanceHistory#DAYS} numbers, oldest first)
 * @param limits     the points from which the villagers grumble, and from which they plan a rally
 * @param causes     the points by cause ({@link com.vvvlg.fairtrade.union.UnionState.Cause} order), then those from before
 *                   causes were counted
 * @param notes      the mood, how far off grumbling and a rally are, the petition, ignored rallies, a boycott
 * @param villagers  the villagers of the village, nearest the bell first
 * @param villages   the villages that know the player: this bell's first, then the others nearest first; empty with
 *                   village trust off
 */
public record UnionTabletPayload(BlockPos bell, Component village, boolean exact, List<Integer> history, List<Integer> limits, List<Integer> causes,
	List<Component> notes, List<Resident> villagers, List<Known> villages) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<UnionTabletPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("union_tablet"));
	/** Villagers and notes at most. */
	public static final int MAX_LINES = 64;
	private static final int MAX_NUMBERS = 16;

	public static final StreamCodec<RegistryFriendlyByteBuf, UnionTabletPayload> CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, UnionTabletPayload::bell,
		ComponentSerialization.TRUSTED_STREAM_CODEC, UnionTabletPayload::village,
		ByteBufCodecs.BOOL, UnionTabletPayload::exact,
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(MAX_NUMBERS)), UnionTabletPayload::history,
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(MAX_NUMBERS)), UnionTabletPayload::limits,
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(MAX_NUMBERS)), UnionTabletPayload::causes,
		ComponentSerialization.TRUSTED_STREAM_CODEC.apply(ByteBufCodecs.list(MAX_LINES)), UnionTabletPayload::notes,
		Resident.CODEC.apply(ByteBufCodecs.list(MAX_LINES)), UnionTabletPayload::villagers,
		Known.CODEC.apply(ByteBufCodecs.list(MAX_LINES)), UnionTabletPayload::villages,
		UnionTabletPayload::new
	);

	public UnionTabletPayload {
		history = List.copyOf(history.size() > MAX_NUMBERS ? history.subList(history.size() - MAX_NUMBERS, history.size()) : history);
		limits = List.copyOf(limits.size() > MAX_NUMBERS ? limits.subList(0, MAX_NUMBERS) : limits);
		causes = List.copyOf(causes.size() > MAX_NUMBERS ? causes.subList(0, MAX_NUMBERS) : causes);
		notes = List.copyOf(notes.size() > MAX_LINES ? notes.subList(0, MAX_LINES) : notes);
		villagers = List.copyOf(villagers.size() > MAX_LINES ? villagers.subList(0, MAX_LINES) : villagers);
		villages = List.copyOf(villages.size() > MAX_LINES ? villages.subList(0, MAX_LINES) : villages);
	}

	/**
	 * A village that knows the player, on the "Villages" page.
	 *
	 * @param where     which village: its bell
	 * @param step      the player's step there ({@link com.vvvlg.fairtrade.core.TrustMath.Step#key})
	 * @param progress  how far trust is on the way to the next step, in percent
	 * @param trust     trust itself, in creative mode; 0 in survival
	 * @param nextAt    the trust the next step starts from, in creative mode; 0 in survival or at the top step
	 * @param distance  blocks from the player to the bell; 0 for the village the tablet is about; -1 in another world
	 */
	public record Known(Component where, String step, int progress, int trust, int nextAt, int distance) {
		public static final int ELSEWHERE = -1;

		public static final StreamCodec<RegistryFriendlyByteBuf, Known> CODEC = StreamCodec.composite(
			ComponentSerialization.TRUSTED_STREAM_CODEC, Known::where,
			ByteBufCodecs.STRING_UTF8, Known::step,
			ByteBufCodecs.VAR_INT, Known::progress,
			ByteBufCodecs.VAR_INT, Known::trust,
			ByteBufCodecs.VAR_INT, Known::nextAt,
			ByteBufCodecs.VAR_INT, Known::distance,
			Known::new
		);

		/** The village the tablet is about: the player is there. */
		public boolean here() {
			return this.distance == 0;
		}
	}

	/** From the limits: the points from which the villagers grumble. */
	public int murmur() {
		return this.limits.isEmpty() ? 1 : this.limits.getFirst();
	}

	/** From the limits: the points from which they plan a rally. */
	public int rally() {
		return this.limits.size() < 2 ? Math.max(1, this.murmur()) : this.limits.get(1);
	}

	/**
	 * A villager on the board.
	 *
	 * @param who      its name, or its profession (a child: "Child")
	 * @param fatigue  its fatigue in percent of exhaustion; -1 if it doesn't get tired (no laws)
	 * @param flags    {@link #BABY}, {@link #LOCKED_UP}, {@link #IN_BOAT}, {@link #SICK}, and the tiredness word's
	 *                 ({@link TabletWords.Tiredness} ordinal) from bit {@link #TIREDNESS_SHIFT}
	 * @param profession  its profession as the union's journal writes it ("minecraft:librarian", "" for none, "child"),
	 *                    for its sign ({@link com.vvvlg.fairtrade.union.ChalkIcons})
	 */
	public record Resident(Component who, int fatigue, int flags, String profession) {
		public static final int BABY = 1;
		public static final int LOCKED_UP = 2;
		public static final int IN_BOAT = 4;
		public static final int SICK = 8;
		public static final int TIREDNESS_SHIFT = 4;

		public static final StreamCodec<RegistryFriendlyByteBuf, Resident> CODEC = StreamCodec.composite(
			ComponentSerialization.TRUSTED_STREAM_CODEC, Resident::who,
			ByteBufCodecs.VAR_INT, Resident::fatigue,
			ByteBufCodecs.VAR_INT, Resident::flags,
			ByteBufCodecs.STRING_UTF8, Resident::profession,
			Resident::new
		);

		public static Resident of(Component who, String profession, int fatigue, TabletWords.Tiredness tiredness, boolean baby, boolean lockedUp,
			boolean inBoat, boolean sick) {
			int flags = (baby ? BABY : 0) | (lockedUp ? LOCKED_UP : 0) | (inBoat ? IN_BOAT : 0) | (sick ? SICK : 0) | tiredness.ordinal() << TIREDNESS_SHIFT;
			return new Resident(who, fatigue, flags, profession);
		}

		public boolean is(int flag) {
			return (this.flags & flag) != 0;
		}

		/** Whether it gets tired at all (it is under a law). */
		public boolean tires() {
			return this.fatigue >= 0;
		}

		public TabletWords.Tiredness tiredness() {
			TabletWords.Tiredness[] values = TabletWords.Tiredness.values();
			int ordinal = this.flags >>> TIREDNESS_SHIFT;
			return ordinal >= 0 && ordinal < values.length ? values[ordinal] : TabletWords.Tiredness.FRESH;
		}
	}

	@Override
	public CustomPacketPayload.Type<UnionTabletPayload> type() {
		return TYPE;
	}
}
