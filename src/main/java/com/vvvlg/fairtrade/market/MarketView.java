package com.vvvlg.fairtrade.market;

import com.vvvlg.fairtrade.core.MarketMath;

import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/**
 * The village's warehouse as the market board shows it.
 *
 * @param villagers  villagers counted at the bell today
 * @param goods      every good the village buys, today's needs first, then what runs out first
 */
public record MarketView(int villagers, List<Good> goods) {
	public static final StreamCodec<RegistryFriendlyByteBuf, MarketView> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, MarketView::villagers,
		Good.STREAM_CODEC.apply(ByteBufCodecs.list(VillageMarket.MAX_GOODS)), MarketView::goods,
		MarketView::new
	);

	/**
	 * @param item     the good
	 * @param days     whole days its stock lasts
	 * @param level    {@link MarketMath.Level} ordinal
	 * @param needed   the village needs it today
	 * @param percent  the change of the items the villagers ask for it: -20 is a fifth fewer
	 */
	public record Good(ItemStack item, int days, int level, boolean needed, int percent) {
		public static final StreamCodec<RegistryFriendlyByteBuf, Good> STREAM_CODEC = StreamCodec.composite(
			ItemStack.OPTIONAL_STREAM_CODEC, Good::item,
			ByteBufCodecs.VAR_INT, Good::days,
			ByteBufCodecs.VAR_INT, Good::level,
			ByteBufCodecs.BOOL, Good::needed,
			ByteBufCodecs.VAR_INT, Good::percent,
			Good::new
		);

		public MarketMath.Level marketLevel() {
			MarketMath.Level[] levels = MarketMath.Level.values();
			return this.level >= 0 && this.level < levels.length ? levels[this.level] : MarketMath.Level.NORMAL;
		}
	}

	public List<Good> needs() {
		return this.goods.stream().filter(Good::needed).toList();
	}
}
