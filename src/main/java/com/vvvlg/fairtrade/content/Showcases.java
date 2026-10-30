package com.vvvlg.fairtrade.content;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.trader.Workstations;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * What a showcase shows. Every shops.showcase_update_seconds it looks for the nearest workstation a villager has
 * claimed (shops.showcase_radius): it takes that trade's look, and shows the first goods that villager sells now (its
 * buying offers and the sold out ones left out), shops.showcase_items of them. Without a shop nearby it is a plain counter; with the
 * shopkeeper gone (farther than shops.showcase_keeper_radius) it keeps the look and shows nothing.
 */
public final class Showcases {
	private Showcases() {
	}

	static void tick(ServerLevel level, BlockPos pos, BlockState state, ShowcaseBlockEntity showcase) {
		FairTradeConfig config = ConfigManager.get();
		if ((level.getGameTime() + pos.asLong()) % (config.shops.showcaseUpdateSeconds * 20L) != 0) {
			return;
		}

		update(level, pos, state, showcase, config);
	}

	/** Works out the look and the goods now. */
	public static void update(ServerLevel level, BlockPos pos, BlockState state, ShowcaseBlockEntity showcase, FairTradeConfig config) {
		ShowcaseTrade trade = ShowcaseTrade.NONE;
		List<ItemStack> goods = List.of();
		if (config.enabled && config.shops.showcase) {
			PoiManager pois = level.getPoiManager();
			Optional<BlockPos> station = pois.findClosest(type -> Workstations.professionFor(type).isPresent(), pos, config.shops.showcaseRadius,
				PoiManager.Occupancy.IS_OCCUPIED);
			if (station.isPresent()) {
				Optional<Holder<VillagerProfession>> profession = pois.getType(station.get()).flatMap(Workstations::professionFor);
				trade = profession.flatMap(Holder::unwrapKey).map(key -> ShowcaseTrade.of(key.identifier().getPath())).orElse(ShowcaseTrade.NONE);
				goods = keeper(level, station.get(), config).map(villager -> goods(villager, config.shops.showcaseItems)).orElse(List.of());
			}
		}

		if (state.getValue(ShowcaseBlock.TRADE) != trade) {
			state = state.setValue(ShowcaseBlock.TRADE, trade);
			level.setBlock(pos, state, Block.UPDATE_ALL);
		}

		if (showcase.show(goods)) {
			showcase.setChanged();
			level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
		}
	}

	/** The villager working at the station, if it is near. */
	private static Optional<Villager> keeper(ServerLevel level, BlockPos station, FairTradeConfig config) {
		GlobalPos site = GlobalPos.of(level.dimension(), station);
		return level.getEntitiesOfClass(Villager.class, new AABB(station).inflate(config.shops.showcaseKeeperRadius),
			villager -> villager.isAlive() && villager.getBrain().getMemory(MemoryModuleType.JOB_SITE).filter(site::equals).isPresent()).stream().findFirst();
	}

	/** Whether the offer sells something now: not sold out, and not one where the villager buys (pays in emeralds). */
	public static boolean sells(MerchantOffer offer) {
		return !offer.isOutOfStock() && !offer.getResult().isEmpty() && !offer.getResult().is(Items.EMERALD);
	}

	/** The first goods the villager sells now (see {@link #sells}). */
	static List<ItemStack> goods(Villager villager, int count) {
		List<ItemStack> goods = new ArrayList<>(count);
		for (MerchantOffer offer : villager.getOffers()) {
			if (goods.size() >= Math.min(count, ShowcaseBlockEntity.SLOTS)) {
				break;
			}

			if (sells(offer)) {
				goods.add(offer.getResult().copyWithCount(1));
			}
		}

		return goods;
	}
}
