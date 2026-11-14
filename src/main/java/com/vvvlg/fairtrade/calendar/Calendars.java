package com.vvvlg.fairtrade.calendar;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.CalendarBlock;
import com.vvvlg.fairtrade.core.DataFormat;
import com.vvvlg.fairtrade.core.VillageCalendar;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.market.Markets;
import com.vvvlg.fairtrade.network.CalendarMarkPayload;
import com.vvvlg.fairtrade.network.CalendarPayload;
import com.vvvlg.fairtrade.network.PlayerCooldown;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.List;
import java.util.TreeSet;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * The wall calendar: what it shows, and the marks players put on days. The marks belong to the nearest bell (within
 * the market board's bell radius), shared by every calendar of that village and every player there; without a bell
 * the calendar only shows the date. Old marks fall off by themselves.
 */
public final class Calendars {
	/** The days marked at a bell. */
	private static final Attachment<Marks> MARKS = Platform.INSTANCE.attachment(FairTrade.id("calendar_marks"), Marks.CODEC);
	/** A player this far from the calendar can't mark it (the client could send any position). */
	private static final double REACH = 8.0;
	/** Five clicks on days a second at most. */
	private static final PlayerCooldown MARKED = new PlayerCooldown(4L);
	/** Marks kept at most a bell, and how far back and ahead a mark may be. */
	private static final int MAX_MARKS = 64;
	private static final int KEEP_DAYS_BACK = 31;
	private static final int MARK_DAYS_AHEAD = 400;

	/** The days marked at a bell, oldest first. */
	public record Marks(List<Long> days) {
		public static final Codec<Marks> CODEC = RecordCodecBuilder.create(i -> i.group(
			DataFormat.field(),
			Codec.LONG.listOf().fieldOf("days").forGetter(Marks::days)
		).apply(i, (format, days) -> new Marks(days)));

		public Marks {
			days = List.copyOf(days);
		}
	}

	private Calendars() {
	}

	public static void init() {
	}

	/** Right-click on the calendar: its screen with the mod on the client, else the date over the hotbar. */
	public static void open(ServerPlayer player, BlockPos calendar) {
		FairTradeConfig config = ConfigManager.get();
		if (!config.enabled || !config.calendar.enabled) {
			return;
		}

		ServerLevel level = player.level();
		long today = VillageCalendar.day(level.getOverworldClockTime());
		if (!Platform.INSTANCE.canSend(player, CalendarPayload.TYPE)) {
			player.sendOverlayMessage(VillageNews.date(config.calendar.math().date(today)));
			return;
		}

		BlockPos bell = bell(level, calendar);
		VillageLaws laws = bell != null ? Laws.villageLaws(level, bell) : null;
		Platform.INSTANCE.send(player, new CalendarPayload(calendar, today, laws != null && laws.calendar(), bell != null,
			CalendarPayload.settings(config.calendar.math()), bell != null ? marks(level, bell, today) : List.of()));
		level.playSound(null, calendar, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.8F, 1.2F);
	}

	/** A click on a day: the mark goes on, or off if it was there; checked here, then the calendar shown again. */
	public static void mark(ServerPlayer player, CalendarMarkPayload payload) {
		if (MARKED.busy(player)) {
			return;
		}

		ServerLevel level = player.level();
		BlockPos calendar = payload.calendar();
		if (!ConfigManager.get().enabled || !ConfigManager.get().calendar.enabled
			|| player.distanceToSqr(Vec3.atCenterOf(calendar)) > REACH * REACH || !(level.getBlockState(calendar).getBlock() instanceof CalendarBlock)) {
			return;
		}

		BlockPos bell = bell(level, calendar);
		long today = VillageCalendar.day(level.getOverworldClockTime());
		if (bell == null || !(level.getBlockEntity(bell) instanceof BellBlockEntity entity)
			|| payload.day() < today - KEEP_DAYS_BACK || payload.day() > today + MARK_DAYS_AHEAD) {
			return;
		}

		TreeSet<Long> days = new TreeSet<>(marks(level, bell, today));
		if (!days.remove(payload.day())) {
			days.add(payload.day());
			while (days.size() > MAX_MARKS) {
				days.pollFirst();
			}
		}

		MARKS.set(entity, days.isEmpty() ? null : new Marks(List.copyOf(days)));
		entity.setChanged();
		FairTrade.debug("{} marked day {} on the calendar at {} (bell {})", player.getScoreboardName(), payload.day(), calendar, bell);
		open(player, calendar);
	}

	/** The marks at the bell, without those more than a month old. */
	private static List<Long> marks(ServerLevel level, BlockPos bell, long today) {
		Marks marks = level.getBlockEntity(bell) instanceof BellBlockEntity entity ? MARKS.get(entity) : null;
		return marks == null ? List.of() : marks.days().stream().filter(day -> day >= today - KEEP_DAYS_BACK).toList();
	}

	private static @Nullable BlockPos bell(ServerLevel level, BlockPos calendar) {
		return Markets.nearestBell(level, calendar, ConfigManager.get().marketBoard.bellRadius);
	}
}
