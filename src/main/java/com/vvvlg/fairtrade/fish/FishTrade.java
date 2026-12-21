package com.vvvlg.fairtrade.fish;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.FairTradeContent;

import java.util.Optional;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

/**
 * A master fisherman sells a singing fish: when a fisherman reaches the master's level, its new offers get one more,
 * a fish of a kind it caught (cod, salmon, tropical fish or pufferfish), now and then the golden one. One offer, once:
 * the game asks for new offers only as the villager rises a level.
 */
public final class FishTrade {
	private static final int MASTER = 5;
	/** How many it sells before it restocks, and the experience a sale gives it. */
	private static final int USES = 2;
	private static final int XP = 30;

	private FishTrade() {
	}

	/** A sheet of music for sale, of a song only sheets teach: from a master fisherman, or a wandering trader at a market. */
	public static void sheet(AbstractVillager merchant) {
		FairTradeConfig config = ConfigManager.get();
		if (!config.enabled || !config.fish.enabled || !config.fish.sheets) {
			return;
		}

		ItemStack sheet = SongSheet.random(merchant.getRandom(), config.fish.anthem);
		if (!sheet.isEmpty()) {
			merchant.getOffers().add(new MerchantOffer(new ItemCost(Items.EMERALD, config.fish.sheetPrice), Optional.empty(), sheet, USES, XP / 3, 0.05F));
		}
	}

	/** Right after the game gave the villager its offers for a new level. */
	public static void add(Villager villager) {
		FairTradeConfig config = ConfigManager.get();
		if (!config.enabled || !config.fish.enabled || !config.fish.fishermanSells || villager.getVillagerData().level() != MASTER
			|| !villager.getVillagerData().profession().is(VillagerProfession.FISHERMAN)) {
			return;
		}

		RandomSource random = villager.getRandom();
		FishKind kind = random.nextDouble() < config.fish.goldenChance ? FishKind.GOLDEN
			: new FishKind[] {FishKind.COD, FishKind.SALMON, FishKind.TROPICAL, FishKind.PUFFERFISH}[random.nextInt(4)];
		ItemStack fish = FairTradeContent.singingFish(kind, true);
		if (fish.isEmpty()) {
			return;
		}

		villager.getOffers().add(new MerchantOffer(new ItemCost(Items.EMERALD, config.fish.price), Optional.empty(), fish, USES, XP, 0.05F));
		sheet(villager);
	}
}
