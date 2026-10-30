package com.vvvlg.fairtrade.market;

import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.shop.ShopRegistry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The market map: an empty map used on a market board becomes a map of the village round its bell with a flag on
 * every shop, a colour for each trade, and the legend in its tooltip. The flags are set when the map is made; a new
 * shop needs a new map.
 */
public final class MarketMap {
	/** A trade's flag, and the colour's name for the legend. */
	private record Flag(Holder<MapDecorationType> banner, String colour) {
	}

	private static final Map<String, Flag> FLAGS = Map.ofEntries(
		Map.entry("armorer", new Flag(MapDecorationTypes.GRAY_BANNER, "gray")),
		Map.entry("butcher", new Flag(MapDecorationTypes.RED_BANNER, "red")),
		Map.entry("cartographer", new Flag(MapDecorationTypes.WHITE_BANNER, "white")),
		Map.entry("cleric", new Flag(MapDecorationTypes.PURPLE_BANNER, "purple")),
		Map.entry("farmer", new Flag(MapDecorationTypes.YELLOW_BANNER, "yellow")),
		Map.entry("fisherman", new Flag(MapDecorationTypes.LIGHT_BLUE_BANNER, "light_blue")),
		Map.entry("fletcher", new Flag(MapDecorationTypes.LIME_BANNER, "lime")),
		Map.entry("leatherworker", new Flag(MapDecorationTypes.BROWN_BANNER, "brown")),
		Map.entry("librarian", new Flag(MapDecorationTypes.BLUE_BANNER, "blue")),
		Map.entry("mason", new Flag(MapDecorationTypes.CYAN_BANNER, "cyan")),
		Map.entry("shepherd", new Flag(MapDecorationTypes.PINK_BANNER, "pink")),
		Map.entry("toolsmith", new Flag(MapDecorationTypes.ORANGE_BANNER, "orange")),
		Map.entry("weaponsmith", new Flag(MapDecorationTypes.BLACK_BANNER, "black"))
	);
	/** A trade of another mod. */
	private static final Flag OTHER = new Flag(MapDecorationTypes.MAGENTA_BANNER, "magenta");

	private MarketMap() {
	}

	/** Makes the map for the player from the empty map in its hand; whether it did. */
	public static boolean make(ServerPlayer player, BlockPos board, InteractionHand hand, FairTradeConfig config) {
		if (!(player.level() instanceof ServerLevel level) || !config.marketBoard.map) {
			return false;
		}

		BlockPos bell = Markets.nearestBell(level, board, config.marketBoard.bellRadius);
		BlockPos center = bell != null ? bell : board;
		ItemStack map = MapItem.create(level, center.getX(), center.getZ(), (byte) config.marketBoard.mapScale, true, false);
		Map<Holder<VillagerProfession>, Integer> shops = new LinkedHashMap<>();
		int marked = 0;
		for (Villager villager : level.getEntitiesOfClass(Villager.class, new AABB(board).inflate(config.marketBoard.radius), MarketBoard::isTrader)) {
			Optional<GlobalPos> site = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE);
			if (site.isEmpty() || !site.get().dimension().equals(level.dimension())
				|| horizontalDistanceSqr(Vec3.atCenterOf(site.get().pos()), Vec3.atCenterOf(board)) > (double) config.marketBoard.radius * config.marketBoard.radius) {
				continue;
			}

			Holder<VillagerProfession> profession = villager.getVillagerData().profession();
			if (ShopRegistry.INSTANCE.get(level, site.get().pos(), profession, false).tier() < 1) {
				continue;
			}

			MapItemSavedData.addTargetDecoration(map, site.get().pos(), "fairtrade_shop_" + marked++, flag(profession).banner());
			shops.merge(profession, 1, Integer::sum);
		}

		List<Component> legend = new ArrayList<>();
		legend.add(Component.translatable(shops.isEmpty() ? "fairtrade.map.no_shops" : "fairtrade.map.legend").withStyle(ChatFormatting.GRAY));
		shops.forEach((profession, count) -> legend.add(Component.translatable("fairtrade.map.flag",
			Component.translatable("color.minecraft." + flag(profession).colour()), profession.value().name(), count).withStyle(ChatFormatting.GRAY)));
		map.set(DataComponents.LORE, new ItemLore(legend));
		map.set(DataComponents.ITEM_NAME, Component.translatable("fairtrade.map.name"));

		ItemStack empty = player.getItemInHand(hand);
		if (!player.getAbilities().instabuild) {
			empty.shrink(1);
		}

		if (empty.isEmpty()) {
			player.setItemInHand(hand, map);
		} else if (!player.getInventory().add(map) && !map.isEmpty()) {
			player.spawnAtLocation(level, map);
		}

		level.playSound(null, board, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.BLOCKS, 1.0F, 1.0F);
		return true;
	}

	private static Flag flag(Holder<VillagerProfession> profession) {
		return profession.unwrapKey().map(key -> FLAGS.getOrDefault(key.identifier().getPath(), OTHER)).orElse(OTHER);
	}

	private static double horizontalDistanceSqr(Vec3 a, Vec3 b) {
		double dx = a.x - b.x;
		double dz = a.z - b.z;
		return dx * dx + dz * dz;
	}
}
