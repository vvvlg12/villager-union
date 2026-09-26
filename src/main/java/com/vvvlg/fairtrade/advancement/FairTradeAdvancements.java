package com.vvvlg.fairtrade.advancement;

import com.vvvlg.fairtrade.FairTrade;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/**
 * Grants the mod's advancements (data/fairtrade/advancement). They use the "minecraft:impossible" trigger and
 * are awarded from code, where the mod knows what happened; the tab's root also unlocks on any villager trade.
 */
public final class FairTradeAdvancements {
	public static final Identifier ROOT = FairTrade.id("root");
	public static final Identifier EXPLOITER = FairTrade.id("exploiter");
	public static final Identifier HONEST_BUSINESS = FairTrade.id("honest_business");
	public static final Identifier UNION_APPROVES = FairTrade.id("union_approves");
	public static final Identifier WHERE_IS_MY_LIBRARIAN = FairTrade.id("where_is_my_librarian");

	/** Criterion name used by every advancement granted from code. */
	private static final String CRITERION = "fairtrade";

	private FairTradeAdvancements() {
	}

	public static void award(ServerPlayer player, Identifier id) {
		// Missing when a datapack removed it, or when its load conditions (e.g. registered content) weren't met.
		AdvancementHolder advancement = player.level().getServer().getAdvancements().get(id);
		if (advancement == null) {
			return;
		}

		player.getAdvancements().award(advancement, CRITERION);
		AdvancementHolder root = player.level().getServer().getAdvancements().get(ROOT);
		if (root != null) {
			player.getAdvancements().award(root, CRITERION);
		}
	}

	public static boolean isDone(ServerPlayer player, Identifier id) {
		AdvancementHolder advancement = player.level().getServer().getAdvancements().get(id);
		return advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone();
	}
}
