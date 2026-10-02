package com.vvvlg.fairtrade.crafting;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import org.jspecify.annotations.Nullable;

/**
 * What each profession does, step by step, while it makes something: the station it goes to, what it holds there,
 * the sounds and particles of the work. A weaponsmith heats an ingot at the lava, hammers it on the anvil, heats it
 * again and hammers out the blade, quenches it in water for a moment and sharpens it at its grindstone. The steps
 * share the making time between them as the work would (the quench is a few seconds, the forging most of it), so one
 * round takes as long as the making. Steps whose station the shop doesn't have are skipped; the workstation is
 * always there. A store (tier 3) must have every station of its trade (the shop rules require them).
 */
public final class WorkSteps {
	private WorkSteps() {
	}

	/**
	 * A kind of block a step is done at, named for reports ("lava", "anvil").
	 *
	 * @param above how far above it the villager may stand to work at it: 1 for what may be sunk in the floor (lava,
	 *              water, a field)
	 * @param below how far below it: 1 for something on a counter, more for what hangs from the ceiling (chains) or
	 *              stands on a shelf (candles)
	 */
	public record Station(String name, Predicate<BlockState> blocks, int above, int below) implements Predicate<BlockState> {
		Station(String name, Predicate<BlockState> blocks) {
			this(name, blocks, 0, 1);
		}

		@Override
		public boolean test(BlockState state) {
			return this.blocks.test(state);
		}

		@Override
		public String toString() {
			return this.name;
		}
	}

	/** How much a step matters to what is made, when the villager can't do it (no such station, or none it can get to). */
	public enum Need {
		/** Only for the eye: skipped. */
		NONE,
		/** Done without it, the thing comes out worse: a sword not sharpened, fewer cuts of meat. */
		QUALITY,
		/** Can't be done without it: no forge, no iron sword. */
		KEY
	}

