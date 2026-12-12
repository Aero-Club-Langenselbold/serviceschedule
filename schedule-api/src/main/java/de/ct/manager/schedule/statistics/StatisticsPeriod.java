package de.ct.manager.schedule.statistics;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.util.ClubClock;

/**
 * The period of an evaluation: calendar days {@code from} to {@code to}, both inclusive, in the club's time zone
 * ({@code schedule.calendar.timezone}). Without dates it is the current year.
 */
public record StatisticsPeriod(LocalDate from, LocalDate to, ZoneId zone) {

    /** Longer periods would only produce unreadable charts. */
    static final int MAX_YEARS = 10;

    public static StatisticsPeriod of(LocalDate from, LocalDate to, ClubClock clock) {
        // a missing bound is the start/end of the year of the other one (of the current year without dates)
        LocalDate anchor = from != null ? from : to;
        if (anchor == null) {
            anchor = clock.today();
        }
        LocalDate start = from != null ? from : anchor.withDayOfYear(1);
        LocalDate end = to != null ? to : anchor.withDayOfYear(anchor.lengthOfYear());
        if (end.isBefore(start)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "from must not be after to");
        }
        if (start.plusYears(MAX_YEARS).isBefore(end)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The period must not exceed " + MAX_YEARS + " years");
        }
        return new StatisticsPeriod(start, end, clock.zone());
    }

    /** First instant of the period. */
    public Instant start() {
        return from.atStartOfDay(zone).toInstant();
    }

    /** First instant after the period. */
    public Instant end() {
        return to.plusDays(1).atStartOfDay(zone).toInstant();
    }

    public boolean contains(LocalDate date) {
        return date != null && !date.isBefore(from) && !date.isAfter(to);
    }

    public boolean contains(Instant instant) {
        return instant != null && !instant.isBefore(start()) && instant.isBefore(end());
    }

    public boolean contains(LocalDateTime wallClock) {
        return wallClock != null && contains(wallClock.toLocalDate());
    }

    public LocalDate localDate(Instant instant) {
        return instant.atZone(zone).toLocalDate();
    }

    /** The month of an instant as {@code yyyy-MM}, the key of the monthly rows. */
    public String month(Instant instant) {
        return month(localDate(instant));
    }

    public static String month(LocalDate date) {
        return YearMonth.from(date).toString();
    }

    /** Every month touched by the period, oldest first, so charts show months without data as well. */
    public List<String> months() {
        List<String> months = new ArrayList<>();
        for (YearMonth month = YearMonth.from(from); !month.isAfter(YearMonth.from(to)); month = month.plusMonths(1)) {
            months.add(month.toString());
        }
        return months;
    }

    /** Days of {@code [start, end]} (inclusive dates) inside the period. */
    public long overlapDays(LocalDate start, LocalDate end) {
        LocalDate first = start.isBefore(from) ? from : start;
        LocalDate last = end.isAfter(to) ? to : end;
        return last.isBefore(first) ? 0 : countDaysBetween(first, last);
    }

    /** Inclusive number of days from {@code start} to {@code end}. */
    public static long countDaysBetween(LocalDate start, LocalDate end) {
        return ChronoUnit.DAYS.between(start, end) + 1;
    }
}
