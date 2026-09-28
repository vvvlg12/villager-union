package com.vvvlg.fairtrade.market;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.core.DataFormat;

import java.util.List;
import java.util.Map;

import net.minecraft.resources.Identifier;

/**
 * A village's warehouse, stored on its bell (and saved with it): what players sold to the villagers that meet there,
 * less what the village has used since.
 *
 * @param day           the in-game day the stock was last brought up to
 * @param villagers     villagers that met at the bell when that day was counted; they set how fast goods are used
 * @param goods         stock of each good the villagers buy, by item id
 * @param needs         goods the village needs that day
 * @param emeraldsPaid  emeralds the villagers have paid for goods in all, for a village treasury later
 */
public record VillageMarket(long day, int villagers, Map<Identifier, Good> goods, List<Identifier> needs, long emeraldsPaid) {
	/** Goods kept at most, so a bell's data stays small; the villagers of one village buy far fewer. */
	public static final int MAX_GOODS = 64;

	public static final Codec<VillageMarket> CODEC = RecordCodecBuilder.create(i -> i.group(
		DataFormat.field(),
		Codec.LONG.fieldOf("day").forGetter(VillageMarket::day),
		Codec.INT.optionalFieldOf("villagers", 0).forGetter(VillageMarket::villagers),
		Codec.unboundedMap(Identifier.CODEC, Good.CODEC).optionalFieldOf("goods", Map.of()).forGetter(VillageMarket::goods),
		Identifier.CODEC.listOf().optionalFieldOf("needs", List.of()).forGetter(VillageMarket::needs),
		Codec.LONG.optionalFieldOf("emeralds_paid", 0L).forGetter(VillageMarket::emeraldsPaid)
	).apply(i, (format, day, villagers, goods, needs, emeraldsPaid) -> new VillageMarket(day, villagers, goods, needs, emeraldsPaid)));

	public VillageMarket {
		goods = Map.copyOf(goods);
		needs = List.copyOf(needs);
	}

	/**
	 * @param stock  items in the warehouse
	 * @param unit   items one trade takes at the base price, as last seen; sets how many the village uses a day
	 */
	public record Good(int stock, int unit) {
		public static final Codec<Good> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("stock").forGetter(Good::stock),
			Codec.INT.fieldOf("unit").forGetter(Good::unit)
		).apply(i, Good::new));
	}

	public boolean needs(Identifier item) {
		return this.needs.contains(item);
	}
}
