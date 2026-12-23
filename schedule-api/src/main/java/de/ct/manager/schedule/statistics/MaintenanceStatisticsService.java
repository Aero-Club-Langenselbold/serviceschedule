package de.ct.manager.schedule.statistics;

import static de.ct.manager.schedule.statistics.OperationsStatisticsService.label;
import static de.ct.manager.schedule.statistics.StatisticsSupport.add;
import static de.ct.manager.schedule.statistics.StatisticsSupport.average;
import static de.ct.manager.schedule.statistics.StatisticsSupport.hours;
import static de.ct.manager.schedule.statistics.StatisticsSupport.monthBuckets;
import static de.ct.manager.schedule.statistics.StatisticsSupport.monthRows;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.ct.manager.schedule.logbook.LogbookEntry;
import de.ct.manager.schedule.logbook.LogbookKind;
import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.maintenance.MaintenanceAircraft;
import de.ct.manager.schedule.maintenance.MaintenanceTask;
import de.ct.manager.schedule.maintenance.MaintenanceWorkshopSlot;
import de.ct.manager.schedule.maintenance.TaskHistoryAction;
import de.ct.manager.schedule.maintenance.TaskStatus;
import de.ct.manager.schedule.statistics.StatisticsDtos.MaintenanceAircraftRow;
import de.ct.manager.schedule.statistics.StatisticsDtos.MaintenanceStatistics;
import de.ct.manager.schedule.statistics.StatisticsDtos.MaintenanceTotals;
import de.ct.manager.schedule.statistics.StatisticsDtos.WorkshopVisitRow;
import de.ct.manager.schedule.statistics.StatisticsSupport.PersonTally;
import jakarta.persistence.EntityManager;

/**
 * Evaluations of the maintenance: workshop visits (planned and actual length), lead time of tasks (first start to done)
 * and logbook entries, per aircraft and month.
 */
@Service
@Transactional(readOnly = true)
public class MaintenanceStatisticsService {

    static final String TASKS_DONE = "TASKS_DONE";
    static final String WORKSHOP_DAYS = "WORKSHOP_DAYS";

    private final EntityManager entityManager;
    private final MaintenanceAccess access;

    public MaintenanceStatisticsService(EntityManager entityManager, MaintenanceAccess access) {
        this.entityManager = entityManager;
        this.access = access;
    }

