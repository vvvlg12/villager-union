package com.vvvlg.fairtrade.ledger;

import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffers;

/**
 * A profession as the ledger book shows it: what the server's trade sets and shop rules say about it.
 *
 * @param id           the profession, e.g. minecraft:librarian
 * @param name         its name, e.g. "Librarian"
 * @param workstation  the block it works at, as an item
 * @param levels       what it may offer at each villager level
 * @param shop         what its shop needs
 */
public record ProfessionInfo(Identifier id, Component name, ItemStack workstation, List<LevelTrades> levels, ShopRequirements shop) {
	public static final StreamCodec<RegistryFriendlyByteBuf, ProfessionInfo> STREAM_CODEC = StreamCodec.composite(
		Identifier.STREAM_CODEC, ProfessionInfo::id,
		ComponentSerialization.STREAM_CODEC, ProfessionInfo::name,
		ItemStack.OPTIONAL_STREAM_CODEC, ProfessionInfo::workstation,
		LevelTrades.STREAM_CODEC.apply(ByteBufCodecs.list()), ProfessionInfo::levels,
		ShopRequirements.STREAM_CODEC, ProfessionInfo::shop,
		ProfessionInfo::new
	);

	/**
	 * The trades a villager of one level picks from.
	 *
	 * @param level   1 (novice) to 5 (master)
	 * @param picked  how many of them a villager gets, typically
	 * @param offers  every trade of the level, priced as vanilla prices them
	 */
	public record LevelTrades(int level, int picked, MerchantOffers offers) {
		public static final StreamCodec<RegistryFriendlyByteBuf, LevelTrades> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, LevelTrades::level,
			ByteBufCodecs.VAR_INT, LevelTrades::picked,
			MerchantOffers.STREAM_CODEC, LevelTrades::offers,
			LevelTrades::new
		);
	}

	/**
	 * The profession's shop rule.
	 *
	 * @param required  what any shop needs
	 * @param scored    what earns points towards a better tier
	 * @param tier2     points a shop (tier 2) needs
	 * @param tier3     points a store (tier 3) needs
	 */
	public record ShopRequirements(List<Component> required, List<Scored> scored, int tier2, int tier3) {
		public static final StreamCodec<RegistryFriendlyByteBuf, ShopRequirements> STREAM_CODEC = StreamCodec.composite(
			ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), ShopRequirements::required,
			Scored.STREAM_CODEC.apply(ByteBufCodecs.list()), ShopRequirements::scored,
			ByteBufCodecs.VAR_INT, ShopRequirements::tier2,
			ByteBufCodecs.VAR_INT, ShopRequirements::tier3,
			ShopRequirements::new
		);
	}

	/**
	 * @param requiredFor  the tier it is a must for, 0 if none
	 * @param fromTier     the lowest tier its points count for
	 * @param grantsTier   the tier it makes the shop when met, 0 if none
	 */
	public record Scored(Component label, int points, int requiredFor, int fromTier, int grantsTier) {
		public static final StreamCodec<RegistryFriendlyByteBuf, Scored> STREAM_CODEC = StreamCodec.composite(
			ComponentSerialization.STREAM_CODEC, Scored::label,
			ByteBufCodecs.VAR_INT, Scored::points,
			ByteBufCodecs.VAR_INT, Scored::requiredFor,
			ByteBufCodecs.VAR_INT, Scored::fromTier,
			ByteBufCodecs.VAR_INT, Scored::grantsTier,
			Scored::new
		);
	}
}
