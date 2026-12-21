package com.vvvlg.fairtrade.calendar;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.DataFormat;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.core.RankMath;
import com.vvvlg.fairtrade.core.VillageCalendar;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.holiday.Fair;
import com.vvvlg.fairtrade.holiday.TownFairs;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.union.RallyBehavior;
import com.vvvlg.fairtrade.village.Ranks;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * The morning of a market day or a day off at a bell that keeps the calendar: when the village's working hours begin,
 * the bell sounds (only its sound: a real ring would send the villagers hiding as from a raid) and players nearby read
 * over the hotbar what day it is. On a market day a wandering trader may come to the bell. Once a day a bell: the day
 * is kept on the bell, so a reload doesn't repeat it.
 */
public final class VillageDays {
	/** The last day the bell announced. */
	private static final Attachment<Announced> ANNOUNCED = Platform.INSTANCE.attachment(FairTrade.id("calendar_day"), Announced.CODEC);
	private static final int UPDATE_INTERVAL = 20;
	/** Players this close to the bell hear it and read the news. */
	private static final double NEWS_RADIUS = 48.0;
	/** The wandering trader comes this far from the bell, and stays one market day. */
	private static final int TRADER_RING = 5;
	private static final int TRADER_STAYS = (int) (LeisureMath.TICKS_PER_DAY / 2);

	public record Announced(long day) {
		public static final Codec<Announced> CODEC = RecordCodecBuilder.create(i -> i.group(
			DataFormat.field(),
			Codec.LONG.fieldOf("day").forGetter(Announced::day)
		).apply(i, (format, day) -> new Announced(day)));
	}

	private VillageDays() {
	}

	public static void init() {
	}

	/** Called every server tick of every villager; looks at its bell once a second. */
	public static void tick(Villager villager, ServerLevel level) {
		if ((villager.tickCount + villager.getId()) % UPDATE_INTERVAL != 0 || !Laws.appliesTo(villager)) {
			return;
		}

		BlockPos bell = Laws.bellOf(villager, level);
		if (bell == null || !(level.getBlockEntity(bell) instanceof BellBlockEntity entity)) {
			return;
		}

		VillageLaws laws = Laws.VILLAGE_LAWS.get(entity);
		VillageCalendar.DayType type = Laws.dayType(level, laws);
		if (laws == null || type == VillageCalendar.DayType.WORK && TownFairs.today(level, bell) == null
			|| laws.schedule().slotAt(level.getOverworldClockTime()) != WorkSchedule.Slot.WORK) {
			return;
		}

		long today = Days.today(level);
		Announced last = ANNOUNCED.get(entity);
		// Announced today already. Another day, also one before it (the time set back), is announced anew.
		if (last != null && last.day() == today) {
			return;
		}

		ANNOUNCED.set(entity, new Announced(today));
		entity.setChanged();
		announce(level, bell, type);
	}

	/** Whether a wandering trader comes this market day: more often, and now and then for sure, to a village whose rank gives it. */
	public static boolean traderComes(ServerLevel level, BlockPos bell, long day) {
		FairTradeConfig.Calendar config = ConfigManager.get().calendar;
		RankMath.Perks perks = Ranks.perks(level, bell);
		long market = config.math().marketNumber(day);
		return market > 0L && (perks.traderEvery() > 0 && market % perks.traderEvery() == 0L
			|| level.getRandom().nextDouble() < config.wanderingTraderChance * perks.traderChance());
	}

	private static void announce(ServerLevel level, BlockPos bell, VillageCalendar.DayType type) {
		boolean market = type == VillageCalendar.DayType.MARKET;
		level.playSound(null, bell, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2.0F, market ? 1.0F : 0.8F);
		Fair fair = TownFairs.today(level, bell);
		MutableComponent line = fair != null ? ServerText.tr("fairtrade.calendar.fair_morning", ServerText.tr(fair.name())).withStyle(ChatFormatting.GOLD)
			: ServerText.tr(market ? "fairtrade.calendar.market_morning" : "fairtrade.calendar.day_off_morning").withStyle(market ? ChatFormatting.GOLD : ChatFormatting.BLUE);
		Vec3 center = Vec3.atCenterOf(bell);
		for (ServerPlayer player : level.players()) {
			if (player.position().closerThan(center, NEWS_RADIUS)) {
				player.sendOverlayMessage(line);
			}
		}

		// The world's spawn_wandering_traders game rule holds for the market's trader too.
		if (market && level.getGameRules().get(GameRules.SPAWN_WANDERING_TRADERS) && traderComes(level, bell, Days.today(level))) {
			WanderingTrader trader = wanderingTrader(level, bell);
			FairTrade.debug("A market day at the bell at {}: {}", bell, trader != null ? "a wandering trader came" : "no wandering trader");
		}
	}

	/** A wandering trader at the market, for half a day; null if there was no room by the bell. */
	public static @Nullable WanderingTrader wanderingTrader(ServerLevel level, BlockPos bell) {
		WanderingTrader trader = EntityTypes.WANDERING_TRADER.create(level, EntitySpawnReason.EVENT);
		if (trader == null) {
			return null;
		}

		BlockPos place = RallyBehavior.placeNear(trader, bell, TRADER_RING, level.getRandom().nextDouble() * Math.PI * 2.0, 2);
		if (place.equals(bell)) {
			return null;
		}

		trader.snapTo(place.getX() + 0.5, place.getY(), place.getZ() + 0.5);
		trader.setDespawnDelay(TRADER_STAYS);
		trader.setWanderTarget(bell);
		level.addFreshEntity(trader);
		// A market's trader carries a sheet of music for the singing fish.
		com.vvvlg.fairtrade.fish.FishTrade.sheet(trader);
		return trader;
	}
}
