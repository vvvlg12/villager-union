package com.vvvlg.fairtrade.content;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.version.VersionBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceKey;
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
	public static final ResourceKey<Item> LABOR_CONTRACT_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("labor_contract"));
	public static final ResourceKey<Item> WORK_SCHEDULE_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("work_schedule"));
	/** The union tablet: a cartographer sells it; it shows what the village holds against the player. */
	public static final ResourceKey<Item> UNION_TABLET_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("union_tablet"));
	/** What rallying villagers hold up; not for players, so in no creative tab. */
	public static final ResourceKey<Item> PLACARD_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("placard"));
	/** The mod's own creative tab, besides what it adds to vanilla's. */
	public static final ResourceKey<CreativeModeTab> TAB = ResourceKey.create(Registries.CREATIVE_MODE_TAB, FairTrade.id("villager_union"));

	private static @Nullable Block shopSign;
	private static @Nullable Block marketBoard;
	private static @Nullable Block calendar;
	private static @Nullable Block showcase;
	private static @Nullable Item showcaseItem;
	private static @Nullable BlockEntityType<ShowcaseBlockEntity> showcaseEntity;
	private static @Nullable Item signItem;
	private static @Nullable Item boardItem;
	private static @Nullable Item calendarItem;
	private static @Nullable Item ledger;
	private static @Nullable Item laborContract;
	private static @Nullable Item workSchedule;
	private static @Nullable Item placard;
	private static @Nullable Item unionTablet;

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
		unionTablet = new Item(hint(new Item.Properties().setId(UNION_TABLET_ITEM).stacksTo(1), "item.fairtrade.union_tablet.hint"));
		registry.accept(SHOP_SIGN_ITEM, signItem);
		registry.accept(LEDGER_ITEM, ledger);
		registry.accept(MARKET_BOARD_ITEM, boardItem);
		registry.accept(CALENDAR_ITEM, calendarItem);
		registry.accept(SHOWCASE_ITEM, showcaseItem);
		registry.accept(LABOR_CONTRACT_ITEM, laborContract);
		registry.accept(WORK_SCHEDULE_ITEM, workSchedule);
		registry.accept(PLACARD_ITEM, placard);
		registry.accept(UNION_TABLET_ITEM, unionTablet);
	}

	/** A grey line under the item's name that says what it is for. */
	private static Item.Properties hint(Item.Properties properties, String key) {
		return properties.component(DataComponents.LORE, new ItemLore(List.of(Component.translatable(key).withStyle(HINT))));
	}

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

	/** The placard, or null with the mod's content off. */
	public static @Nullable Item placard() {
		return placard;
	}
}
