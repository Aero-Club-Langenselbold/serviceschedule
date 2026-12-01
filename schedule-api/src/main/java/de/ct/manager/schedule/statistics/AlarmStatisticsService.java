package de.ct.manager.schedule.statistics;

import static de.ct.manager.schedule.statistics.StatisticsSupport.add;
import static de.ct.manager.schedule.statistics.StatisticsSupport.monthBuckets;
import static de.ct.manager.schedule.statistics.StatisticsSupport.monthRows;
import static de.ct.manager.schedule.statistics.StatisticsSupport.zeros;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.ct.manager.schedule.alarm.Alarm;
import de.ct.manager.schedule.alarm.AlarmService;
import de.ct.manager.schedule.alarm.AlarmStatus;
import de.ct.manager.schedule.statistics.StatisticsDtos.AlarmKeyRow;
import de.ct.manager.schedule.statistics.StatisticsDtos.AlarmStatistics;
import jakarta.persistence.EntityManager;

/**
 * Evaluations of the alarm system. The log holds two kinds of events: key events (RFID key held to the reader, with its
 * {@link AlarmStatus}) and device states (armed, disarmed, alarm, sabotage, fault, zones). Armings, alarms … count the
 * changes of the device state, so a state reported again is not counted twice. Times are stored in UTC and evaluated in
 * the club's time zone.
 */
@Service
@Transactional(readOnly = true)
public class AlarmStatisticsService {

    static final String ARMED = "ARMED";
    static final String DISARMED = "DISARMED";
    static final String ALARM = "ALARM";
    static final String KEY = "KEY";
    static final int ZONES = 8;

    private final EntityManager entityManager;

    public AlarmStatisticsService(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /** Device states carry neither key, raw data nor internal time. */
    static boolean isDeviceState(Alarm event) {
        return event.getRfidId() == null && event.getRawData() == null && event.getInternalTime() == null;
    }

    public AlarmStatistics alarm(StatisticsPeriod period) {
        LocalDateTime start = LocalDateTime.ofInstant(period.start(), ZoneOffset.UTC);
        LocalDateTime end = LocalDateTime.ofInstant(period.end(), ZoneOffset.UTC);
        List<Alarm> events = entityManager.createQuery(
                "SELECT a FROM Alarm a WHERE a.timestamp >= :start AND a.timestamp < :end ORDER BY a.timestamp, a.systemTimestamp", Alarm.class)
                .setParameter("start", start).setParameter("end", end).getResultList();
        // the device state before the period, so a state reported again at its start is no change
        Alarm before = entityManager.createQuery(
                "SELECT a FROM Alarm a WHERE a.timestamp < :start AND a.rfidId IS NULL AND a.rawData IS NULL AND a.internalTime IS NULL "
                        + "ORDER BY a.timestamp DESC, a.systemTimestamp DESC", Alarm.class)
                .setParameter("start", start).setMaxResults(1).getResultStream().findFirst().orElse(null);

        Map<String, Map<String, Long>> months = monthBuckets(period, List.of(ARMED, DISARMED, ALARM, KEY));
        long[][] activity = new long[7][24];
        Map<String, Long> byStatus = zeros(StatisticsSupport.names(AlarmStatus.values()));
        Map<String, Map<String, Long>> byKey = new LinkedHashMap<>();
        Map<String, LocalDateTime> lastUsed = new HashMap<>();
        Map<String, Long> zoneAlarms = new LinkedHashMap<>();
        for (int zone = 1; zone <= ZONES; zone++) {
            zoneAlarms.put("zone" + zone, 0L);
        }
        long keyEvents = 0;
        long armings = 0;
        long disarmings = 0;
        long alarms = 0;
        long sabotages = 0;
        long faults = 0;
        double armedMillis = 0;
        Instant armedSince = before != null && before.isArmed() ? period.start() : null;
        Alarm previous = before;

        for (Alarm event : events) {
            Instant at = event.getTimestamp().toInstant(ZoneOffset.UTC);
            ZonedDateTime local = at.atZone(period.zone());
            Map<String, Long> month = months.get(StatisticsPeriod.month(local.toLocalDate()));
            if (!isDeviceState(event)) {
                keyEvents++;
                add(month, KEY, 1);
                activity[local.getDayOfWeek().getValue() - 1][local.getHour()]++;
                if (event.getStatus() != null) {
                    add(byStatus, event.getStatus().name(), 1);
                }
                if (event.getRfidId() != null) {
                    add(byKey.computeIfAbsent(event.getRfidId(), key -> zeros(byStatus.keySet())),
                            event.getStatus() != null ? event.getStatus().name() : AlarmStatus.NOT_IMPLEMENTED.name(), 1);
                    lastUsed.merge(event.getRfidId(), local.toLocalDateTime(), (old, now) -> now.isAfter(old) ? now : old);
                }
                continue;
            }
            if (rose(previous, event, Alarm::isArmed)) {
                armings++;
                add(month, ARMED, 1);
                activity[local.getDayOfWeek().getValue() - 1][local.getHour()]++;
            }
            if (rose(previous, event, Alarm::isDisarmed)) {
                disarmings++;
                add(month, DISARMED, 1);
                activity[local.getDayOfWeek().getValue() - 1][local.getHour()]++;
            }
            if (rose(previous, event, Alarm::isAlarm)) {
                alarms++;
                add(month, ALARM, 1);
            }
            sabotages += rose(previous, event, Alarm::isSabotage) ? 1 : 0;
            faults += rose(previous, event, Alarm::isFault) ? 1 : 0;
            for (int zone = 1; zone <= ZONES; zone++) {
                int index = zone;
                if (rose(previous, event, state -> zone(state, index))) {
                    add(zoneAlarms, "zone" + zone, 1);
                }
            }
            if (event.isArmed() && armedSince == null) {
                armedSince = at;
            } else if (!event.isArmed() && armedSince != null) {
                armedMillis += at.toEpochMilli() - armedSince.toEpochMilli();
                armedSince = null;
            }
            previous = event;
        }
        if (armedSince != null) {
            Instant until = Instant.now().isBefore(period.end()) ? Instant.now() : period.end();
            armedMillis += Math.max(0, until.toEpochMilli() - armedSince.toEpochMilli());
        }

        List<AlarmKeyRow> keys = byKey.entrySet().stream()
                .map(entry -> new AlarmKeyRow(AlarmService.anonymizeRfid(entry.getKey()), entry.getValue().values().stream().mapToLong(Long::longValue).sum(),
                        entry.getValue(), lastUsed.get(entry.getKey())))
                .sorted(Comparator.comparingLong(AlarmKeyRow::total).reversed().thenComparing(AlarmKeyRow::key))
                .toList();

        return new AlarmStatistics(period.from(), period.to(), keyEvents, byStatus, armings, disarmings, alarms, sabotages, faults,
                StatisticsSupport.round(armedMillis / 3_600_000), zoneAlarms, monthRows(months), activity, keys);
    }

    /** The flag is set now and was not before (or nothing was known before). */
    private static boolean rose(Alarm previous, Alarm current, Predicate<Alarm> flag) {
        return flag.test(current) && (previous == null || !flag.test(previous));
    }

    private static boolean zone(Alarm state, int zone) {
        return switch (zone) {
            case 1 -> state.isZone1();
            case 2 -> state.isZone2();
            case 3 -> state.isZone3();
            case 4 -> state.isZone4();
            case 5 -> state.isZone5();
            case 6 -> state.isZone6();
            case 7 -> state.isZone7();
            default -> state.isZone8();
        };
    }
}
