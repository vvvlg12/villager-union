package com.vvvlg.fairtrade.jobsite;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.laws.Ownership;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.shop.rule.PoiNearbyCondition;

import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;

import org.jspecify.annotations.Nullable;

/**
 * Who may send villagers to a workstation, or send the villager working there elsewhere. So that nobody has to ask
 * the bell's owner for every villager: whoever placed a workstation runs that shop.
 */
public final class JobSiteRights {
	private JobSiteRights() {
	}

	/**
	 * Operators, and anyone in a world of their own; the player who placed the workstation; in a village with an
	 * owned bell, its owner and council (other players' shops too, unless village_owner_overrides_shops is off);
	 * in a village without one, anyone for the village's own workstations.
	 */
	public static boolean controls(ServerPlayer player, ServerLevel level, BlockPos pos) {
		if (Ownership.isSolo(level.getServer()) || Ownership.isOperator(player)) {
			return true;
		}

		JobSite site = JobSites.get(level, pos);
		Optional<UUID> owner = site != null ? site.owner() : Optional.empty();
		if (owner.isPresent() && owner.get().equals(player.getUUID())) {
			return true;
		}

		VillageLaws village = villageOf(level, pos);
		if (village != null && village.isOwned()) {
			boolean rules = village.isOwner(player.getUUID()) || village.isCouncil(player.getUUID());
			return rules && (owner.isEmpty() || ConfigManager.get().shops.villageOwnerOverridesShops);
		}

		return owner.isEmpty();
	}

	/** Who decides about this workstation, for "ask X" messages. */
	public static String ruler(ServerLevel level, BlockPos pos) {
		JobSite site = JobSites.get(level, pos);
		if (site != null && site.owner().isPresent()) {
			return site.ownerName().isEmpty() ? "?" : site.ownerName();
		}

		VillageLaws village = villageOf(level, pos);
		return village != null && village.isOwned() ? village.ownerName() : "?";
	}

	/** The laws of the village this spot belongs to: those of the nearest bell within a shop's reach of a bell. */
	public static @Nullable VillageLaws villageOf(ServerLevel level, BlockPos pos) {
		return level.getPoiManager()
			.findClosest(type -> type.is(PoiTypes.MEETING), pos, PoiNearbyCondition.DEFAULT_RADIUS, PoiManager.Occupancy.ANY)
			.map(bell -> Ownership.current(level, bell))
			.orElse(null);
	}
}
