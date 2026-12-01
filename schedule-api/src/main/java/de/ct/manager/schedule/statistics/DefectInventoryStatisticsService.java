package de.ct.manager.schedule.statistics;

import static de.ct.manager.schedule.statistics.OperationsStatisticsService.label;
import static de.ct.manager.schedule.statistics.StatisticsSupport.add;
import static de.ct.manager.schedule.statistics.StatisticsSupport.average;
import static de.ct.manager.schedule.statistics.StatisticsSupport.hours;
import static de.ct.manager.schedule.statistics.StatisticsSupport.monthBuckets;
import static de.ct.manager.schedule.statistics.StatisticsSupport.monthRows;
import static de.ct.manager.schedule.statistics.StatisticsSupport.zeros;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.ct.manager.schedule.maintenance.DefectPriority;
import de.ct.manager.schedule.maintenance.DefectStatus;
import de.ct.manager.schedule.maintenance.InventoryCounting;
import de.ct.manager.schedule.maintenance.InventoryHistoryAction;
import de.ct.manager.schedule.maintenance.InventoryStockStatus;
import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.maintenance.MaintenanceAircraft;
import de.ct.manager.schedule.maintenance.MaintenanceDefect;
import de.ct.manager.schedule.maintenance.MaintenanceInventoryHistory;
import de.ct.manager.schedule.maintenance.MaintenanceInventoryItem;
import de.ct.manager.schedule.statistics.StatisticsDtos.DefectAircraftRow;
import de.ct.manager.schedule.statistics.StatisticsDtos.DefectStatistics;
import de.ct.manager.schedule.statistics.StatisticsDtos.InventoryConsumptionRow;
import de.ct.manager.schedule.statistics.StatisticsDtos.InventoryShortageRow;
import de.ct.manager.schedule.statistics.StatisticsDtos.InventoryStatistics;
import de.ct.manager.schedule.statistics.StatisticsDtos.OpenDefectRow;
import jakarta.persistence.EntityManager;

/** Evaluations of the defect book and the inventory, shared by maintenance and operations administrators. */
@Service
@Transactional(readOnly = true)
public class DefectInventoryStatisticsService {

    static final String REPORTED = "REPORTED";
    static final String RESOLVED = "RESOLVED";
    static final String COUNTED = "COUNTED";
    static final String CONSUMED = "CONSUMED";
    static final List<String> OPEN_AGES = List.of("UNDER_7", "UNDER_30", "UNDER_90", "OVER_90");
    private static final int OLDEST_OPEN = 5;

    private final EntityManager entityManager;
    private final MaintenanceAccess access;

    public DefectInventoryStatisticsService(EntityManager entityManager, MaintenanceAccess access) {
        this.entityManager = entityManager;
        this.access = access;
    }

    // --- defects