	/**
	 * One step.
	 *
	 * @param station     the block to work at; null for the villager's own workstation
	 * @param holds       what the villager holds from its arrival, null to keep what it has
	 * @param share       its share of the making time, against the other steps' shares
	 * @param makesResult at the end of the step it holds what it is making
	 * @param need        what it means for the thing when the villager can't do the step
	 * @param flaw        for a step of quality, the flaw of a thing made without it ("not_sharpened")
	 */
	public record Step(@Nullable Station station, @Nullable Item holds, Effect effect, int share, boolean makesResult, Need need,
		@Nullable String flaw) {
		/** At a station (null: the workstation), taking up {@code holds} there if it isn't null. */
		static Step at(@Nullable Station station, @Nullable Item holds, Effect effect, int share) {
			return new Step(station, holds, effect, share, false, Need.NONE, null);
		}

		static Step at(@Nullable Station station, Effect effect, int share) {
			return at(station, null, effect, share);
		}

		/** The step turns what it holds into the result at its end. */
		Step making() {
			return new Step(this.station, this.holds, this.effect, this.share, true, this.need, this.flaw);
		}

		/** The thing can't be made without this step. */
		Step key() {
			return new Step(this.station, this.holds, this.effect, this.share, this.makesResult, Need.KEY, null);
		}

		/** Without this step the thing comes out worse. */
		Step quality(String flaw) {
			return new Step(this.station, this.holds, this.effect, this.share, this.makesResult, Need.QUALITY, flaw);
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
	// The same blocks as the shop rules' conditions for them (data/minecraft/fairtrade/shop_rules).

	private static final TagKey<Block> CHESTS = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "chests"));
	private static final TagKey<Block> BARRELS = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "barrels"));

	/** A lava cauldron or a pool of lava: the forge. */
	static final Station LAVA = new Station("lava", state -> state.getFluidState().is(FluidTags.LAVA) || state.is(Blocks.LAVA_CAULDRON), 1, 1);
	/** A water cauldron or water. */
	static final Station WATER = new Station("water", state -> state.getFluidState().is(FluidTags.WATER) || state.is(Blocks.WATER_CAULDRON), 1, 1);
	static final Station ANVIL = new Station("anvil", state -> state.is(BlockTags.ANVIL));
	static final Station GRINDSTONE = new Station("grindstone", state -> state.is(Blocks.GRINDSTONE));
	static final Station BOOKSHELF = new Station("bookshelf", state -> state.is(Blocks.BOOKSHELF) || state.is(Blocks.CHISELED_BOOKSHELF) || state.is(BlockTags.WOODEN_SHELVES));
	/** Where a cartographer spreads its maps: a lectern or a shelf. */
	static final Station MAP_STAND = new Station("map_stand", state -> state.is(Blocks.LECTERN) || state.is(BlockTags.WOODEN_SHELVES));
	static final Station CAULDRON = new Station("cauldron", state -> state.getBlock() instanceof AbstractCauldronBlock);
	static final Station STORAGE = new Station("storage", state -> state.is(CHESTS) || state.is(BARRELS) || state.is(Blocks.CHEST) || state.is(Blocks.BARREL));
	/** Where a fisherman smokes its catch: a campfire or a smoker. */
	static final Station SMOKEHOUSE = new Station("smokehouse", state -> state.is(BlockTags.CAMPFIRES) || state.is(Blocks.SMOKER));
	/** Where a farmer bakes: a furnace or a smoker. */
	static final Station OVEN = new Station("oven", state -> state.is(Blocks.FURNACE) || state.is(Blocks.SMOKER));
	static final Station CANDLES = new Station("candles", state -> state.is(BlockTags.CANDLES), 0, 2);
	/** A butcher's cold store. */
	static final Station ICE = new Station("ice", state -> state.is(Blocks.PACKED_ICE) || state.is(Blocks.BLUE_ICE));
	/** Where a butcher hangs its meat. */
	static final Station CHAINS = new Station("chains", state -> state.is(BlockTags.CHAINS), 0, 3);
	/** Crops, or the farmland they grow on. */
	static final Station FIELD = new Station("field", state -> state.is(BlockTags.CROPS) || state.is(Blocks.FARMLAND), 1, 1);
	static final Station HAY = new Station("hay", state -> state.is(Blocks.HAY_BLOCK));
	static final Station LOG = new Station("log", state -> state.is(BlockTags.LOGS));
	static final Station TARGET = new Station("target", state -> state.is(Blocks.TARGET));
	static final Station CARPET = new Station("carpet", state -> state.is(BlockTags.WOOL_CARPETS));
	/** A mason's stock of stone to cut: cobblestone. */
	static final Station RAW_STONE = new Station("raw_stone", state -> state.is(Blocks.COBBLESTONE) || state.is(Blocks.MOSSY_COBBLESTONE) || state.is(Blocks.COBBLED_DEEPSLATE));
	static final Station WOOL = new Station("wool", state -> state.is(BlockTags.WOOL));

	/**
	 * The things of a trade a villager works at and doesn't climb onto: workstations, anvils, cauldrons, chests,
	 * shelves, ovens, ice, hay, targets, and the village's bell. Vanilla's paths go over them as over any block (into
	 * a cauldron's lava or water too), and up a bell onto a wall.
	 */
	public static boolean workBlock(BlockState state) {
		return ANVIL.test(state) || GRINDSTONE.test(state) || BOOKSHELF.test(state) || MAP_STAND.test(state) || CAULDRON.test(state)
			|| SMOKEHOUSE.test(state) || OVEN.test(state) || STORAGE.test(state) || ICE.test(state) || HAY.test(state) || TARGET.test(state)
			|| state.is(Blocks.BREWING_STAND) || state.is(Blocks.BELL) || PoiTypes.forState(state).filter(VillagerProfession.ALL_ACQUIRABLE_JOBS).isPresent();
	}

	// ---- Effects -------------------------------------------------------------------------------------------------
	// A step lasts from a few seconds (the quench) to a minute or so: the sounds come every second or two, the
	// handwork in bursts with rests between them.

	static final Effect HEAT = new Effect(30, 0, SoundEvents.LAVA_POP, 0.6F, 1.0F, ParticleTypes.FLAME, 4, false, SoundEvents.LAVA_AMBIENT);
	/** A hiss and a cloud of steam as the hot steel goes in, then a little steam a while. */
	static final Effect QUENCH = new Effect(12, 0, SoundEvents.FIRE_EXTINGUISH, 0.4F, 1.3F, ParticleTypes.CLOUD, 8, false, SoundEvents.LAVA_EXTINGUISH);
	static final Effect HAMMER = new Effect(10, 4, SoundEvents.ANVIL_USE, 0.3F, 1.2F, ParticleTypes.CRIT, 5, true, null);
	static final Effect GRIND = new Effect(30, 0, SoundEvents.GRINDSTONE_USE, 0.5F, 1.0F, ParticleTypes.CRIT, 3, true, null);
	static final Effect SMITH = new Effect(20, 3, SoundEvents.SMITHING_TABLE_USE, 0.5F, 1.0F, ParticleTypes.CRIT, 3, true, null);
	static final Effect TEMPER = new Effect(40, 0, SoundEvents.BLASTFURNACE_FIRE_CRACKLE, 0.7F, 1.0F, ParticleTypes.SMOKE, 4, false, null);
	static final Effect BROWSE = new Effect(40, 0, SoundEvents.BOOK_PAGE_TURN, 0.8F, 1.0F, ParticleTypes.ENCHANT, 6, false, SoundEvents.CHISELED_BOOKSHELF_PICKUP);
	static final Effect WRITE = new Effect(25, 3, SoundEvents.BOOK_PAGE_TURN, 0.5F, 1.2F, ParticleTypes.ENCHANT, 3, true, null);
	static final Effect DRAW = new Effect(30, 3, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 0.4F, 1.0F, null, 0, true, null);
	static final Effect FILL = new Effect(40, 0, SoundEvents.BOTTLE_FILL, 0.6F, 1.0F, ParticleTypes.SPLASH, 6, false, null);
	static final Effect BREW = new Effect(40, 0, SoundEvents.BREWING_STAND_BREW, 0.6F, 1.0F, ParticleTypes.BUBBLE_POP, 5, false, null);
	static final Effect BLESS = new Effect(40, 0, SoundEvents.AMETHYST_BLOCK_CHIME, 0.5F, 1.0F, ParticleTypes.ENCHANT, 8, false, null);
	static final Effect FISH = new Effect(60, 0, SoundEvents.FISHING_BOBBER_SPLASH, 0.6F, 1.0F, ParticleTypes.SPLASH, 10, true, SoundEvents.FISHING_BOBBER_THROW);
	static final Effect CLEAN = new Effect(15, 3, SoundEvents.COD_FLOP, 0.5F, 1.0F, null, 0, true, null);
	static final Effect SMOKE = new Effect(40, 0, SoundEvents.SMOKER_SMOKE, 0.7F, 1.0F, ParticleTypes.CAMPFIRE_COSY_SMOKE, 1, false, null);
	static final Effect PACK = new Effect(60, 0, null, 0.0F, 1.0F, null, 0, true, SoundEvents.BARREL_OPEN);
	static final Effect COLD = new Effect(40, 0, SoundEvents.GLASS_HIT, 0.4F, 1.4F, ParticleTypes.SNOWFLAKE, 4, false, SoundEvents.BARREL_OPEN);
	static final Effect CUT = new Effect(12, 3, SoundEvents.CHAIN_HIT, 0.5F, 1.0F, null, 0, true, null);
	static final Effect HARVEST = new Effect(30, 0, SoundEvents.CROP_BREAK, 0.7F, 1.0F, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.WHEAT.defaultBlockState()),
		8, true, null);
	static final Effect BIND = new Effect(30, 0, SoundEvents.GRASS_BREAK, 0.5F, 1.0F, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.HAY_BLOCK.defaultBlockState()),
		6, true, null);
	static final Effect COMPOST = new Effect(30, 0, SoundEvents.COMPOSTER_FILL, 0.7F, 1.0F, ParticleTypes.COMPOSTER, 6, true, null);
	static final Effect BAKE = new Effect(40, 0, SoundEvents.FURNACE_FIRE_CRACKLE, 0.7F, 1.0F, ParticleTypes.SMOKE, 3, false, null);
	static final Effect CHOP = new Effect(12, 4, SoundEvents.WOOD_HIT, 0.8F, 1.0F, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_LOG.defaultBlockState()),
		6, true, null);
	static final Effect FLETCH = new Effect(20, 3, SoundEvents.BUNDLE_INSERT, 0.4F, 1.2F, null, 0, true, null);
	/** A shot at the target to try the new bow or arrows. */
	static final Effect TRY = new Effect(40, 0, SoundEvents.ARROW_HIT, 0.6F, 1.0F, ParticleTypes.CRIT, 6, true, SoundEvents.ARROW_SHOOT);
	static final Effect SOAK = new Effect(40, 0, SoundEvents.GENERIC_SPLASH, 0.5F, 1.0F, ParticleTypes.SPLASH, 8, true, null);
	static final Effect SEW = new Effect(15, 4, SoundEvents.WOOL_HIT, 0.5F, 1.2F, null, 0, true, null);
	static final Effect CHIP = new Effect(12, 4, SoundEvents.STONE_HIT, 0.7F, 1.0F, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()),
		6, true, null);
	static final Effect SAW = new Effect(40, 0, SoundEvents.UI_STONECUTTER_TAKE_RESULT, 0.5F, 1.0F, null, 0, true, null);
	static final Effect SHEAR = new Effect(30, 0, SoundEvents.SHEEP_SHEAR, 0.6F, 1.0F,
		new BlockParticleOption(ParticleTypes.BLOCK, Blocks.WOOL.white().defaultBlockState()), 6, true, null);
	static final Effect WEAVE = new Effect(40, 0, SoundEvents.UI_LOOM_TAKE_RESULT, 0.5F, 1.0F, null, 0, true, null);
	/** Any other work: the arms go. */
	static final Effect WORK = new Effect(20, 3, null, 0.0F, 1.0F, null, 0, true, null);

	/** Cutting a diamond on the grindstone: sparks, no fire. */
	static final Effect FACET = new Effect(25, 0, SoundEvents.GRINDSTONE_USE, 0.4F, 1.5F, ParticleTypes.ELECTRIC_SPARK, 4, true, null);
	/** Setting a cut stone on the anvil: light taps. */
	static final Effect FIT = new Effect(15, 3, SoundEvents.ANVIL_USE, 0.15F, 1.8F, ParticleTypes.CRIT, 2, true, null);
	/** Small work by hand: a lantern, a clock, a compass, shears. */
	static final Effect TINKER = new Effect(20, 3, SoundEvents.CHAIN_HIT, 0.3F, 1.6F, null, 0, true, null);
	static final Effect SIFT = new Effect(20, 0, SoundEvents.GRAVEL_HIT, 0.6F, 1.0F, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.GRAVEL.defaultBlockState()),
		6, true, null);

	// ---- Rounds --------------------------------------------------------------------------------------------------
	// What a villager does depends on what it makes: a diamond is cut and set, not heated in the lava; a bell is cast
	// of gold, which isn't quenched; cooked chicken starts as a chicken. Shares are about a hundred, roughly in
	// percent of the making time.

	private static final List<Step> DEFAULT = List.of(Step.at(null, WORK, 100).making());

	/**
	 * The steps of a profession (by its id's path) making the item; professions of other mods work at their
	 * workstation.
	 */
	public static List<Step> of(String profession, Item made) {
		String item = BuiltInRegistries.ITEM.getKey(made).getPath();
		return switch (profession) {
			case "weaponsmith", "armorer", "toolsmith" -> smith(profession, item);
			case "librarian" -> librarian(item);
			case "cartographer" -> cartographer(item);
			case "cleric" -> cleric(item);
			case "fisherman" -> fisherman(item);
			case "butcher" -> butcher(item);
			case "farmer" -> farmer(item);
			case "fletcher" -> fletcher(item);
			// A hide from the chest, soaked in the cauldron, cut and sewn on the carpet.
			case "leatherworker" -> List.of(Step.at(STORAGE, Items.LEATHER, PACK, 10), Step.at(null, SOAK, 40), Step.at(CARPET, SEW, 50).making().quality("sewn_in_a_hurry"));
			case "mason" -> mason(item);
			case "shepherd" -> shepherd(item);
			default -> DEFAULT;
		};
	}

	/**
	 * Iron is heated, forged, heated and forged again, quenched a moment and finished (the weaponsmith sharpens it,
	 * the armorer tempers it in its blast furnace, the toolsmith grinds the head and fits the handle). Gold the same
	 * but not quenched; chainmail is rings of iron nuggets; a shield is planks bound with iron; a diamond is cut on the
	 * grindstone and set on the anvil; a stone tool is chipped and fitted.
	 */
	private static List<Step> smith(String profession, String item) {
		Step finish = switch (profession) {
			case "weaponsmith" -> Step.at(null, GRIND, 21);
			case "armorer" -> Step.at(null, TEMPER, 21);
			default -> Step.at(null, SMITH, 25);
		};
		if (item.startsWith("diamond") || item.startsWith("netherite")) {
			return profession.equals("armorer") ? List.of(Step.at(GRINDSTONE, Items.DIAMOND, FACET, 40).quality("roughly_cut"), Step.at(ANVIL, FIT, 60).making().key())
				: List.of(Step.at(GRINDSTONE, Items.DIAMOND, FACET, 35).quality("roughly_cut"), Step.at(ANVIL, FIT, 35).making().key(), finish);
		}

		if (item.startsWith("stone_")) {
			return List.of(Step.at(GRINDSTONE, Items.COBBLESTONE, CHIP, 40).quality("roughly_cut"), Step.at(null, SMITH, 60).making());
		}

		if (item.startsWith("chainmail_")) {
			return List.of(Step.at(LAVA, Items.IRON_NUGGET, HEAT, 25).key(), Step.at(ANVIL, HAMMER, 45).making().key(), finish);
		}

		if (item.equals("shield")) {
			return List.of(Step.at(null, Items.OAK_PLANKS, WORK, 25), Step.at(LAVA, Items.IRON_INGOT, HEAT, 20).key(), Step.at(ANVIL, HAMMER, 35).making().key(), finish);
		}

		boolean gold = item.startsWith("golden_") || item.equals("bell");
		Item ingot = gold ? Items.GOLD_INGOT : Items.IRON_INGOT;
		List<Step> steps = new ArrayList<>();
		if (profession.equals("toolsmith")) {
			// A head forged in one heat, quenched, ground, and fitted to its handle at the smithing table.
			steps.addAll(List.of(Step.at(LAVA, ingot, HEAT, 22).key(), Step.at(ANVIL, HAMMER, 28).making().key()));
			if (!gold) {
				steps.add(Step.at(WATER, QUENCH, 5).quality("not_hardened"));
			}

			steps.add(Step.at(GRINDSTONE, GRIND, 20).quality("not_sharpened"));
		} else {
			steps.addAll(List.of(Step.at(LAVA, ingot, HEAT, 20).key(), Step.at(ANVIL, HAMMER, 22).key(), Step.at(LAVA, HEAT, 12).key(),
				Step.at(ANVIL, HAMMER, 20).making().key()));
			if (!gold) {
				steps.add(Step.at(WATER, QUENCH, 5).quality("not_hardened"));
			}
		}

		steps.add(finish);
		return List.copyOf(steps);
	}

	/** Books are written; a lantern, glass, a clock, a compass or candles are put together from what is in the chest. */
	private static List<Step> librarian(String item) {
		Item raw = switch (item) {
			case "lantern" -> Items.IRON_NUGGET;
			case "glass" -> Items.SAND;
			case "clock" -> Items.GOLD_INGOT;
			case "compass" -> Items.IRON_INGOT;
			default -> item.endsWith("candle") ? Items.HONEYCOMB : null;
		};
		if (raw != null) {
			return List.of(Step.at(STORAGE, raw, PACK, 15), Step.at(null, TINKER, 85).making());
		}

		// A blank book from the shelves, written at the lectern, a look into another book, and the rest of the writing.
		return List.of(Step.at(BOOKSHELF, Items.BOOK, BROWSE, 10), Step.at(null, WRITE, 45), Step.at(BOOKSHELF, BROWSE, 10), Step.at(null, WRITE, 35).making());
	}

	/** Maps are drawn from the atlas; banners painted on wool; an item frame put together from leather and sticks. */
	private static List<Step> cartographer(String item) {
		if (item.endsWith("_banner")) {
			return List.of(Step.at(STORAGE, Items.WOOL.white(), PACK, 15), Step.at(MAP_STAND, BROWSE, 15), Step.at(null, DRAW, 70).making());
		}

		if (item.equals("item_frame")) {
			return List.of(Step.at(STORAGE, Items.LEATHER, PACK, 15), Step.at(null, TINKER, 85).making());
		}

		// Paper from the chest, the atlas on its stand, the map drawn at the table.
		return List.of(Step.at(STORAGE, Items.PAPER, PACK, 10), Step.at(MAP_STAND, BROWSE, 20), Step.at(null, DRAW, 70).making());
	}

	/** Bottles are filled with water, brewed and blessed; redstone, lapis, glowstone and pearls are brewed and blessed. */
	private static List<Step> cleric(String item) {
		if (item.equals("experience_bottle") || item.contains("potion")) {
			return List.of(Step.at(WATER, Items.GLASS_BOTTLE, FILL, 12).key(), Step.at(null, BREW, 60).making(), Step.at(CANDLES, BLESS, 28));
		}

		return List.of(Step.at(null, BREW, 60).making(), Step.at(CANDLES, BLESS, 40));
	}

	/**
	 * Fish are caught, cleaned at the barrel, smoked and packed; a bucket of cod is caught in the bucket; a fishing
	 * rod is made and tried in the water; a campfire is made of sticks.
	 */
	private static List<Step> fisherman(String item) {
		return switch (item) {
			case "cod_bucket", "salmon_bucket", "tropical_fish_bucket", "pufferfish_bucket" ->
				List.of(Step.at(WATER, Items.BUCKET, FISH, 70).making().key(), Step.at(null, PACK, 30));
			case "fishing_rod" -> List.of(Step.at(null, Items.STICK, WORK, 60).making(), Step.at(WATER, FISH, 40).quality("not_tried"));
			case "campfire" -> List.of(Step.at(null, Items.STICK, WORK, 100).making());
			default -> List.of(Step.at(WATER, Items.FISHING_ROD, FISH, 40).key(), Step.at(null, item.contains("salmon") ? Items.SALMON : Items.COD, CLEAN, 15),
				Step.at(SMOKEHOUSE, SMOKE, 30).making().key(), Step.at(null, PACK, 15));
		};
	}

	/** Meat from the cold store (a chicken for cooked chicken, a rabbit for the stew), cut on the hooks, smoked. */
	private static List<Step> butcher(String item) {
		Item meat = switch (item) {
			case "cooked_chicken" -> Items.CHICKEN;
			case "cooked_beef" -> Items.BEEF;
			case "cooked_mutton" -> Items.MUTTON;
			case "rabbit_stew", "cooked_rabbit" -> Items.RABBIT;
			default -> Items.PORKCHOP;
		};
		return List.of(Step.at(ICE, meat, COLD, 12).quality("not_kept_cold"), Step.at(CHAINS, CUT, 20).quality("badly_cut"), Step.at(null, SMOKE, 68).making());
	}

	/**
	 * Wheat (a pumpkin for a pie) from the field, bound by the hay, the rest to the composter, baked in the oven.
	 * Apples, golden carrots and glistering melon aren't baked: picked, and done at the workstation.
	 */
	private static List<Step> farmer(String item) {
		Item crop = switch (item) {
			case "pumpkin_pie" -> Items.PUMPKIN;
			case "apple" -> Items.APPLE;
			case "golden_carrot" -> Items.CARROT;
			case "glistering_melon_slice" -> Items.MELON_SLICE;
			case "suspicious_stew" -> Items.BROWN_MUSHROOM;
			default -> Items.WHEAT;
		};
		if (crop == Items.APPLE || crop == Items.CARROT || crop == Items.MELON_SLICE) {
			return List.of(Step.at(FIELD, crop, HARVEST, 50).key(), Step.at(null, COMPOST, 50).making());
		}

		return List.of(Step.at(FIELD, crop, HARVEST, 25).key(), Step.at(HAY, BIND, 10), Step.at(null, COMPOST, 15), Step.at(OVEN, BAKE, 50).making().key());
	}

	/** Sticks cut from a log, fletched at the table, tried on the target; flint is sifted out of gravel. */
	private static List<Step> fletcher(String item) {
		if (item.equals("flint")) {
			return List.of(Step.at(null, Items.GRAVEL, SIFT, 100).making());
		}

		if (item.equals("tipped_arrow")) {
			return List.of(Step.at(null, Items.ARROW, FLETCH, 70).making(), Step.at(TARGET, TRY, 30).quality("not_tried"));
		}

		return List.of(Step.at(LOG, Items.STICK, CHOP, 25).quality("poor_wood"), Step.at(null, FLETCH, 50).making(), Step.at(TARGET, TRY, 25).quality("not_tried"));
	}

	/** A block chipped off the stock (clay for bricks, quartz for quartz, andesite for polished andesite), cut at the stonecutter. */
	private static List<Step> mason(String item) {
		Item raw = switch (item) {
			case "brick" -> Items.CLAY_BALL;
			case "polished_andesite" -> Items.ANDESITE;
			case "polished_diorite" -> Items.DIORITE;
			case "polished_granite" -> Items.GRANITE;
			case "dripstone_block" -> Items.POINTED_DRIPSTONE;
			default -> item.startsWith("quartz") ? Items.QUARTZ : item.contains("terracotta") ? Items.CLAY_BALL : Items.STONE;
		};
		return List.of(Step.at(RAW_STONE, raw, CHIP, 40).quality("short_of_stone"), Step.at(null, SAW, 60).making());
	}

	/** Wool shorn and woven at the loom; shears are made of iron; a painting is painted on wool. */
	private static List<Step> shepherd(String item) {
		if (item.equals("shears")) {
			return List.of(Step.at(null, Items.IRON_INGOT, TINKER, 100).making());
		}

		if (item.equals("painting")) {
			return List.of(Step.at(WOOL, Items.WOOL.white(), SHEAR, 30).quality("short_of_wool"), Step.at(null, DRAW, 70).making());
		}

		return List.of(Step.at(WOOL, Items.WOOL.white(), SHEAR, 35).quality("short_of_wool"), Step.at(null, WEAVE, 65).making());
	}
}
