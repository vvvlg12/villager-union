package com.vvvlg.fairtrade.content;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.fish.FishKind;
import com.vvvlg.fairtrade.fish.SingingFishBlock;
import com.vvvlg.fairtrade.fish.SingingFishBlockEntity;
import com.vvvlg.fairtrade.fish.SingingFishItem;
import com.vvvlg.fairtrade.version.VersionBridge;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.stream.Stream;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;

import org.jspecify.annotations.Nullable;

/**
 * The mod's blocks and items. Only registered when register_content is on: registered content makes the mod loader
 * refuse clients without the mod, so servers that want vanilla clients turn it off and keep the pricing core.
 */
public final class FairTradeContent {
	public static final ResourceKey<Block> SHOP_SIGN_BLOCK = ResourceKey.create(Registries.BLOCK, FairTrade.id("shop_sign"));
	public static final ResourceKey<Item> SHOP_SIGN_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("shop_sign"));
	public static final ResourceKey<Item> LEDGER_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("ledger"));
	public static final ResourceKey<Block> MARKET_BOARD_BLOCK = ResourceKey.create(Registries.BLOCK, FairTrade.id("market_board"));
	public static final ResourceKey<Item> MARKET_BOARD_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("market_board"));
	public static final ResourceKey<Block> CALENDAR_BLOCK = ResourceKey.create(Registries.BLOCK, FairTrade.id("calendar"));
	public static final ResourceKey<Item> CALENDAR_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("calendar"));
	public static final ResourceKey<Block> SHOWCASE_BLOCK = ResourceKey.create(Registries.BLOCK, FairTrade.id("showcase"));
	public static final ResourceKey<Item> SHOWCASE_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("showcase"));
	public static final ResourceKey<BlockEntityType<?>> SHOWCASE_ENTITY = ResourceKey.create(Registries.BLOCK_ENTITY_TYPE, FairTrade.id("showcase"));
	public static final ResourceKey<Block> SINGING_FISH_BLOCK = ResourceKey.create(Registries.BLOCK, FairTrade.id("singing_fish"));
	public static final ResourceKey<Item> SINGING_FISH_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("singing_fish"));
	public static final ResourceKey<Item> SONG_SHEET_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("song_sheet"));
	public static final ResourceKey<Block> BAND_MEMBER_BLOCK = ResourceKey.create(Registries.BLOCK, FairTrade.id("band_member"));
	public static final ResourceKey<Item> BAND_MEMBER_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("band_member"));
	public static final ResourceKey<Block> STALEFISH_BLOCK = ResourceKey.create(Registries.BLOCK, FairTrade.id("stalefish"));
	public static final ResourceKey<Item> STALEFISH_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("stalefish"));
	public static final ResourceKey<Block> CHESS_TABLE_BLOCK = ResourceKey.create(Registries.BLOCK, FairTrade.id("chess_table"));
	public static final ResourceKey<Item> CHESS_TABLE_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("chess_table"));
	public static final ResourceKey<BlockEntityType<?>> CHESS_TABLE_ENTITY = ResourceKey.create(Registries.BLOCK_ENTITY_TYPE, FairTrade.id("chess_table"));
	public static final ResourceKey<BlockEntityType<?>> SINGING_FISH_ENTITY = ResourceKey.create(Registries.BLOCK_ENTITY_TYPE, FairTrade.id("singing_fish"));
	public static final ResourceKey<BlockEntityType<?>> STOCKING_ENTITY = ResourceKey.create(Registries.BLOCK_ENTITY_TYPE, FairTrade.id("stocking"));
	public static final ResourceKey<Item> LABOR_CONTRACT_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("labor_contract"));
	public static final ResourceKey<Item> WORK_SCHEDULE_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("work_schedule"));
	/** The union tablet: a cartographer sells it; it shows what the village holds against the player. */
	public static final ResourceKey<Item> UNION_TABLET_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("union_tablet"));
	/** What rallying villagers hold up; not for players, so in no creative tab. */
	public static final ResourceKey<Item> PLACARD_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("placard"));
	/** What villagers wear on a holiday (drawn on the client only, see HolidayHats); a player may wear it too. Not in a tab. */
	public static final ResourceKey<Item> HOLIDAY_HAT_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("holiday_hat"));
	/** What hangs over the shops on a holiday (drawn on the client only, see Garlands). Not in a tab. */
	public static final ResourceKey<Item> GARLAND_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("garland"));
	/** The mod's own creative tab, besides what it adds to vanilla's. */
	public static final ResourceKey<CreativeModeTab> TAB = ResourceKey.create(Registries.CREATIVE_MODE_TAB, FairTrade.id("villager_union"));

	private static @Nullable Block shopSign;
	private static @Nullable Block marketBoard;
	private static @Nullable Block calendar;
	private static @Nullable Block showcase;
	private static @Nullable Item showcaseItem;
	private static @Nullable BlockEntityType<ShowcaseBlockEntity> showcaseEntity;
	private static @Nullable BlockEntityType<StockingBlockEntity> stockingEntity;
	private static @Nullable Block singingFish;
	private static @Nullable Item singingFishItem;
	private static @Nullable Item songSheet;
	private static @Nullable Block bandMember;
	private static @Nullable Item bandMemberItem;
	private static @Nullable Block stalefish;
	private static @Nullable Item stalefishItem;
	private static @Nullable Block chessTable;
	private static @Nullable Item chessTableItem;
	private static @Nullable BlockEntityType<com.vvvlg.fairtrade.fish.ChessTableBlockEntity> chessTableEntity;
	private static @Nullable BlockEntityType<SingingFishBlockEntity> singingFishEntity;
	private static @Nullable Item signItem;
	private static @Nullable Item boardItem;
	private static @Nullable Item calendarItem;
	private static @Nullable Item ledger;
	private static @Nullable Item laborContract;
	private static @Nullable Item workSchedule;
	private static @Nullable Item placard;
	private static @Nullable Item unionTablet;
	private static final Map<TabletModule, Item> tabletModules = new EnumMap<>(TabletModule.class);
	/** The winter decorations: the firs (one, two, four and eight blocks tall), the stocking and the ornaments. */
	private static final List<Block> firs = new ArrayList<>();
	private static @Nullable Block stocking;
	private static final List<Item> winterItems = new ArrayList<>();
	private static final List<ResourceKey<Block>> winterKeys = new ArrayList<>();
	private static final Map<Ornaments.Kind, Item> ornaments = new EnumMap<>(Ornaments.Kind.class);

	private FairTradeContent() {
	}

	/** Registers the blocks, before the items: on Fabric right away, on NeoForge when the block registry opens. */
	public static void registerBlocks(BiConsumer<ResourceKey<Block>, Block> registry) {
		Block sign = new ShopSignBlock(BlockBehaviour.Properties.of()
			.setId(SHOP_SIGN_BLOCK)
			.mapColor(MapColor.WOOD)
			.strength(1.0F)
			.sound(SoundType.WOOD)
			.noOcclusion()
			.noCollision()
			.ignitedByLava());
		Block board = new MarketBoardBlock(BlockBehaviour.Properties.of()
			.setId(MARKET_BOARD_BLOCK)
			.mapColor(MapColor.WOOD)
			.strength(2.0F)
			.sound(SoundType.WOOD)
			.noOcclusion()
			.ignitedByLava());
		registry.accept(SHOP_SIGN_BLOCK, sign);
		Block wallCalendar = new CalendarBlock(BlockBehaviour.Properties.of()
			.setId(CALENDAR_BLOCK)
			.mapColor(MapColor.WOOL)
			.strength(0.5F)
			.sound(SoundType.WOOD)
			.noOcclusion()
			.noCollision()
			.ignitedByLava());
		registry.accept(MARKET_BOARD_BLOCK, board);
		registry.accept(CALENDAR_BLOCK, wallCalendar);
		Block counter = new ShowcaseBlock(BlockBehaviour.Properties.of()
			.setId(SHOWCASE_BLOCK)
			.mapColor(MapColor.WOOD)
			.strength(2.0F)
			.sound(SoundType.WOOD)
			.noOcclusion()
			.ignitedByLava());
		registry.accept(SHOWCASE_BLOCK, counter);
		String[] firNames = {"small_fir", "fir", "big_fir", "huge_fir"};
		int[] firHeights = {1, 2, 4, 8};
		for (int i = 0; i < firNames.length; i++) {
			int height = firHeights[i];
			ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, FairTrade.id(firNames[i]));
			// The huge fir is a village's: only creative breaks it (and so no piston moves it).
			BlockBehaviour.Properties properties = BlockBehaviour.Properties.of()
				.setId(key)
				.mapColor(MapColor.PLANT)
				.strength(height == 8 ? -1.0F : 0.6F, height == 8 ? 3600000.0F : 0.6F)
				.sound(SoundType.GRASS)
				.lightLevel(state -> state.getValue(FirBlock.LIGHT))
				.noOcclusion()
				.ignitedByLava();
			Block fir = new FirBlock(height, properties);
			registry.accept(key, fir);
			firs.add(fir);
			winterKeys.add(key);
		}

		ResourceKey<Block> stockingKey = ResourceKey.create(Registries.BLOCK, FairTrade.id("stocking"));
		stocking = new StockingBlock(BlockBehaviour.Properties.of()
			.setId(stockingKey)
			.mapColor(MapColor.COLOR_RED)
			.strength(0.3F)
			.sound(SoundType.WOOL)
			.noOcclusion()
			.noCollision()
			.randomTicks()
			.ignitedByLava());
		registry.accept(stockingKey, stocking);
		singingFish = new SingingFishBlock(BlockBehaviour.Properties.of()
			.setId(SINGING_FISH_BLOCK)
			.mapColor(MapColor.WOOD)
			.strength(0.8F)
			.sound(SoundType.WOOD)
			.noOcclusion()
			.noCollision()
			.ignitedByLava());
		registry.accept(SINGING_FISH_BLOCK, singingFish);
		bandMember = new com.vvvlg.fairtrade.fish.BandMemberBlock(BlockBehaviour.Properties.of()
			.setId(BAND_MEMBER_BLOCK)
			.mapColor(MapColor.WOOD)
			.strength(0.8F)
			.sound(SoundType.WOOD)
			.noOcclusion()
			.noCollision()
			.ignitedByLava());
		registry.accept(BAND_MEMBER_BLOCK, bandMember);
		stalefish = new com.vvvlg.fairtrade.fish.StalefishBlock(BlockBehaviour.Properties.of()
			.setId(STALEFISH_BLOCK)
			.mapColor(MapColor.WOOD)
			.strength(0.8F)
			.sound(SoundType.WOOD)
			.noOcclusion()
			.noCollision()
			.ignitedByLava());
		registry.accept(STALEFISH_BLOCK, stalefish);
		chessTable = new com.vvvlg.fairtrade.fish.ChessTableBlock(BlockBehaviour.Properties.of()
			.setId(CHESS_TABLE_BLOCK)
			.mapColor(MapColor.WOOD)
			.strength(1.5F)
			.sound(SoundType.WOOD)
			.noOcclusion()
			.ignitedByLava());
		registry.accept(CHESS_TABLE_BLOCK, chessTable);
		winterKeys.add(stockingKey);
		showcase = counter;
		calendar = wallCalendar;
		shopSign = sign;
		marketBoard = board;
	}

	public static void registerItems(BiConsumer<ResourceKey<Item>, Item> registry) {
		if (shopSign == null || marketBoard == null || calendar == null || showcase == null) {
			throw new IllegalStateException("items before blocks");
		}

		signItem = new BlockItem(shopSign, hint(new Item.Properties().setId(SHOP_SIGN_ITEM).useBlockDescriptionPrefix(), "block.fairtrade.shop_sign.hint"));
		boardItem = new BlockItem(marketBoard, hint(new Item.Properties().setId(MARKET_BOARD_ITEM).useBlockDescriptionPrefix(), "block.fairtrade.market_board.hint"));
		calendarItem = new BlockItem(calendar, hint(new Item.Properties().setId(CALENDAR_ITEM).useBlockDescriptionPrefix(), "block.fairtrade.calendar.hint"));
		showcaseItem = new BlockItem(showcase, hint(new Item.Properties().setId(SHOWCASE_ITEM).useBlockDescriptionPrefix(), "block.fairtrade.showcase.hint"));
		ledger = new Item(hint(new Item.Properties().setId(LEDGER_ITEM).stacksTo(1), "item.fairtrade.ledger.hint"));
		laborContract = new Item(hint(new Item.Properties().setId(LABOR_CONTRACT_ITEM).stacksTo(16), "item.fairtrade.labor_contract.hint"));
		workSchedule = new Item(hint(new Item.Properties().setId(WORK_SCHEDULE_ITEM).stacksTo(1), "item.fairtrade.work_schedule.hint"));
		placard = new Item(new Item.Properties().setId(PLACARD_ITEM).stacksTo(1));
		Item holidayHat = new Item(new Item.Properties().setId(HOLIDAY_HAT_ITEM).stacksTo(1).equippable(EquipmentSlot.HEAD));
		unionTablet = new TabletItem(hint(new Item.Properties().setId(UNION_TABLET_ITEM).stacksTo(1), "item.fairtrade.union_tablet.hint",
			"item.fairtrade.union_tablet.hint_sheets", "item.fairtrade.union_tablet.hint_turn", MODULES_HINT));
		for (TabletModule module : TabletModule.values()) {
			ResourceKey<Item> id = module.item();
			Item item = new Item(hint(new Item.Properties().setId(id).stacksTo(1), "item.fairtrade.tablet_" + module.key() + ".hint",
				"fairtrade.tablet.module.how"));
			tabletModules.put(module, item);
			registry.accept(id, item);
		}

		registry.accept(SHOP_SIGN_ITEM, signItem);
		registry.accept(LEDGER_ITEM, ledger);
		registry.accept(MARKET_BOARD_ITEM, boardItem);
		registry.accept(CALENDAR_ITEM, calendarItem);
		registry.accept(SHOWCASE_ITEM, showcaseItem);
		if (singingFish != null) {
			singingFishItem = new SingingFishItem(singingFish, hint(new Item.Properties().setId(SINGING_FISH_ITEM).useBlockDescriptionPrefix().stacksTo(16),
				"block.fairtrade.singing_fish.hint", "block.fairtrade.singing_fish.hint_use"));
			registry.accept(SINGING_FISH_ITEM, singingFishItem);
			songSheet = new com.vvvlg.fairtrade.fish.SongSheet(hint(new Item.Properties().setId(SONG_SHEET_ITEM).stacksTo(16), "item.fairtrade.song_sheet.hint"));
			registry.accept(SONG_SHEET_ITEM, songSheet);
			if (bandMember != null) {
				bandMemberItem = new com.vvvlg.fairtrade.fish.BandMemberItem(bandMember, hint(new Item.Properties().setId(BAND_MEMBER_ITEM).useBlockDescriptionPrefix().stacksTo(16),
					"block.fairtrade.band_member.hint"));
				registry.accept(BAND_MEMBER_ITEM, bandMemberItem);
			}

			if (stalefish != null) {
				stalefishItem = new BlockItem(stalefish, hint(new Item.Properties().setId(STALEFISH_ITEM).useBlockDescriptionPrefix().stacksTo(1),
					"block.fairtrade.stalefish.hint"));
				registry.accept(STALEFISH_ITEM, stalefishItem);
			}

			if (chessTable != null) {
				chessTableItem = new BlockItem(chessTable, hint(new Item.Properties().setId(CHESS_TABLE_ITEM).useBlockDescriptionPrefix(), "block.fairtrade.chess_table.hint"));
				registry.accept(CHESS_TABLE_ITEM, chessTableItem);
			}
		}

		registry.accept(LABOR_CONTRACT_ITEM, laborContract);
		registry.accept(WORK_SCHEDULE_ITEM, workSchedule);
		registry.accept(PLACARD_ITEM, placard);
		registry.accept(HOLIDAY_HAT_ITEM, holidayHat);
		registry.accept(GARLAND_ITEM, new Item(new Item.Properties().setId(GARLAND_ITEM)));
		registry.accept(UNION_TABLET_ITEM, unionTablet);
		List<Block> winterBlocks = new ArrayList<>(firs);
		if (stocking != null) {
			winterBlocks.add(stocking);
		}

		for (int i = 0; i < winterBlocks.size(); i++) {
			ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, winterKeys.get(i).identifier());
			Item item = new BlockItem(winterBlocks.get(i), hint(new Item.Properties().setId(key).useBlockDescriptionPrefix(),
				"block.fairtrade." + key.identifier().getPath() + ".hint"));
			registry.accept(key, item);
			winterItems.add(item);
		}

		for (Ornaments.Kind kind : Ornaments.Kind.values()) {
			ResourceKey<Item> ornamentKey = kind.item();
			Item item = new Item(hint(new Item.Properties().setId(ornamentKey), kind.garland() ? "item.fairtrade.garland.hint" : "item.fairtrade.ornament.hint"));
			registry.accept(kind.item(), item);
			ornaments.put(kind, item);
			winterItems.add(item);
		}
	}

	/** Grey lines under the item's name that say what it is for. */
	private static Item.Properties hint(Item.Properties properties, String... keys) {
		return properties.component(DataComponents.LORE, new ItemLore(Stream.of(keys).<Component>map(key -> (key.equals(MODULES_HINT)
			// The key the player has for the modules screen, whichever it is.
			? Component.translatable(key, Component.keybind(MODULES_KEY)) : Component.translatable(key)).withStyle(HINT)).toList()));
	}

	/** The tablet's line that says which key opens its modules, and that key's name (client/blueprint/GhostKeys). */
	private static final String MODULES_HINT = "item.fairtrade.union_tablet.hint_modules";
	public static final String MODULES_KEY = "key.fairtrade.tablet_modules";

	private static final Style HINT = Style.EMPTY.withColor(ChatFormatting.GRAY).withItalic(false);

	/** The market map's shop icons (textures/map/decorations), by trade; other_trade for a trade of another mod. */
	public static final List<String> MAP_ICONS = List.of("armorer", "butcher", "cartographer", "cleric", "farmer", "fisherman", "fletcher",
		"leatherworker", "librarian", "mason", "shepherd", "toolsmith", "weaponsmith", "other_trade");
	private static final Map<String, MapDecorationType> mapIcons = new HashMap<>();

	public static void registerMapDecorations(BiConsumer<ResourceKey<MapDecorationType>, MapDecorationType> registry) {
		for (String trade : MAP_ICONS) {
			MapDecorationType type = VersionBridge.mapDecoration(FairTrade.id(trade));
			registry.accept(ResourceKey.create(Registries.MAP_DECORATION_TYPE, FairTrade.id("shop_" + trade)), type);
			mapIcons.put(trade, type);
		}
	}

	/** The market map's icon for a trade (a profession's id path), or null with the mod's content off. */
	public static @Nullable Holder<MapDecorationType> mapIcon(String trade) {
		MapDecorationType type = mapIcons.getOrDefault(trade, mapIcons.get("other_trade"));
		return type != null ? BuiltInRegistries.MAP_DECORATION_TYPE.wrapAsHolder(type) : null;
	}

	/** Registers the block entity types, after the blocks they belong to. */
	public static void registerBlockEntities(BiConsumer<ResourceKey<BlockEntityType<?>>, BlockEntityType<?>> registry) {
		if (showcase == null) {
			throw new IllegalStateException("block entities before blocks");
		}

		showcaseEntity = new BlockEntityType<>(ShowcaseBlockEntity::new, Set.of(showcase));
		registry.accept(SHOWCASE_ENTITY, showcaseEntity);
		if (stocking != null) {
			stockingEntity = new BlockEntityType<>(StockingBlockEntity::new, Set.of(stocking));
			registry.accept(STOCKING_ENTITY, stockingEntity);
		}

		if (singingFish != null) {
			singingFishEntity = new BlockEntityType<>(SingingFishBlockEntity::new, Set.of(singingFish));
			registry.accept(SINGING_FISH_ENTITY, singingFishEntity);
		}

		if (chessTable != null) {
			chessTableEntity = new BlockEntityType<>(com.vvvlg.fairtrade.fish.ChessTableBlockEntity::new, Set.of(chessTable));
			registry.accept(CHESS_TABLE_ENTITY, chessTableEntity);
		}
	}

	/** The singing fish's block entity type, or null with the mod's content off. */
	public static @Nullable BlockEntityType<SingingFishBlockEntity> singingFishEntity() {
		return singingFishEntity;
	}

	/** The singing fish block, or null with the mod's content off. */
	public static @Nullable Block singingFish() {
		return singingFish;
	}

	/** A wall band member of this kind as an item; EMPTY with the mod's content off. */
	public static ItemStack bandMember(com.vvvlg.fairtrade.fish.BandKind kind) {
		if (bandMemberItem == null) {
			return ItemStack.EMPTY;
		}

		ItemStack stack = new ItemStack(bandMemberItem);
		stack.set(DataComponents.BLOCK_STATE, new BlockItemStateProperties(Map.of(com.vvvlg.fairtrade.fish.BandMemberBlock.KIND.getName(), kind.getSerializedName())));
		return stack;
	}

	/** The chess table block, or null with the mod's content off. */
	public static @Nullable Block chessTable() {
		return chessTable;
	}

	/** The chess table's block entity type, or null with the mod's content off. */
	public static @Nullable BlockEntityType<com.vvvlg.fairtrade.fish.ChessTableBlockEntity> chessTableEntity() {
		return chessTableEntity;
	}

	/** The Stalefish block, or null with the mod's content off. */
	public static @Nullable Block stalefish() {
		return stalefish;
	}

	/** The wall band member block, or null with the mod's content off. */
	public static @Nullable Block bandMember() {
		return bandMember;
	}

	/** The sheet of music a deluxe singing fish learns a song from; null with the mod's content off. */
	public static @Nullable Item songSheet() {
		return songSheet;
	}

	/** A singing fish of this kind as an item; EMPTY with the mod's content off. */
	public static ItemStack singingFish(FishKind kind, boolean fancy) {
		if (singingFishItem == null) {
			return ItemStack.EMPTY;
		}

		ItemStack stack = new ItemStack(singingFishItem);
		stack.set(DataComponents.BLOCK_STATE, new BlockItemStateProperties(Map.of(SingingFishBlock.KIND.getName(), kind.getSerializedName(),
			SingingFishBlock.FANCY.getName(), String.valueOf(fancy || kind == FishKind.GOLDEN))));
		return stack;
	}

	/** The stocking's block entity type, or null with the mod's content off. */
	public static @Nullable BlockEntityType<StockingBlockEntity> stockingEntity() {
		return stockingEntity;
	}

	/** The showcase's block entity type, or null with the mod's content off. */
	public static @Nullable BlockEntityType<ShowcaseBlockEntity> showcaseEntity() {
		return showcaseEntity;
	}

	public static @Nullable Block showcase() {
		return showcase;
	}

	/**
	 * Registers the mod's own creative tab, made with the loader's builder (Fabric's pages it, NeoForge's places it):
	 * everything a player may use, then a showcase in each trade's look.
	 */
	public static void registerCreativeTab(CreativeModeTab.Builder builder, BiConsumer<ResourceKey<CreativeModeTab>, CreativeModeTab> registry) {
		registry.accept(TAB, builder
			.title(Component.translatable("itemGroup.fairtrade"))
			.icon(() -> ledger != null ? new ItemStack(ledger) : ItemStack.EMPTY)
			.displayItems((parameters, output) -> ownTab().forEach(output::accept))
			.build());
	}

	/** The mod's tab: the items, the blocks, and a showcase in each trade's look. */
	private static List<ItemStack> ownTab() {
		if (signItem == null || boardItem == null || calendarItem == null || showcaseItem == null || ledger == null || laborContract == null
			|| workSchedule == null || unionTablet == null) {
			return List.of();
		}

		List<ItemStack> stacks = new ArrayList<>();
		for (ItemLike item : List.of(ledger, unionTablet, laborContract, workSchedule, signItem, boardItem, calendarItem, showcaseItem)) {
			stacks.add(new ItemStack(item));
			if (item == unionTablet) {
				tabletModules.values().forEach(module -> stacks.add(new ItemStack(module)));
			}
		}

		winterItems.forEach(item -> stacks.add(new ItemStack(item)));
		// The plain (crafted) fish, then the fancy ones the master fishermen sell; no plain golden one.
		for (boolean fancy : new boolean[] {false, true}) {
			for (FishKind kind : FishKind.values()) {
				ItemStack fish = singingFish(kind, fancy);
				if (!fish.isEmpty() && (fancy || kind != FishKind.GOLDEN)) {
					stacks.add(fish);
				}
			}
		}

		if (stalefishItem != null) {
			stacks.add(new ItemStack(stalefishItem));
		}

		if (chessTableItem != null) {
			stacks.add(new ItemStack(chessTableItem));
		}

		for (com.vvvlg.fairtrade.fish.BandKind kind : com.vvvlg.fairtrade.fish.BandKind.values()) {
			ItemStack member = bandMember(kind);
			if (!member.isEmpty()) {
				stacks.add(member);
			}
		}

		for (ShowcaseTrade trade : ShowcaseTrade.values()) {
			if (trade != ShowcaseTrade.NONE) {
				stacks.add(showcase(trade));
			}
		}

		return stacks;
	}

	/** A showcase that is put up in a trade's look: it serves only a shop of that trade (see {@link Showcases}). */
	public static ItemStack showcase(ShowcaseTrade trade) {
		if (showcaseItem == null) {
			return ItemStack.EMPTY;
		}

		ItemStack stack = new ItemStack(showcaseItem);
		stack.set(DataComponents.BLOCK_STATE, new BlockItemStateProperties(Map.of(ShowcaseBlock.TRADE.getName(), trade.getSerializedName())));
		stack.set(DataComponents.ITEM_NAME, Component.translatable("block.fairtrade.showcase.trade",
			Component.translatable("entity.minecraft.villager." + trade.getSerializedName())));
		return stack;
	}

	/** What the mod adds to a vanilla creative tab. */
	public static List<ItemLike> creativeTab(ResourceKey<CreativeModeTab> tab) {
		if (signItem == null || boardItem == null || calendarItem == null || ledger == null || laborContract == null || workSchedule == null || unionTablet == null) {
			return List.of();
		}

		if (tab.equals(CreativeModeTabs.TOOLS_AND_UTILITIES)) {
			return List.of(ledger, laborContract, workSchedule, unionTablet);
		}

		if (tab.equals(CreativeModeTabs.FUNCTIONAL_BLOCKS)) {
			return showcaseItem != null ? List.of(signItem, boardItem, calendarItem, showcaseItem) : List.of(signItem, boardItem, calendarItem);
		}

		return tab.equals(CreativeModeTabs.REDSTONE_BLOCKS) ? List.of(signItem) : List.of();
	}

	public static boolean isRegistered() {
		return shopSign != null;
	}

	public static @Nullable Block shopSign() {
		return shopSign;
	}

	public static @Nullable Block marketBoard() {
		return marketBoard;
	}

	public static @Nullable Block calendar() {
		return calendar;
	}

	public static boolean isLedger(ItemStack stack) {
		return ledger != null && stack.is(ledger);
	}

	public static boolean isWorkSchedule(ItemStack stack) {
		return workSchedule != null && stack.is(workSchedule);
	}

	public static boolean isLaborContract(ItemStack stack) {
		return laborContract != null && stack.is(laborContract);
	}

	public static boolean isUnionTablet(ItemStack stack) {
		return unionTablet != null && stack.is(unionTablet);
	}

	/** The union tablet, or null with the mod's content off. */
	public static @Nullable Item unionTablet() {
		return unionTablet;
	}

	/** The tablet's module this is, or null. */
	public static @Nullable TabletModule tabletModule(ItemStack stack) {
		for (Map.Entry<TabletModule, Item> module : tabletModules.entrySet()) {
			if (stack.is(module.getValue())) {
				return module.getKey();
			}
		}

		return null;
	}

	/** The module as an item; EMPTY with the mod's content off. */
	public static ItemStack tabletModule(TabletModule module) {
		Item item = tabletModules.get(module);
		return item != null ? new ItemStack(item) : ItemStack.EMPTY;
	}

	/** The ornament as an item; air with the mod's content off. */
	public static Item ornament(Ornaments.Kind kind) {
		return ornaments.getOrDefault(kind, net.minecraft.world.item.Items.AIR);
	}

	/** The stocking block, or null with the mod's content off. */
	public static @Nullable Block stocking() {
		return stocking;
	}

	/** The firs, smallest first; empty with the mod's content off. */
	public static List<Block> firs() {
		return firs;
	}

	/** The placard, or null with the mod's content off. */
	public static @Nullable Item placard() {
		return placard;
	}
}
