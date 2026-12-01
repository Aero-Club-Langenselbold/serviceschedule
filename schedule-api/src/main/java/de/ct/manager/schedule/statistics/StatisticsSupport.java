package de.ct.manager.schedule.statistics;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.statistics.StatisticsDtos.MonthRow;
import de.ct.manager.schedule.statistics.StatisticsDtos.PersonCount;
import de.ct.manager.schedule.user.User;

/** Small helpers shared by the evaluations. */
final class StatisticsSupport {

    private StatisticsSupport() {
    }

    /** Average rounded to one decimal, null without values. */
    static Double average(Collection<? extends Number> values) {
        return values.isEmpty() ? null : round(values.stream().mapToDouble(Number::doubleValue).average().orElse(0));
    }

    static Double round(double value) {
        return Math.round(value * 10) / 10.0;
    }

    /** Hours between two instants, with fractions. */
    static double hours(Instant start, Instant end) {
        return Duration.between(start, end).toMinutes() / 60.0;
    }

    /** A map with every key set to 0, in the order given. */
    static Map<String, Long> zeros(Collection<String> keys) {
        Map<String, Long> map = new LinkedHashMap<>();
        keys.forEach(key -> map.put(key, 0L));
        return map;
    }

    static <E extends Enum<E>> List<String> names(E[] values) {
        return java.util.Arrays.stream(values).map(Enum::name).toList();
    }

    static void add(Map<String, Long> map, String key, long amount) {
        map.merge(key, amount, Long::sum);
    }

    /** Empty month rows for every month of the period, filled by the evaluations. */
    static Map<String, Map<String, Long>> monthBuckets(StatisticsPeriod period, Collection<String> keys) {
        Map<String, Map<String, Long>> months = new LinkedHashMap<>();
        period.months().forEach(month -> months.put(month, zeros(keys)));
        return months;
    }

    static List<MonthRow> monthRows(Map<String, Map<String, Long>> buckets) {
        return buckets.entrySet().stream().map(entry -> new MonthRow(entry.getKey(), entry.getValue())).toList();
    }

    /**
     * Counts per user, highest first, then by name; users that are gone (null) are left out. Users are told apart by id
     * (the entity's equals/hashCode cover all of its fields).
     */
    static <T> List<PersonCount> personCounts(Collection<T> items, Function<T, User> user, MaintenanceAccess access) {
        PersonTally tally = new PersonTally();
        items.stream().map(user).forEach(person -> tally.add(person, 1));
        return tally.counts(access);
    }

    /** Sums per user, keyed by user id. */
    static final class PersonTally {
        private final Map<String, User> users = new LinkedHashMap<>();
        private final Map<String, Long> counts = new LinkedHashMap<>();

        void add(User user, long amount) {
            if (user != null) {
                users.putIfAbsent(user.getId(), user);
                counts.merge(user.getId(), amount, Long::sum);
            }
        }

        List<PersonCount> counts(MaintenanceAccess access) {
            MaintenanceAccess.Names names = access.names(users.values());
            return counts.entrySet().stream()
                    .map(entry -> new PersonCount(names.of(users.get(entry.getKey())), entry.getValue()))
                    .sorted(Comparator.comparingLong(PersonCount::count).reversed()
                            .thenComparing(count -> count.person().name(), Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                    .toList();
        }
    }
}
