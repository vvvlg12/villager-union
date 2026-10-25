package com.vvvlg.fairtrade.calendar;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.core.VillageCalendar;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

import org.jspecify.annotations.Nullable;

/**
 * The village calendar's news for the market board, one line: today's market or day off, else tomorrow's, else a
 * night shift under the laws. Nothing for a bell without laws or without the calendar.
 */
public final class VillageNews {
	/** Weekdays and months the language files name; the rest are numbered. */
	private static final int NAMED_WEEKDAYS = 7;
	private static final int NAMED_MONTHS = 12;

	private VillageNews() {
	}

	/**
	 * What the ledger's village page says about the calendar: today's date always; at a bell that keeps the calendar
	 * the kind of day; and the news, if any.
	 */
	public static List<Component> ledger(ServerLevel level, @Nullable BlockPos bell) {
		List<Component> lines = new ArrayList<>();
		if (!ConfigManager.get().calendar.enabled) {
			return lines;
		}

		long today = VillageCalendar.day(level.getOverworldClockTime());
		lines.add(date(ConfigManager.get().calendar.math().date(today)));
		VillageLaws laws = bell != null ? Laws.villageLaws(level, bell) : null;
		if (laws != null && laws.calendar()) {
			lines.add(ServerText.tr("fairtrade.calendar.today", ServerText.tr("fairtrade.calendar.day_type." + Laws.dayType(level, laws).key())));
		}

		Component news = line(level, bell);
		if (news != null) {
			lines.add(news);
		}

		return lines;
	}

	/** "Farmer's Day, January 1, year 1": the names from the language files, numbered past the ones they have. */
	public static Component date(VillageCalendar.Date date) {
		Component weekday = date.weekday() <= NAMED_WEEKDAYS ? ServerText.tr("fairtrade.calendar.weekday." + date.weekday())
			: ServerText.tr("fairtrade.calendar.weekday.other", date.weekday());
		Component month = date.month() <= NAMED_MONTHS ? ServerText.tr("fairtrade.calendar.month." + date.month())
			: ServerText.tr("fairtrade.calendar.month.other", date.month());
		return ServerText.tr("fairtrade.calendar.date", weekday, month, date.dayOfMonth(), date.year());
	}

	public static @Nullable Component line(ServerLevel level, @Nullable BlockPos bell) {
		VillageLaws laws = bell != null ? Laws.villageLaws(level, bell) : null;
		if (laws == null || !ConfigManager.get().calendar.enabled) {
			return null;
		}

		if (laws.calendar()) {
			long today = VillageCalendar.day(level.getOverworldClockTime());
			VillageCalendar calendar = ConfigManager.get().calendar.math();
			VillageCalendar.DayType now = calendar.type(today);
			if (now != VillageCalendar.DayType.WORK) {
				return ServerText.tr("fairtrade.calendar.news.today_" + now.key());
			}

			VillageCalendar.DayType tomorrow = calendar.type(today + 1);
			if (tomorrow != VillageCalendar.DayType.WORK) {
				return ServerText.tr("fairtrade.calendar.news.tomorrow_" + tomorrow.key());
			}
		}

		if (laws.schedule().worksAtNight()) {
			return ServerText.tr("fairtrade.calendar.news.night_shift", String.format(Locale.ROOT, "%02d:00", laws.schedule().workEnd()));
		}

		return null;
	}
}
