package com.vvvlg.fairtrade.crafting;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import org.jspecify.annotations.Nullable;

/**
 * What each profession does, step by step, while it makes something: the station it goes to, what it holds there,
 * the sounds and particles of the work. A weaponsmith takes an ingot at the lava, quenches it in water, hammers it
 * on the anvil into the sword, then sharpens it at its grindstone. The steps share the making time between them, so
 * one round of them takes as long as the making. Steps whose station the shop doesn't have are skipped; the
 * workstation is always there.
 */
public final class WorkSteps {
	private WorkSteps() {
	}

	/**
	 * One step.
	 *
	 * @param station     the block to work at; null for the villager's own workstation
	 * @param holds       what the villager holds from its arrival, null to keep what it has
	 * @param share       its share of the making time, against the other steps' shares
	 * @param makesResult at the end of the step it holds what it is making
	 */
	public record Step(@Nullable Predicate<BlockState> station, @Nullable Item holds, Effect effect, int share, boolean makesResult) {
		static Step at(Predicate<BlockState> station, @Nullable Item holds, Effect effect, int share) {
			return new Step(station, holds, effect, share, false);
		}

		/** At the workstation, where the work is finished: it holds the result at the end. */
		static Step finish(Effect effect, int share) {
			return new Step(null, null, effect, share, true);
		}

		/** At the workstation, the work goes on elsewhere. */
		static Step workstation(Effect effect, int share) {
			return new Step(null, null, effect, share, false);
		}

		/** The step turns what it holds into the result at its end. */
		Step making() {
			return new Step(this.station, this.holds, this.effect, this.share, true);
		}

		/** Worked at a fluid (lava, water), which may be sunk in the floor with the villager standing above it. */
		boolean atFluid() {
			return this.station == LAVA || this.station == WATER;
		}
	}

	/**
	 * The sounds and particles of a step: a sound and a puff of particles over the station every {@code interval}
	 * ticks, the arms swung if it is handwork, and a sound once when the villager gets there. With a {@code burst},
	 * that many in a row and then a rest as long as two (a smith's hammer: four blows, a breath, four more).
	 */
	public record Effect(int interval, int burst, @Nullable SoundEvent sound, float volume, float pitch, @Nullable ParticleOptions particle, int count,
		boolean swing, @Nullable SoundEvent arrival) {

		void play(ServerLevel level, Villager villager, BlockPos station, int tick) {
			double x = station.getX() + 0.5;
			double y = station.getY() + 1.0;
			double z = station.getZ() + 0.5;
			if (tick == 0 && this.arrival != null) {
				level.playSound(null, station, this.arrival, SoundSource.NEUTRAL, 0.6F, 1.0F);
			}

			if (tick % this.interval != 0 || this.burst > 0 && tick / this.interval % (this.burst + 2) >= this.burst) {
				return;
			}

			if (this.sound != null) {
				float pitch = this.pitch + (level.getRandom().nextFloat() - 0.5F) * 0.15F;
				level.playSound(null, station, this.sound, SoundSource.NEUTRAL, this.volume, pitch);
			}

			if (this.particle != null) {
				level.sendParticles(this.particle, x, y, z, this.count, 0.2, 0.1, 0.2, 0.02);
			}

			if (this.swing) {
				WorkAnimation.swing(level, villager);
			}
		}
	}

	// ---- Stations ------------------------------------------------------------------------------------------------

	static final Predicate<BlockState> LAVA = state -> state.getFluidState().is(FluidTags.LAVA) || state.is(Blocks.LAVA_CAULDRON);
	static final Predicate<BlockState> WATER = state -> state.getFluidState().is(FluidTags.WATER) || state.is(Blocks.WATER_CAULDRON);
	static final Predicate<BlockState> ANVIL = state -> state.is(BlockTags.ANVIL);
	static final Predicate<BlockState> GRINDSTONE = state -> state.is(Blocks.GRINDSTONE);
	static final Predicate<BlockState> BOOKSHELF = state -> state.is(Blocks.BOOKSHELF) || state.is(Blocks.CHISELED_BOOKSHELF);
	static final Predicate<BlockState> LECTERN = state -> state.is(Blocks.LECTERN);
	static final Predicate<BlockState> CAULDRON = state -> state.getBlock() instanceof AbstractCauldronBlock;
	static final Predicate<BlockState> FIRE = state -> state.is(BlockTags.CAMPFIRES) || state.is(Blocks.SMOKER) || state.is(Blocks.FURNACE);
	static final Predicate<BlockState> OVEN = state -> state.is(Blocks.SMOKER) || state.is(Blocks.FURNACE);
	static final Predicate<BlockState> BARREL = state -> state.is(Blocks.BARREL) || state.is(Blocks.CHEST);
	static final Predicate<BlockState> CROPS = state -> state.is(BlockTags.CROPS);
	static final Predicate<BlockState> LOG = state -> state.is(BlockTags.LOGS);
	static final Predicate<BlockState> STONE = state -> state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(Blocks.COBBLESTONE);
	static final Predicate<BlockState> WOOL = state -> state.is(BlockTags.WOOL);