    public MaintenanceStatistics maintenance(StatisticsPeriod period) {
        List<MaintenanceWorkshopSlot> slots = entityManager.createQuery(
                "SELECT s FROM MaintenanceWorkshopSlot s JOIN FETCH s.aircraft WHERE s.startDate <= :to AND s.endDate >= :from "
                        + "ORDER BY s.startDate", MaintenanceWorkshopSlot.class)
                .setParameter("from", period.from()).setParameter("to", period.to()).getResultList();
        List<MaintenanceTask> slotTasks = slots.isEmpty() ? List.of() : entityManager.createQuery(
                "SELECT t FROM MaintenanceTask t WHERE t.workshopSlot IN :slots", MaintenanceTask.class)
                .setParameter("slots", slots).getResultList();
        List<MaintenanceTask> doneTasks = entityManager.createQuery(
                "SELECT t FROM MaintenanceTask t JOIN FETCH t.aircraft LEFT JOIN FETCH t.doneBy "
                        + "WHERE t.status = :done AND t.doneAt >= :start AND t.doneAt < :end", MaintenanceTask.class)
                .setParameter("done", TaskStatus.DONE).setParameter("start", period.start()).setParameter("end", period.end()).getResultList();
        List<LogbookEntry> logbook = entityManager.createQuery(
                // the days of the winch book are operation and records of changes no work, only repairs and maintenance count
                "SELECT DISTINCT e FROM LogbookEntry e JOIN FETCH e.aircraft LEFT JOIN FETCH e.performers WHERE e.date BETWEEN :from AND :to AND e.kind IN :kinds",
                LogbookEntry.class)
                .setParameter("from", period.from()).setParameter("to", period.to())
                .setParameter("kinds", List.of(LogbookKind.REPAIR, LogbookKind.MAINTENANCE)).getResultList();

        List<MaintenanceTask> allTasks = new ArrayList<>(slotTasks);
        allTasks.addAll(doneTasks);
        Map<String, Instant> firstStart = firstStarts(allTasks);

        Map<String, MaintenanceAircraft> aircraft = new HashMap<>();
        Map<String, Map<String, Long>> months = monthBuckets(period, List.of(TASKS_DONE, LogbookKind.REPAIR.name(), LogbookKind.MAINTENANCE.name(), WORKSHOP_DAYS));

        // workshop visits
        Map<String, List<MaintenanceTask>> tasksBySlot = new HashMap<>();
        slotTasks.forEach(task -> tasksBySlot.computeIfAbsent(task.getWorkshopSlot().getId(), id -> new ArrayList<>()).add(task));
        List<WorkshopVisitRow> visits = new ArrayList<>();
        for (MaintenanceWorkshopSlot slot : slots) {
            aircraft.putIfAbsent(slot.getAircraft().getId(), slot.getAircraft());
            visits.add(visit(slot, tasksBySlot.getOrDefault(slot.getId(), List.of()), firstStart, period));
            for (LocalDate day = max(slot.getStartDate(), period.from()); !day.isAfter(min(slot.getEndDate(), period.to())); day = day.plusDays(1)) {
                add(months.get(StatisticsPeriod.month(day)), WORKSHOP_DAYS, 1);
            }
        }

        // lead time of the tasks done in the period
        Map<String, Double> taskHours = new HashMap<>();
        doneTasks.forEach(task -> {
            aircraft.putIfAbsent(task.getAircraft().getId(), task.getAircraft());
            Instant start = firstStart.getOrDefault(task.getId(), task.getCreatedAt());
            taskHours.put(task.getId(), hours(start.isAfter(task.getDoneAt()) ? task.getDoneAt() : start, task.getDoneAt()));
            add(months.get(period.month(task.getDoneAt())), TASKS_DONE, 1);
        });
        logbook.forEach(entry -> {
            aircraft.putIfAbsent(entry.getAircraft().getId(), entry.getAircraft());
            add(months.get(StatisticsPeriod.month(entry.getDate())), entry.getKind().name(), 1);
        });

        List<MaintenanceAircraftRow> aircraftRows = aircraft.values().stream()
                .map(plane -> aircraftRow(plane, visits, doneTasks, taskHours, logbook, period))
                .sorted(Comparator.comparing(MaintenanceAircraftRow::label, String.CASE_INSENSITIVE_ORDER))
                .toList();

        PersonTally performers = new PersonTally();
        logbook.forEach(entry -> entry.getPerformers().forEach(performer -> performers.add(performer, 1)));

        MaintenanceTotals totals = new MaintenanceTotals(visits.size(), visits.stream().mapToLong(visit -> period.overlapDays(visit.startDate(), visit.endDate())).sum(),
                average(visits.stream().map(WorkshopVisitRow::plannedDays).toList()),
                average(visits.stream().map(WorkshopVisitRow::actualDays).filter(Objects::nonNull).toList()),
                doneTasks.size(), average(taskHours.values()), countKind(logbook, LogbookKind.REPAIR), countKind(logbook, LogbookKind.MAINTENANCE));

        return new MaintenanceStatistics(period.from(), period.to(), totals, aircraftRows,
                visits.stream().sorted(Comparator.comparing(WorkshopVisitRow::startDate).reversed()).toList(),
                StatisticsSupport.personCounts(doneTasks, MaintenanceTask::getDoneBy, access), performers.counts(access), monthRows(months));
    }

