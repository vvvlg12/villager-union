package com.vvvlg.fairtrade.order;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * What a master makes for a special order, decided only when it is collected: from the order's seed, so it is a
 * surprise till then. Weapons, armor and tools are diamond ones with more and stronger enchantments than any trade
 * gives; a librarian writes a book of enchantments at their highest level, a cartographer draws maps to far
 * structures, a fletcher makes an enchanted bow or crossbow or a stack of tipped arrows, a mason a load of fine stone.
 */
public final class OrderGoods {
	/** The professions that take special orders: the crafts. */
	public static final List<String> PROFESSIONS = List.of("weaponsmith", "armorer", "toolsmith", "librarian", "cartographer", "fletcher", "mason");

	private static final Map<String, List<Item>> ITEMS = Map.of(
		"weaponsmith", List.of(Items.DIAMOND_SWORD, Items.DIAMOND_AXE),
		"armorer", List.of(Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS),
		"toolsmith", List.of(Items.DIAMOND_PICKAXE, Items.DIAMOND_SHOVEL, Items.DIAMOND_AXE, Items.DIAMOND_HOE),
		"librarian", List.of(Items.ENCHANTED_BOOK),
		"cartographer", List.of(Items.FILLED_MAP),
		"fletcher", List.of(Items.BOW, Items.CROSSBOW, Items.TIPPED_ARROW),
		"mason", List.of(Items.QUARTZ_BRICKS, Items.CHISELED_QUARTZ_BLOCK, Items.DEEPSLATE_TILES, Items.POLISHED_BLACKSTONE_BRICKS,
			Items.TUFF_BRICKS, Items.CHISELED_TUFF_BRICKS, Items.MUD_BRICKS, Items.PRISMARINE_BRICKS, Items.DARK_PRISMARINE,
			Items.PURPUR_BLOCK, Items.RESIN_BRICKS, Items.CHISELED_RESIN_BRICKS)
	);

	/** Potions of a fletcher's arrows: lasting ones for a good order, strong ones for better. */
	private static final List<Holder<Potion>> ARROWS = List.of(Potions.LONG_SLOWNESS, Potions.LONG_WEAKNESS, Potions.LONG_POISON, Potions.HARMING);
	private static final List<Holder<Potion>> STRONG_ARROWS = List.of(Potions.STRONG_SLOWNESS, Potions.STRONG_POISON, Potions.STRONG_HARMING);

	/** Where a cartographer's maps lead (the mod's structure tags), with the map's mark and name. */
	private record Destination(String name, Holder<MapDecorationType> mark) {
		TagKey<Structure> tag() {
			return TagKey.create(Registries.STRUCTURE, FairTrade.id("order_map/" + this.name));
		}
	}

	private static final Destination MANSION = new Destination("mansion", MapDecorationTypes.WOODLAND_MANSION);
	private static final List<Destination> DESTINATIONS = List.of(
		new Destination("monument", MapDecorationTypes.OCEAN_MONUMENT),
		new Destination("trial_chambers", MapDecorationTypes.TRIAL_CHAMBERS),
		new Destination("jungle_temple", MapDecorationTypes.JUNGLE_TEMPLE),
		new Destination("swamp_hut", MapDecorationTypes.SWAMP_HUT)
	);
	/** How far a cartographer looks for a map's destination, in chunks (as far as vanilla's explorer maps). */
	private static final int MAP_SEARCH = 100;

	private OrderGoods() {
	}

	public static boolean takesOrders(String profession) {
		return ITEMS.containsKey(profession);
	}

	/** Whether making the profession's order searches the world (a cartographer's maps): best done once, at the hand-over. */
	public static boolean searchesTheWorld(String profession) {
		return "cartographer".equals(profession);
	}

	/** The kinds of things an order of this profession can turn out to be. */
	public static List<Item> kinds(String profession) {
		return ITEMS.getOrDefault(profession, List.of());
	}

	/** What the villager seems to make in its round of work number {@code round}: each of its kinds in turn, giving nothing away. */
	public static Item roundItem(String profession, int round) {
		List<Item> items = ITEMS.getOrDefault(profession, List.of(Items.AIR));
		return items.get(Math.floorMod(round, items.size()));
	}

	/**
	 * Makes the order. Empty only if nothing can be made of it: a cartographer that found no structure to draw a map
	 * to (a world without them).
	 *
	 * @param origin where maps are drawn from: the villager's place
	 * @param maker  "a weaponsmith of the village at 120, -40", for the description
	 */
	public static List<ItemStack> make(ServerLevel level, BlockPos origin, String profession, Quality quality, List<String> flaws, long seed,
		Component maker) {
		RandomSource random = RandomSource.create(seed);
		List<Item> items = ITEMS.getOrDefault(profession, List.of());
		if (items.isEmpty()) {
			return List.of();
		}

		Item item = items.get(random.nextInt(items.size()));
		List<ItemStack> made = switch (profession) {
			case "librarian" -> List.of(book(level, quality, random));
			case "cartographer" -> maps(level, origin, quality, random);
			case "mason" -> stone(item, quality);
			default -> item == Items.TIPPED_ARROW ? List.of(arrows(quality, random)) : List.of(equipment(level, item, quality, random));
		};

		for (ItemStack stack : made) {
			describe(stack, quality, flaws, maker);
		}

		return made;
	}

