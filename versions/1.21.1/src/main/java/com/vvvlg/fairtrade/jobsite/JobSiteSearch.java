package com.vvvlg.fairtrade.jobsite;

import java.util.function.Predicate;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.village.poi.PoiType;

/**
 * Marks vanilla's job site search in the villager's core package (see VillagerGoalPackagesMixin), so that
 * AcquirePoiMixin filters that search, and only that one, through {@link JobSites#mayAcquire}. On 1.21.1 AcquirePoi
 * has no valid-POI predicate to carry the mark (26.x's JobSites.Filter), so the mark is on the POI type predicate.
 */
public record JobSiteSearch(Predicate<Holder<PoiType>> original) implements Predicate<Holder<PoiType>> {
	@Override
	public boolean test(Holder<PoiType> type) {
		return this.original.test(type);
	}
}