    /**
     * Reported: reported in the period. Resolved: reported done in the period and still done; the resolution time runs from
     * the report to done, the sign-off time from the report to the sign-off. Open defects are counted as they are now.
     */
    public DefectStatistics defects(StatisticsPeriod period) {
        List<MaintenanceDefect> defects = entityManager.createQuery(
                "SELECT d FROM MaintenanceDefect d JOIN FETCH d.aircraft LEFT JOIN FETCH d.reportedBy LEFT JOIN FETCH d.doneBy", MaintenanceDefect.class)
                .getResultList();
        Instant now = Instant.now();

        List<MaintenanceDefect> reported = defects.stream().filter(defect -> period.contains(defect.getReportedAt())).toList();
        List<MaintenanceDefect> resolved = defects.stream()
                .filter(defect -> defect.getStatus() == DefectStatus.DONE && period.contains(defect.getDoneAt())).toList();
        long rejected = defects.stream().filter(defect -> defect.getStatus() == DefectStatus.REJECTED && period.contains(defect.getDoneAt())).count();
        List<MaintenanceDefect> signed = defects.stream().filter(defect -> period.contains(defect.getSignedAt())).toList();
        List<MaintenanceDefect> open = defects.stream().filter(defect -> !defect.getStatus().isClosed()).toList();

        Map<String, Long> byPriority = zeros(StatisticsSupport.names(DefectPriority.values()));
        reported.forEach(defect -> add(byPriority, defect.getPriority().name(), 1));
        Map<String, Double> hoursByPriority = new LinkedHashMap<>();
        for (DefectPriority priority : DefectPriority.values()) {
            hoursByPriority.put(priority.name(), average(resolved.stream().filter(defect -> defect.getPriority() == priority).map(DefectInventoryStatisticsService::resolutionHours).toList()));
        }

        Map<String, MaintenanceAircraft> aircraft = new HashMap<>();
        reported.forEach(defect -> aircraft.putIfAbsent(defect.getAircraft().getId(), defect.getAircraft()));
        resolved.forEach(defect -> aircraft.putIfAbsent(defect.getAircraft().getId(), defect.getAircraft()));
        open.forEach(defect -> aircraft.putIfAbsent(defect.getAircraft().getId(), defect.getAircraft()));
        List<DefectAircraftRow> aircraftRows = aircraft.values().stream()
                .map(plane -> {
                    List<MaintenanceDefect> ownResolved = resolved.stream().filter(defect -> isOf(defect, plane)).toList();
                    return new DefectAircraftRow(plane.getId(), label(plane), reported.stream().filter(defect -> isOf(defect, plane)).count(),
                            ownResolved.size(), open.stream().filter(defect -> isOf(defect, plane)).count(),
                            average(ownResolved.stream().map(DefectInventoryStatisticsService::resolutionHours).toList()));
                })
                .sorted(Comparator.comparing(DefectAircraftRow::label, String.CASE_INSENSITIVE_ORDER))
                .toList();

        Map<String, Map<String, Long>> months = monthBuckets(period, List.of(REPORTED, RESOLVED));
        reported.forEach(defect -> add(months.get(period.month(defect.getReportedAt())), REPORTED, 1));
        resolved.forEach(defect -> add(months.get(period.month(defect.getDoneAt())), RESOLVED, 1));

        Map<String, Long> openAges = zeros(OPEN_AGES);
        open.forEach(defect -> add(openAges, ageBucket(Duration.between(defect.getReportedAt(), now).toDays()), 1));
        List<OpenDefectRow> oldestOpen = open.stream()
                .sorted(Comparator.comparing(MaintenanceDefect::getReportedAt))
                .limit(OLDEST_OPEN)
                .map(defect -> new OpenDefectRow(defect.getId(), defect.getAircraft().getId(), label(defect.getAircraft()), defect.getTitle(),
                        defect.getPriority().name(), defect.getStatus().name(), defect.getReportedAt(),
                        Duration.between(defect.getReportedAt(), now).toDays()))
                .toList();

        return new DefectStatistics(period.from(), period.to(), reported.size(), resolved.size(), rejected, signed.size(), open.size(),
                average(resolved.stream().map(DefectInventoryStatisticsService::resolutionHours).toList()),
                average(signed.stream().filter(defect -> defect.getStatus() == DefectStatus.DONE)
                        .map(defect -> hours(defect.getReportedAt(), defect.getSignedAt())).toList()),
                byPriority, hoursByPriority, aircraftRows, monthRows(months), openAges, oldestOpen,
                StatisticsSupport.personCounts(reported, MaintenanceDefect::getReportedBy, access),
                StatisticsSupport.personCounts(resolved, MaintenanceDefect::getDoneBy, access));
    }

    private static double resolutionHours(MaintenanceDefect defect) {
        return hours(defect.getReportedAt(), defect.getDoneAt());
    }

    private static boolean isOf(MaintenanceDefect defect, MaintenanceAircraft aircraft) {
        return defect.getAircraft().getId().equals(aircraft.getId());
    }

    static String ageBucket(long days) {
        if (days < 7) {
            return OPEN_AGES.get(0);
        }
        if (days < 30) {
            return OPEN_AGES.get(1);
        }
        return days < 90 ? OPEN_AGES.get(2) : OPEN_AGES.get(3);
    }

    // --- inventory

