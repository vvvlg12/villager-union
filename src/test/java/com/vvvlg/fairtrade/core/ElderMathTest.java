package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import com.vvvlg.fairtrade.core.ElderMath.Candidate;
import com.vvvlg.fairtrade.core.ElderMath.Elder;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class ElderMathTest {
	private static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
	private static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
	private static final UUID C = UUID.fromString("00000000-0000-0000-0000-00000000000c");

	@Test
	void theMostExperiencedBecomesElder() {
		assertEquals(Optional.of(B), ElderMath.choose(List.of(new Candidate(A, 2, 90), new Candidate(B, 4, 10), new Candidate(C, 3, 500))));
		// The same level: the more experience.
		assertEquals(Optional.of(C), ElderMath.choose(List.of(new Candidate(A, 3, 90), new Candidate(C, 3, 500))));
		assertEquals(Optional.empty(), ElderMath.choose(List.of()));
	}

	@Test
	void aTieIsAlwaysSettledTheSameWay() {
		List<Candidate> tie = List.of(new Candidate(C, 1, 0), new Candidate(A, 1, 0), new Candidate(B, 1, 0));
		assertEquals(Optional.of(A), ElderMath.choose(tie));
		assertEquals(Optional.of(A), ElderMath.choose(tie.reversed()));
	}

	@Test
	void anElderLongAwayIsReplaced() {
		Elder elder = new Elder(A, "Ann", 3L, 10L);
		assertFalse(ElderMath.lapsed(elder, 11L, 2));
		assertTrue(ElderMath.lapsed(elder, 12L, 2));
		assertEquals(12L, elder.seenOn(12L, "Ann").seen());
		assertEquals(elder, elder.seenOn(10L, "Ann"));
	}

	@Test
	void anElderIsSavedAndReadBack() {
		Elder elder = new Elder(B, "entity.minecraft.villager.librarian", 4L, 9L);
		JsonElement json = Elder.CODEC.encodeStart(JsonOps.INSTANCE, elder).getOrThrow();
		assertEquals(DataFormat.VERSION, json.getAsJsonObject().get("format").getAsInt());
		assertEquals(elder, Elder.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
	}
}
