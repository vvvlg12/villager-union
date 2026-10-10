package com.vvvlg.fairtrade;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.MixinEnvironment;

/**
 * The mixins aim at names and descriptors of the game's own code, which only the game version knows: a target that
 * moved fails when its class is first loaded, which a unit test seldom does. The audit loads every target of every
 * mixin config of the mod and applies the mixins, so a mixin that no longer fits fails here and not on a player's
 * machine (only the 1.21.1 build has this test: its mixins were written against 26.x).
 */
class MixinAuditTest {
	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void everyMixinApplies() {
		MixinEnvironment.getCurrentEnvironment().audit();
	}
}
