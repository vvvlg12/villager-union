package com.vvvlg.fairtrade.trust;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.market.Markets;
import com.vvvlg.fairtrade.market.VillageMarket;
import com.vvvlg.fairtrade.text.ServerText;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;

/**
 * Gifts to the village's elder: a parcel of a good the village needs today, handed over for nothing (sneak and use the
 * elder with it in hand), goes to the village's warehouse and counts as a deed for the village. The elder takes a few
 * parcels a day from a player, and none once the player's deeds can't grow any more. An outcast gives a penance instead.
 */
public final class ElderGifts {
	/** For the slate: the village takes no gifts from this player (gifts, trust or the market off, or an outcast). */
	public static final int NOT_TAKEN = -1;
	/** For the slate: the player's deeds are as many as the village counts. */
	public static final int FULL = -2;

	private ElderGifts() {
	}

	public static boolean enabled() {
		FairTradeConfig config = ConfigManager.get();
		return config.gifts.enabled && VillageTrust.enabled() && config.enabled && config.market.enabled;
	}

	/** How many of this item make a parcel the village asks for today; 0 if it doesn't ask for it. */
	public static int parcel(ServerLevel level, BlockPos bell, ItemStack stack) {
		VillageMarket market = enabled() && !stack.isEmpty() ? Markets.at(level, bell) : null;
		if (market == null) {
			return 0;
		}

		Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
		VillageMarket.Good good = market.needs(id) ? market.goods().get(id) : null;
		// What a few trades take, and never more than a hand holds.
		return good == null ? 0 : (int) Math.clamp((long) good.unit() * ConfigManager.get().gifts.parcelTrades, 1L, Math.max(1, stack.getMaxStackSize()));
	}

	/** The parcels the village still takes from the player today, or {@link #NOT_TAKEN} or {@link #FULL}. */
	public static int left(ServerLevel level, BlockPos bell, ServerPlayer player) {
		if (!enabled() || Outcasts.outcast(level, bell, player)) {
			return NOT_TAKEN;
		}

		TrustMath.Village village = VillageTrust.memory(level, bell);
		if (village == null) {
			return NOT_TAKEN;
		}

		FairTradeConfig config = ConfigManager.get();
		String key = player.getUUID().toString();
		long today = Days.today(level);
		if (config.trust.math().faded(village.standing(key), today).deeds() >= config.trust.deedsCap) {
			return FULL;
		}

		return Math.max(0, config.gifts.parcelsPerDay - village.giftsOn(key, today));
	}

	/**
	 * The player offers the elder what they hold. A whole parcel of a needed good is taken, if the village still takes
	 * parcels from them today. True if the click was for the elder (taken or refused with a word why), false if the item
	 * is nothing the village asks for.
	 */
	public static boolean give(ServerPlayer player, ServerLevel level, Villager elder, BlockPos bell, ItemStack stack) {
		int parcel = parcel(level, bell, stack);
		if (parcel <= 0) {
			return false;
		}

		int left = left(level, bell, player);
		if (left == NOT_TAKEN) {
			return false;
		}

		elder.getLookControl().setLookAt(player);
		if (left == FULL || left == 0) {
			player.sendOverlayMessage(ServerText.tr(left == FULL ? "fairtrade.gift.full" : "fairtrade.gift.day_done").withStyle(ChatFormatting.GRAY));
			return true;
		}

		if (stack.getCount() < parcel) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.gift.too_few", parcel, stack.getHoverName()).withStyle(ChatFormatting.GRAY));
			return true;
		}

		TrustMath.Village village = VillageTrust.memory(level, bell);
		if (village == null) {
			return false;
		}

		Component name = stack.getHoverName();
		Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
		if (!player.getAbilities().instabuild) {
			stack.shrink(parcel);
		}

		Markets.deliver(level, bell, id, parcel);
		VillageTrust.keep(level, bell, village.withGift(player.getUUID().toString(), Days.today(level)));
		elder.makeSound(SoundEvents.VILLAGER_YES);
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, elder.getX(), elder.getEyeY() + 0.5, elder.getZ(), 6, 0.3, 0.2, 0.3, 0.0);
		// Said first: a step gained by this parcel says so over it.
		player.sendOverlayMessage(ServerText.tr("fairtrade.gift.taken", parcel, name).withStyle(ChatFormatting.GREEN));
		VillageTrust.deed(level, bell, player, ConfigManager.get().gifts.deedsPerParcel);
		FairTrade.debug("{} gave the elder at {} {} of {}", player.getScoreboardName(), bell, parcel, id);
		return true;
	}
}
