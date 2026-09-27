package com.vvvlg.fairtrade.content;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.contract.ContractActions;
import com.vvvlg.fairtrade.laws.LawActions;
import com.vvvlg.fairtrade.market.MarketBoard;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import org.jspecify.annotations.Nullable;

/**
 * The mod's blocks and items. Only registered when register_content is on: registered content makes Fabric
 * refuse clients without the mod, so servers that want vanilla clients turn it off and keep the pricing core.
 */
public final class FairTradeContent {
	public static final ResourceKey<Block> SHOP_SIGN_BLOCK = ResourceKey.create(Registries.BLOCK, FairTrade.id("shop_sign"));
	public static final ResourceKey<Item> SHOP_SIGN_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("shop_sign"));
	public static final ResourceKey<Item> LEDGER_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("ledger"));
	public static final ResourceKey<Block> MARKET_BOARD_BLOCK = ResourceKey.create(Registries.BLOCK, FairTrade.id("market_board"));
	public static final ResourceKey<Item> MARKET_BOARD_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("market_board"));
	public static final ResourceKey<Item> LABOR_CONTRACT_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("labor_contract"));
	public static final ResourceKey<Item> WORK_SCHEDULE_ITEM = ResourceKey.create(Registries.ITEM, FairTrade.id("work_schedule"));

	private static @Nullable Block shopSign;
	private static @Nullable Block marketBoard;
	private static @Nullable Item ledger;
	private static @Nullable Item laborContract;
	private static @Nullable Item workSchedule;

	private FairTradeContent() {
	}

	public static void register() {
		Block sign = Registry.register(BuiltInRegistries.BLOCK, SHOP_SIGN_BLOCK, new ShopSignBlock(BlockBehaviour.Properties.of()
			.setId(SHOP_SIGN_BLOCK)
			.mapColor(MapColor.WOOD)
			.strength(1.0F)
			.sound(SoundType.WOOD)
			.noOcclusion()
			.ignitedByLava()));
		Item signItem = Registry.register(BuiltInRegistries.ITEM, SHOP_SIGN_ITEM,
			new BlockItem(sign, new Item.Properties().setId(SHOP_SIGN_ITEM).useBlockDescriptionPrefix()));
		Item ledgerItem = Registry.register(BuiltInRegistries.ITEM, LEDGER_ITEM,
			new Item(new Item.Properties().setId(LEDGER_ITEM).stacksTo(1)));
		Block board = Registry.register(BuiltInRegistries.BLOCK, MARKET_BOARD_BLOCK, new MarketBoardBlock(BlockBehaviour.Properties.of()
			.setId(MARKET_BOARD_BLOCK)
			.mapColor(MapColor.WOOD)
			.strength(2.0F)
			.sound(SoundType.WOOD)
			.noOcclusion()
			.ignitedByLava()));
		Item boardItem = Registry.register(BuiltInRegistries.ITEM, MARKET_BOARD_ITEM,
			new BlockItem(board, new Item.Properties().setId(MARKET_BOARD_ITEM).useBlockDescriptionPrefix()));
		Item contractItem = Registry.register(BuiltInRegistries.ITEM, LABOR_CONTRACT_ITEM,
			new Item(new Item.Properties().setId(LABOR_CONTRACT_ITEM).stacksTo(16)));
		Item scheduleItem = Registry.register(BuiltInRegistries.ITEM, WORK_SCHEDULE_ITEM,
			new Item(new Item.Properties().setId(WORK_SCHEDULE_ITEM).stacksTo(1)));
		shopSign = sign;
		marketBoard = board;
		ledger = ledgerItem;
		laborContract = contractItem;
		workSchedule = scheduleItem;

		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> {
			output.accept(ledgerItem);
			output.accept(contractItem);
			output.accept(scheduleItem);
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(output -> {
			output.accept(signItem);
			output.accept(boardItem);
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.REDSTONE_BLOCKS).register(output -> output.accept(signItem));

		LedgerActions.register();
		ContractActions.register();
		LawActions.registerItem();
		MarketBoard.register();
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

	public static boolean isLedger(ItemStack stack) {
		return ledger != null && stack.is(ledger);
	}

	public static boolean isWorkSchedule(ItemStack stack) {
		return workSchedule != null && stack.is(workSchedule);
	}

	public static boolean isLaborContract(ItemStack stack) {
		return laborContract != null && stack.is(laborContract);
	}
}