    /**
     * The stock as it is now (status, shortages) and what happened in the period: units consumed and restocked per counted
     * item (from the differences between successive history entries, which store the stock after the action), and who counted.
     */
    public InventoryStatistics inventory(StatisticsPeriod period) {
        List<MaintenanceInventoryItem> items = entityManager.createQuery("SELECT i FROM MaintenanceInventoryItem i", MaintenanceInventoryItem.class)
                .getResultList();
        List<MaintenanceInventoryHistory> history = entityManager.createQuery(
                "SELECT h FROM MaintenanceInventoryHistory h JOIN FETCH h.item LEFT JOIN FETCH h.actor WHERE h.createdAt < :end "
                        + "ORDER BY h.createdAt, h.id", MaintenanceInventoryHistory.class)
                .setParameter("end", period.end()).getResultList();

        Map<String, Long> byStatus = zeros(StatisticsSupport.names(InventoryStockStatus.values()));
        items.forEach(item -> add(byStatus, item.getStatus().name(), 1));
        List<InventoryShortageRow> shortages = items.stream()
                .filter(item -> item.getStatus() != InventoryStockStatus.OK)
                .sorted(Comparator.comparing((MaintenanceInventoryItem item) -> item.getStatus() == InventoryStockStatus.EMPTY ? 0 : 1)
                        .thenComparing(MaintenanceInventoryItem::getName, String.CASE_INSENSITIVE_ORDER))
                .map(item -> new InventoryShortageRow(item.getId(), item.getName(), item.getKind().name(), item.getCounting().name(), item.getQuantity(),
                        item.getMinQuantity(), item.getUnit(), item.getStatus().name()))
                .toList();

        Map<String, Map<String, Long>> months = monthBuckets(period, List.of(COUNTED, CONSUMED));
        Consumption consumption = new Consumption(period, months);
        List<MaintenanceInventoryHistory> counts = new ArrayList<>();
        for (MaintenanceInventoryHistory entry : history) {
            if (period.contains(entry.getCreatedAt()) && entry.getAction() == InventoryHistoryAction.COUNTED) {
                counts.add(entry);
                add(months.get(period.month(entry.getCreatedAt())), COUNTED, 1);
            }
            consumption.add(entry);
        }

        return new InventoryStatistics(period.from(), period.to(), items.size(), byStatus, shortages, consumption.rows(),
                StatisticsSupport.personCounts(counts, MaintenanceInventoryHistory::getActor, access), monthRows(months));
    }

    /** Units consumed and restocked per counted item, from the stock after each action (history in order of time). */
    private static final class Consumption {
        private final StatisticsPeriod period;
        private final Map<String, Map<String, Long>> months;
        private final Map<String, Integer> lastQuantity = new HashMap<>();
        private final Map<String, long[]> perItem = new LinkedHashMap<>(); // consumed, consumed by the logbook, restocked
        private final Map<String, MaintenanceInventoryItem> items = new HashMap<>();

        Consumption(StatisticsPeriod period, Map<String, Map<String, Long>> months) {
            this.period = period;
            this.months = months;
        }

        void add(MaintenanceInventoryHistory entry) {
            MaintenanceInventoryItem item = entry.getItem();
            if (entry.getQuantity() == null || item.getCounting() != InventoryCounting.COUNT) {
                return;
            }
            Integer previous = lastQuantity.put(item.getId(), entry.getQuantity());
            long difference = previous == null ? 0 : (long) entry.getQuantity() - previous;
            if (difference != 0 && period.contains(entry.getCreatedAt()) && entry.getAction() != InventoryHistoryAction.CREATED) {
                items.putIfAbsent(item.getId(), item);
                book(entry, perItem.computeIfAbsent(item.getId(), id -> new long[3]), difference);
            }
        }

        private void book(MaintenanceInventoryHistory entry, long[] sums, long difference) {
            Map<String, Long> month = months.get(period.month(entry.getCreatedAt()));
            if (difference < 0) {
                sums[0] -= difference;
                StatisticsSupport.add(month, CONSUMED, -difference);
                if (entry.getAction() == InventoryHistoryAction.LOGBOOK_CONSUMED) {
                    sums[1] -= difference;
                }
            } else if (entry.getAction() == InventoryHistoryAction.LOGBOOK_RETURNED) {
                // booked back by the logbook: less was consumed than booked out before, not a restock
                sums[0] = Math.max(0, sums[0] - difference);
                sums[1] = Math.max(0, sums[1] - difference);
                month.merge(CONSUMED, -difference, (old, change) -> Math.max(0, old + change));
            } else {
                sums[2] += difference;
            }
        }

        List<InventoryConsumptionRow> rows() {
            return perItem.entrySet().stream()
                    .map(entry -> {
                        MaintenanceInventoryItem item = items.get(entry.getKey());
                        return new InventoryConsumptionRow(item.getId(), item.getName(), item.getUnit(), entry.getValue()[0], entry.getValue()[1],
                                entry.getValue()[2]);
                    })
                    .filter(row -> row.consumed() > 0 || row.restocked() > 0)
                    .sorted(Comparator.comparingLong(InventoryConsumptionRow::consumed).reversed()
                            .thenComparing(InventoryConsumptionRow::name, String.CASE_INSENSITIVE_ORDER))
                    .toList();
        }
    }
}