	/** A diamond weapon, piece of armor or tool, a bow or a crossbow, enchanted as the quality says, with more durability. */
	private static ItemStack equipment(ServerLevel level, Item item, Quality quality, RandomSource random) {
		ItemStack stack = new ItemStack(item);
		List<Holder<Enchantment>> pool = new ArrayList<>(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements()
			.filter(enchantment -> !enchantment.is(EnchantmentTags.CURSE) && enchantment.value().isSupportedItem(stack)
				&& (quality == Quality.MASTERWORK || !enchantment.is(EnchantmentTags.TREASURE)))
			.map(enchantment -> (Holder<Enchantment>) enchantment)
			.toList());
		List<Holder<Enchantment>> chosen = choose(pool, quality.enchantments(), random);
		for (int i = 0; i < chosen.size(); i++) {
			Enchantment enchantment = chosen.get(i).value();
			boolean highest = quality == Quality.MASTERWORK || quality == Quality.EXCELLENT && i == 0;
			stack.enchant(chosen.get(i), highest ? enchantment.getMaxLevel() : strongHalf(enchantment, random));
		}

		if (stack.isDamageableItem()) {
			stack.set(DataComponents.MAX_DAMAGE, (int) Math.round(stack.getMaxDamage() * (quality == Quality.MASTERWORK ? 2.0 : 1.5)));
		}

		return stack;
	}

	/** A book of one, two or three enchantments that go together, each at its highest level; treasure ones only in a masterwork. */
	private static ItemStack book(ServerLevel level, Quality quality, RandomSource random) {
		ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
		List<Holder<Enchantment>> pool = new ArrayList<>(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements()
			.filter(enchantment -> !enchantment.is(EnchantmentTags.CURSE) && (quality == Quality.MASTERWORK || !enchantment.is(EnchantmentTags.TREASURE)))
			.map(enchantment -> (Holder<Enchantment>) enchantment)
			.toList());
		for (Holder<Enchantment> enchantment : choose(pool, quality.ordinal() + 1, random)) {
			book.enchant(enchantment, enchantment.value().getMaxLevel());
		}

		return book;
	}

	/** Up to {@code count} enchantments of the pool, picked at random, that go together. */
	private static List<Holder<Enchantment>> choose(List<Holder<Enchantment>> pool, int count, RandomSource random) {
		List<Holder<Enchantment>> left = new ArrayList<>(pool);
		List<Holder<Enchantment>> chosen = new ArrayList<>();
		while (chosen.size() < count && !left.isEmpty()) {
			Holder<Enchantment> picked = left.remove(random.nextInt(left.size()));
			if (chosen.stream().allMatch(other -> Enchantment.areCompatible(picked, other))) {
				chosen.add(picked);
			}
		}

		return chosen;
	}

	/** A level in the upper half of the enchantment's levels. */
	private static int strongHalf(Enchantment enchantment, RandomSource random) {
		int max = enchantment.getMaxLevel();
		int low = Math.max(enchantment.getMinLevel(), (max + 1) / 2);
		return low + random.nextInt(max - low + 1);
	}

	/** Maps to far structures: one for a good order, two for an excellent one, a woodland mansion and two more for a masterwork. */
	private static List<ItemStack> maps(ServerLevel level, BlockPos origin, Quality quality, RandomSource random) {
		List<Destination> left = new ArrayList<>(DESTINATIONS);
		List<Destination> wanted = new ArrayList<>();
		if (quality == Quality.MASTERWORK) {
			wanted.add(MANSION);
		}

		while (wanted.size() < (quality == Quality.MASTERWORK ? 3 : quality.ordinal() + 1) && !left.isEmpty()) {
			wanted.add(left.remove(random.nextInt(left.size())));
		}

		List<ItemStack> maps = new ArrayList<>();
		for (Destination destination : wanted) {
			BlockPos found = level.findNearestMapStructure(destination.tag(), origin, MAP_SEARCH, true);
			if (found != null) {
				ItemStack map = MapItem.create(level, found.getX(), found.getZ(), (byte) 2, true, true);
				MapItem.renderBiomePreviewMap(level, map);
				MapItemSavedData.addTargetDecoration(map, found, "+", destination.mark());
				map.set(DataComponents.ITEM_NAME, ServerText.tr("fairtrade.order.map." + destination.name()));
				maps.add(map);
			}
		}

		return maps;
	}

	/** Arrows tipped with a lasting potion, or a strong one in a better order: 32, 48 or 64. */
	private static ItemStack arrows(Quality quality, RandomSource random) {
		List<Holder<Potion>> potions = quality == Quality.GOOD ? ARROWS : STRONG_ARROWS;
		ItemStack arrows = new ItemStack(Items.TIPPED_ARROW, 32 + 16 * quality.ordinal());
		arrows.set(DataComponents.POTION_CONTENTS, new PotionContents(potions.get(random.nextInt(potions.size()))));
		return arrows;
	}

	/** A load of fine stone: one, two or four stacks. */
	private static List<ItemStack> stone(Item item, Quality quality) {
		int stacks = quality == Quality.MASTERWORK ? 4 : quality.ordinal() + 1;
		List<ItemStack> load = new ArrayList<>();
		for (int i = 0; i < stacks; i++) {
			load.add(new ItemStack(item, 64));
		}

		return load;
	}

	/** How it came out, what it lacks, and who made it; a masterwork's name shines. */
	private static void describe(ItemStack stack, Quality quality, List<String> flaws, Component maker) {
		ItemLore lore = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY)
			.withLineAdded(ServerText.tr("fairtrade.order.quality." + quality.getName()).withStyle(quality.color()));
		for (String flaw : flaws) {
			lore = lore.withLineAdded(ServerText.tr("fairtrade.crafting.flaw." + flaw).withStyle(ChatFormatting.RED));
		}

		stack.set(DataComponents.LORE, lore.withLineAdded(maker.copy().withStyle(ChatFormatting.GRAY)));
		if (quality == Quality.MASTERWORK) {
			stack.set(DataComponents.RARITY, Rarity.EPIC);
		}
	}
}
