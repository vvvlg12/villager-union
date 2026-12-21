package com.vvvlg.fairtrade.laws;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.vvvlg.fairtrade.core.WorkSchedule;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class VillageLawsTest {
	private static final UUID OWNER = UUID.fromString("00000000-0000-0000-0000-000000000001");
	private static final UUID FRIEND = UUID.fromString("00000000-0000-0000-0000-000000000002");
	private static final UUID OTHER = UUID.fromString("00000000-0000-0000-0000-000000000003");
	private static final VillageLaws LAWS = new VillageLaws(WorkSchedule.VANILLA, Optional.of(OWNER), "Owner");

	@Test
	void councilMembersAreAddedOnceAndRemoved() {
		VillageLaws laws = LAWS.withCouncilMember(new VillageLaws.Member(FRIEND, "Friend"))
			.withCouncilMember(new VillageLaws.Member(FRIEND, "Friend renamed"));
		assertEquals(1, laws.council().size());
		assertEquals("Friend renamed", laws.council().getFirst().name());
		assertTrue(laws.isCouncil(FRIEND));
		assertFalse(laws.isCouncil(OTHER));
		assertFalse(laws.withoutCouncilMember(FRIEND).isCouncil(FRIEND));
	}

	@Test
	void transferKeepsTheOldOwnerOnTheCouncil() {
		VillageLaws laws = LAWS.withCouncilMember(new VillageLaws.Member(FRIEND, "Friend"))
			.transferTo(new VillageLaws.Member(FRIEND, "Friend"));
		assertTrue(laws.isOwner(FRIEND));
		assertEquals("Friend", laws.ownerName());
		assertTrue(laws.isCouncil(OWNER), "the old owner stays on the council");
		assertFalse(laws.isCouncil(FRIEND), "the new owner is not also a council member");
		assertEquals(WorkSchedule.VANILLA, laws.schedule());
	}

	@Test
	void releaseFreesTheBellButKeepsTheLaws() {
		WorkSchedule schedule = new WorkSchedule(6, 7, 18, 22);
		VillageLaws laws = LAWS.withSchedule(schedule).withCouncilMember(new VillageLaws.Member(FRIEND, "Friend")).released();
		assertFalse(laws.isOwned());
		assertTrue(laws.council().isEmpty());
		assertEquals(schedule, laws.schedule());
	}

	@Test
	void roundTripAndOlderSaves() {
		VillageLaws laws = LAWS.withCouncilMember(new VillageLaws.Member(FRIEND, "Friend"));
		JsonElement json = VillageLaws.CODEC.encodeStart(JsonOps.INSTANCE, laws).getOrThrow();
		assertEquals(laws, VillageLaws.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
		assertEquals(2, json.getAsJsonObject().get("format").getAsInt());

		// Saved by phase 4, before councils and the format field existed.
		JsonElement old = JsonParser.parseString("""
			{"schedule": {"wake_up": 6, "work_start": 8, "work_end": 15, "bedtime": 18}, "owner": [0, 0, 0, 1], "owner_name": "Owner"}""");
		VillageLaws loaded = VillageLaws.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow();
		assertEquals(LAWS, loaded);
		assertEquals(List.of(), loaded.council());
	}

	@Test
	void quietNightsAreKeptThroughChangesAndSaves() {
		VillageLaws laws = LAWS.withQuiet(true).withCalendar(true).withCouncilMember(new VillageLaws.Member(FRIEND, "Friend"))
			.transferTo(new VillageLaws.Member(FRIEND, "Friend"));
		assertTrue(laws.quiet(), "the quiet nights law outlasts other changes");
		JsonElement json = VillageLaws.CODEC.encodeStart(JsonOps.INSTANCE, laws).getOrThrow();
		assertEquals(laws, VillageLaws.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
		assertFalse(LAWS.quiet(), "laws saved before the quiet nights read without them");
	}

	@Test
	void personalSchedulesSavedBeforeSetByStillLoad() {
		JsonElement old = JsonParser.parseString("""
			{"format": 1, "wake_up": 7, "work_start": 9, "work_end": 13, "bedtime": 21}""");
		PersonalSchedule loaded = PersonalSchedule.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow();
		assertEquals(new WorkSchedule(7, 9, 13, 21), loaded.schedule());
		assertTrue(loaded.setBy().isEmpty());

		PersonalSchedule personal = new PersonalSchedule(new WorkSchedule(7, 9, 13, 21), Optional.of(FRIEND), "Friend");
		JsonElement json = PersonalSchedule.CODEC.encodeStart(JsonOps.INSTANCE, personal).getOrThrow();
		assertEquals(personal, PersonalSchedule.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
	}

	@Test
	void fatigueSavedBeforeSickLeaveStillLoads() {
		JsonElement old = JsonParser.parseString("""
			{"format": 1, "value": 55.5, "collapsed": true}""");
		FatigueState loaded = FatigueState.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow();
		assertEquals(new FatigueState(55.5, true, 0.0), loaded);
	}
}