	/**
	 * The things of a trade a villager works at and doesn't climb onto: workstations, anvils, cauldrons, chests,
	 * bookshelves, ovens, and the village's bell. Vanilla's paths go over them as over any block (into a cauldron's
	 * lava or water too), and up a bell onto a wall.
	 */
	public static boolean workBlock(BlockState state) {
		return ANVIL.test(state) || GRINDSTONE.test(state) || BOOKSHELF.test(state) || LECTERN.test(state) || CAULDRON.test(state) || FIRE.test(state)
			|| BARREL.test(state) || state.is(Blocks.BREWING_STAND) || state.is(Blocks.BELL)
			|| PoiTypes.forState(state).filter(VillagerProfession.ALL_ACQUIRABLE_JOBS).isPresent();
	}

	// ---- Effects -------------------------------------------------------------------------------------------------

	// A step lasts a good part of a minute (the making takes minutes): the sounds come every second or two, the
	// handwork in bursts with rests between them.
	static final Effect HEAT = new Effect(30, 0, SoundEvents.LAVA_POP, 0.6F, 1.0F, ParticleTypes.FLAME, 4, false, SoundEvents.LAVA_AMBIENT);
	static final Effect QUENCH = new Effect(40, 0, SoundEvents.FIRE_EXTINGUISH, 0.3F, 1.4F, ParticleTypes.CLOUD, 5, false, SoundEvents.LAVA_EXTINGUISH);
	static final Effect HAMMER = new Effect(10, 4, SoundEvents.ANVIL_USE, 0.3F, 1.2F, ParticleTypes.CRIT, 5, true, null);
	static final Effect GRIND = new Effect(30, 0, SoundEvents.GRINDSTONE_USE, 0.5F, 1.0F, ParticleTypes.CRIT, 3, true, null);
	static final Effect SMITH = new Effect(20, 3, SoundEvents.SMITHING_TABLE_USE, 0.5F, 1.0F, ParticleTypes.CRIT, 3, true, null);
	static final Effect FURNACE = new Effect(40, 0, SoundEvents.BLASTFURNACE_FIRE_CRACKLE, 0.7F, 1.0F, ParticleTypes.SMOKE, 4, false, null);
	static final Effect PAGES = new Effect(40, 0, SoundEvents.BOOK_PAGE_TURN, 0.8F, 1.0F, ParticleTypes.ENCHANT, 6, false, null);
	static final Effect DRAW = new Effect(30, 3, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 0.4F, 1.0F, null, 0, true, null);
	static final Effect FILL = new Effect(40, 0, SoundEvents.BOTTLE_FILL, 0.6F, 1.0F, ParticleTypes.SPLASH, 6, false, null);
	static final Effect BREW = new Effect(40, 0, SoundEvents.BREWING_STAND_BREW, 0.6F, 1.0F, ParticleTypes.BUBBLE_POP, 5, false, null);
	static final Effect SPLASH = new Effect(60, 0, SoundEvents.FISHING_BOBBER_SPLASH, 0.6F, 1.0F, ParticleTypes.SPLASH, 10, true, null);
	static final Effect SMOKE = new Effect(40, 0, SoundEvents.SMOKER_SMOKE, 0.7F, 1.0F, ParticleTypes.CAMPFIRE_COSY_SMOKE, 1, false, null);
	static final Effect PACK = new Effect(60, 0, null, 0.0F, 1.0F, null, 0, true, SoundEvents.BARREL_OPEN);
	static final Effect HARVEST = new Effect(30, 0, SoundEvents.CROP_BREAK, 0.7F, 1.0F, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.WHEAT.defaultBlockState()),
		8, true, null);
	static final Effect COMPOST = new Effect(30, 0, SoundEvents.COMPOSTER_FILL, 0.7F, 1.0F, ParticleTypes.COMPOSTER, 6, true, null);
	static final Effect CHOP = new Effect(12, 4, SoundEvents.WOOD_HIT, 0.8F, 1.0F, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_LOG.defaultBlockState()),
		6, true, null);
	static final Effect CHIP = new Effect(12, 4, SoundEvents.STONE_HIT, 0.7F, 1.0F, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()),
		6, true, null);
	static final Effect SAW = new Effect(40, 0, SoundEvents.UI_STONECUTTER_TAKE_RESULT, 0.5F, 1.0F, null, 0, true, null);
	static final Effect WEAVE = new Effect(40, 0, SoundEvents.UI_LOOM_TAKE_RESULT, 0.5F, 1.0F, null, 0, true, null);
	static final Effect SHEAR = new Effect(30, 0, SoundEvents.SHEEP_SHEAR, 0.6F, 1.0F,
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.WOOL.white().defaultBlockState()), 6, true, null);
	static final Effect SOAK = new Effect(40, 0, SoundEvents.GENERIC_SPLASH, 0.5F, 1.0F, ParticleTypes.SPLASH, 8, true, null);
	/** Any other work: the arms go. */
	static final Effect WORK = new Effect(20, 3, null, 0.0F, 1.0F, null, 0, true, null);

	private static final Map<String, List<Step>> ROUTINES = Map.ofEntries(
		Map.entry("weaponsmith", List.of(Step.at(LAVA, Items.IRON_INGOT, HEAT, 60), Step.at(WATER, null, QUENCH, 40),
			Step.at(ANVIL, null, HAMMER, 80).making(), Step.finish(GRIND, 60))),
		Map.entry("armorer", List.of(Step.at(LAVA, Items.IRON_INGOT, HEAT, 60), Step.at(WATER, null, QUENCH, 40),
			Step.at(ANVIL, null, HAMMER, 80).making(), Step.finish(FURNACE, 50))),
		Map.entry("toolsmith", List.of(Step.at(LAVA, Items.IRON_INGOT, HEAT, 60), Step.at(ANVIL, null, HAMMER, 70),
			Step.at(GRINDSTONE, null, GRIND, 40), Step.finish(SMITH, 60))),
		Map.entry("librarian", List.of(Step.at(BOOKSHELF, Items.BOOK, PAGES, 60), Step.finish(PAGES, 80))),
		Map.entry("cartographer", List.of(Step.at(BOOKSHELF, Items.PAPER, PAGES, 40), Step.at(LECTERN, null, PAGES, 40), Step.finish(DRAW, 80))),
		Map.entry("cleric", List.of(Step.at(WATER, Items.GLASS_BOTTLE, FILL, 40), Step.finish(BREW, 90))),
		Map.entry("fisherman", List.of(Step.at(WATER, Items.COD, SPLASH, 80), Step.at(FIRE, null, SMOKE, 60), Step.finish(PACK, 40))),
		Map.entry("butcher", List.of(Step.at(BARREL, Items.PORKCHOP, PACK, 30), Step.finish(SMOKE, 90))),
		Map.entry("farmer", List.of(Step.at(CROPS, Items.WHEAT, HARVEST, 60), Step.workstation(COMPOST, 40), Step.at(OVEN, null, SMOKE, 60).making())),
		Map.entry("fletcher", List.of(Step.at(LOG, Items.STICK, CHOP, 60), Step.finish(WORK, 70))),
		Map.entry("leatherworker", List.of(Step.at(BARREL, Items.LEATHER, PACK, 30), Step.finish(SOAK, 80))),
		Map.entry("mason", List.of(Step.at(STONE, Items.COBBLESTONE, CHIP, 60), Step.finish(SAW, 70))),
		Map.entry("shepherd", List.of(Step.at(WOOL, Items.WOOL.white(), SHEAR, 50), Step.finish(WEAVE, 80)))
	);
	private static final List<Step> DEFAULT = List.of(Step.finish(WORK, 80));

	/** The steps of a profession (by its id's path); professions of other mods work at their workstation. */
	public static List<Step> of(String profession) {
		return ROUTINES.getOrDefault(profession, DEFAULT);
	}
}
