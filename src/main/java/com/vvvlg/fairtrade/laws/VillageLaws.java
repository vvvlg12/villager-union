package com.vvvlg.fairtrade.laws;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.core.DataFormat;
import com.vvvlg.fairtrade.core.WorkSchedule;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.UUIDUtil;

/**
 * The laws of a village, stored on its bell (and saved with it).
 *
 * @param schedule   the working day of every villager that meets at this bell
 * @param owner      the player who claimed the bell; they decide who sits on the council
 * @param ownerName  the owner's name when they claimed it, for display while they are offline
 * @param council    players the owner trusts: they may change the laws and schedules too
 * @param calendar   the village keeps the calendar: days off and market days (see VillageCalendar); laws saved before
 *                   the calendar existed read without it
 * @param quiet      the quiet nights: singing fish are against the law at night
 */
public record VillageLaws(WorkSchedule schedule, Optional<UUID> owner, String ownerName, List<Member> council, boolean calendar, boolean quiet) {
	/** Council size limit, so a bell's data stays small. */
	public static final int MAX_COUNCIL = 16;

	public static final Codec<VillageLaws> CODEC = RecordCodecBuilder.create(i -> i.group(
		DataFormat.field(),
		WorkSchedule.CODEC.fieldOf("schedule").forGetter(VillageLaws::schedule),
		UUIDUtil.CODEC.optionalFieldOf("owner").forGetter(VillageLaws::owner),
		Codec.STRING.optionalFieldOf("owner_name", "").forGetter(VillageLaws::ownerName),
		Member.CODEC.listOf().optionalFieldOf("council", List.of()).forGetter(VillageLaws::council),
		Codec.BOOL.optionalFieldOf("calendar", false).forGetter(VillageLaws::calendar),
		Codec.BOOL.optionalFieldOf("quiet_nights", false).forGetter(VillageLaws::quiet)
	).apply(i, (format, schedule, owner, ownerName, council, calendar, quiet) -> new VillageLaws(schedule, owner, ownerName, council, calendar, quiet)));

	public VillageLaws {
		council = List.copyOf(council);
	}

	/** Laws without the quiet nights. */
	public VillageLaws(WorkSchedule schedule, Optional<UUID> owner, String ownerName, List<Member> council, boolean calendar) {
		this(schedule, owner, ownerName, council, calendar, false);
	}

	/** Laws without the calendar. */
	public VillageLaws(WorkSchedule schedule, Optional<UUID> owner, String ownerName, List<Member> council) {
		this(schedule, owner, ownerName, council, false);
	}

	public VillageLaws(WorkSchedule schedule, Optional<UUID> owner, String ownerName) {
		this(schedule, owner, ownerName, List.of());
	}

	/** A council member, with the name they had when added. */
	public record Member(UUID id, String name) {
		public static final Codec<Member> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.fieldOf("id").forGetter(Member::id),
			Codec.STRING.optionalFieldOf("name", "").forGetter(Member::name)
		).apply(i, Member::new));
	}

	public boolean isOwned() {
		return this.owner.isPresent();
	}

	public boolean isOwner(UUID player) {
		return this.owner.map(player::equals).orElse(false);
	}

	public boolean isCouncil(UUID player) {
		return this.council.stream().anyMatch(member -> member.id().equals(player));
	}

	public VillageLaws withSchedule(WorkSchedule newSchedule) {
		return new VillageLaws(newSchedule, this.owner, this.ownerName, this.council, this.calendar, this.quiet);
	}

	/** The village forbids singing fish at night (see SingingFish). */
	public VillageLaws withQuiet(boolean on) {
		return new VillageLaws(this.schedule, this.owner, this.ownerName, this.council, this.calendar, on);
	}

	public VillageLaws withCalendar(boolean on) {
		return new VillageLaws(this.schedule, this.owner, this.ownerName, this.council, on, this.quiet);
	}

	public VillageLaws withCouncilMember(Member member) {
		List<Member> members = new ArrayList<>(this.council);
		members.removeIf(m -> m.id().equals(member.id()));
		members.add(member);
		return new VillageLaws(this.schedule, this.owner, this.ownerName, members, this.calendar, this.quiet);
	}

	public VillageLaws withoutCouncilMember(UUID id) {
		List<Member> members = new ArrayList<>(this.council);
		members.removeIf(m -> m.id().equals(id));
		return new VillageLaws(this.schedule, this.owner, this.ownerName, members, this.calendar, this.quiet);
	}

	/** Hands the bell to another player; the old owner joins the council, the new one leaves it. */
	public VillageLaws transferTo(Member newOwner) {
		List<Member> members = new ArrayList<>(this.council);
		members.removeIf(m -> m.id().equals(newOwner.id()));
		this.owner.ifPresent(old -> members.add(new Member(old, this.ownerName)));
		return new VillageLaws(this.schedule, Optional.of(newOwner.id()), newOwner.name(), members, this.calendar, this.quiet);
	}

	/** Nobody owns the bell any more; the laws stay. */
	public VillageLaws released() {
		return new VillageLaws(this.schedule, Optional.empty(), "", List.of(), this.calendar, this.quiet);
	}
}