    /** The first start of each task (from its history). */
    private Map<String, Instant> firstStarts(Collection<MaintenanceTask> tasks) {
        if (tasks.isEmpty()) {
            return Map.of();
        }
        List<Object[]> rows = entityManager.createQuery(
                "SELECT h.task.id, MIN(h.createdAt) FROM MaintenanceTaskHistory h WHERE h.action = :started AND h.task IN :tasks GROUP BY h.task.id",
                Object[].class)
                .setParameter("started", TaskHistoryAction.STARTED).setParameter("tasks", tasks).getResultList();
        Map<String, Instant> starts = new HashMap<>();
        rows.forEach(row -> starts.put((String) row[0], (Instant) row[1]));
        return starts;
    }

    /** Planned stay from the dates of the period, actual stay from the first start of a task to the last task done. */
    private static WorkshopVisitRow visit(MaintenanceWorkshopSlot slot, List<MaintenanceTask> tasks, Map<String, Instant> firstStart,
            StatisticsPeriod period) {
        int done = (int) tasks.stream().filter(task -> task.getStatus() == TaskStatus.DONE).count();
        LocalDate actualStart = tasks.stream().map(task -> firstStart.get(task.getId())).filter(Objects::nonNull)
                .min(Comparator.naturalOrder()).map(period::localDate).orElse(null);
        LocalDate actualEnd = !tasks.isEmpty() && done == tasks.size()
                ? tasks.stream().map(MaintenanceTask::getDoneAt).filter(Objects::nonNull).max(Comparator.naturalOrder()).map(period::localDate).orElse(null)
                : null;
        if (actualStart == null && actualEnd != null) {
            // done without ever being started (e.g. finished right away): the stay starts with the first task done
            actualStart = tasks.stream().map(MaintenanceTask::getDoneAt).filter(Objects::nonNull).min(Comparator.naturalOrder())
                    .map(period::localDate).orElse(null);
        }
        Long actualDays = actualStart != null && actualEnd != null && !actualEnd.isBefore(actualStart)
                ? StatisticsPeriod.countDaysBetween(actualStart, actualEnd) : null;
        MaintenanceAircraft aircraft = slot.getAircraft();
        return new WorkshopVisitRow(slot.getId(), aircraft.getId(), label(aircraft), slot.getStartDate(), slot.getEndDate(),
                StatisticsPeriod.countDaysBetween(slot.getStartDate(), slot.getEndDate()), actualStart, actualEnd, actualDays, tasks.size(), done);
    }

    private static MaintenanceAircraftRow aircraftRow(MaintenanceAircraft aircraft, List<WorkshopVisitRow> visits, List<MaintenanceTask> doneTasks,
            Map<String, Double> taskHours, List<LogbookEntry> logbook, StatisticsPeriod period) {
        String id = aircraft.getId();
        List<WorkshopVisitRow> own = visits.stream().filter(visit -> visit.aircraftId().equals(id)).toList();
        List<MaintenanceTask> tasks = doneTasks.stream().filter(task -> task.getAircraft().getId().equals(id)).toList();
        List<LogbookEntry> entries = logbook.stream().filter(entry -> entry.getAircraft().getId().equals(id)).toList();
        return new MaintenanceAircraftRow(id, label(aircraft), own.size(),
                own.stream().mapToLong(visit -> period.overlapDays(visit.startDate(), visit.endDate())).sum(),
                average(own.stream().map(WorkshopVisitRow::plannedDays).toList()),
                average(own.stream().map(WorkshopVisitRow::actualDays).filter(Objects::nonNull).toList()),
                tasks.size(), average(tasks.stream().map(task -> taskHours.get(task.getId())).toList()),
                countKind(entries, LogbookKind.REPAIR), countKind(entries, LogbookKind.MAINTENANCE));
    }

    private static long countKind(List<LogbookEntry> entries, LogbookKind kind) {
        return entries.stream().filter(entry -> entry.getKind() == kind).count();
    }

    private static LocalDate max(LocalDate first, LocalDate second) {
        return first.isAfter(second) ? first : second;
    }

    private static LocalDate min(LocalDate first, LocalDate second) {
        return first.isBefore(second) ? first : second;
    }
}
