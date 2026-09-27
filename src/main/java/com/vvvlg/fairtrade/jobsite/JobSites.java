package com.vvvlg.fairtrade.jobsite;

import com.vvvlg.fairtrade.FairTrade;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.UnaryOperator;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.state.BlockState;

import org.jspecify.annotations.Nullable;

/**
 * Workstations players placed (the placer owns the shop) and villagers the ledger sent to one. Kept per level, only
 * for those workstations: village ones nobody touched have no record. Records are checked against the block
 * standing there, so a workstation that was broken and replaced by something else loses its record.
 */
public final class JobSites {
	private static final AttachmentType<List<JobSite>> SITES = AttachmentRegistry.create(
		FairTrade.id("job_sites"),
		builder -> builder.persistent(JobSite.CODEC.listOf())
	);

	private JobSites() {
	}

	public static void register() {
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (level instanceof ServerLevel serverLevel) {
				forget(serverLevel, pos);
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> release(entity));
		ServerLivingEntityEvents.MOB_CONVERSION.register((previous, converted, params) -> release(previous));
	}

	/** The record of the workstation here, or null without one (or if the block changed since). */
	public static @Nullable JobSite get(ServerLevel level, BlockPos pos) {
		for (JobSite site : level.getAttachedOrElse(SITES, List.of())) {
			if (site.pos().equals(pos)) {
				return matches(level, site) ? site : null;
			}
		}

		return null;
	}

	/** A player placed a workstation: it's their shop now. */
	public static void placed(ServerLevel level, BlockPos pos, ServerPlayer player) {
		placed(level, pos, player.getUUID(), player.getScoreboardName());
	}

	/** The workstation here belongs to this player; public for tests with players that aren't online. */
	public static void placed(ServerLevel level, BlockPos pos, UUID owner, String ownerName) {
		BlockState state = level.getBlockState(pos);
		if (!isWorkstation(state)) {
			return;
		}

		JobSite site = new JobSite(pos, BuiltInRegistries.BLOCK.getKey(state.getBlock()), Optional.of(owner), ownerName, Optional.empty());
		update(level, sites -> {
			sites.removeIf(old -> old.pos().equals(pos));
			sites.add(site);
			return sites;
		});
	}

	/** The workstation was broken. */
	public static void forget(ServerLevel level, BlockPos pos) {
		if (level.getAttachedOrElse(SITES, List.of()).stream().anyMatch(site -> site.pos().equals(pos))) {
			update(level, sites -> {
				sites.removeIf(site -> site.pos().equals(pos));
				return sites;
			});
		}
	}

	/**
	 * Binds the villager to this workstation (null: frees the workstation). A villager is bound to one workstation
	 * at a time, so any older binding of it goes.
	 */
	public static void bind(ServerLevel level, BlockPos pos, @Nullable Villager villager) {
		BlockState state = level.getBlockState(pos);
		Optional<UUID> bound = villager != null ? Optional.of(villager.getUUID()) : Optional.empty();
		update(level, sites -> {
			if (villager != null) {
				sites.replaceAll(site -> site.isBoundTo(villager.getUUID()) ? site.withBound(Optional.empty()) : site);
			}

			int index = indexOf(sites, pos);
			if (index >= 0 && sites.get(index).block().equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()))) {
				sites.set(index, sites.get(index).withBound(bound));
			} else {
				if (index >= 0) {
					sites.remove(index);
				}

				sites.add(new JobSite(pos, BuiltInRegistries.BLOCK.getKey(state.getBlock()), Optional.empty(), "", bound));
			}

			return sites;
		});
	}

	/** The villager is gone (died, turned into a zombie villager): its workstation is free for others again. */
	public static void unbind(ServerLevel level, UUID villager) {
		if (level.getAttachedOrElse(SITES, List.of()).stream().anyMatch(site -> site.isBoundTo(villager))) {
			update(level, sites -> {
				sites.replaceAll(site -> site.isBoundTo(villager) ? site.withBound(Optional.empty()) : site);
				return sites;
			});
		}
	}

	/**
	 * Whether this villager may take the workstation here as its job: not one bound to another villager, not one
	 * that decorates a working villager's shop (see {@link DecorProtection}).
	 */
	public static boolean mayAcquire(ServerLevel level, Entity villager, BlockPos pos) {
		JobSite site = get(level, pos);
		if (site != null && site.bound().isPresent()) {
			return site.isBoundTo(villager.getUUID());
		}

		return DecorProtection.decorOf(level, pos).isEmpty();
	}

	public static boolean isWorkstation(BlockState state) {
		return PoiTypes.forState(state).map(type -> type.is(PoiTypeTags.ACQUIRABLE_JOB_SITE)).orElse(false);
	}

	private static void release(Entity entity) {
		if (entity instanceof Villager villager && villager.level() instanceof ServerLevel level) {
			unbind(level, villager.getUUID());
		}
	}

	private static boolean matches(ServerLevel level, JobSite site) {
		// An unloaded chunk can't have changed since it was saved.
		return !level.isLoaded(site.pos()) || BuiltInRegistries.BLOCK.getKey(level.getBlockState(site.pos()).getBlock()).equals(site.block());
	}

	private static int indexOf(List<JobSite> sites, BlockPos pos) {
		for (int i = 0; i < sites.size(); i++) {
			if (sites.get(i).pos().equals(pos)) {
				return i;
			}
		}

		return -1;
	}

	/** Changes the list; drops void records and those with nothing left in them on the way. */
	private static void update(ServerLevel level, UnaryOperator<List<JobSite>> change) {
		List<JobSite> sites = change.apply(new ArrayList<>(level.getAttachedOrElse(SITES, List.of())));
		sites.removeIf(site -> site.isEmpty() || !matches(level, site));
		level.setAttached(SITES, sites.isEmpty() ? null : List.copyOf(sites));
	}

	/**
	 * Marks vanilla's job site search in the villager's core package (see VillagerGoalPackagesMixin), so that
	 * AcquirePoiMixin filters that search, and only that one, through {@link #mayAcquire}.
	 */
	public record Filter(BiPredicate<ServerLevel, BlockPos> original) implements BiPredicate<ServerLevel, BlockPos> {
		@Override
		public boolean test(ServerLevel level, BlockPos pos) {
			return this.original.test(level, pos);
		}
	}
}
