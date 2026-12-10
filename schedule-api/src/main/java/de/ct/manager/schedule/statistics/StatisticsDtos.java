package de.ct.manager.schedule.statistics;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;

/**
 * Responses of the statistics page. Counts broken down by a dimension are maps keyed by the id of the dimension (incident
 * type, service …) or by an enum name; monthly rows are keyed {@code yyyy-MM} and cover every month of the period.
 */
public final class StatisticsDtos {

    private StatisticsDtos() {
    }

    /** An option (rope, incident type, service) as dimension of a breakdown. */
    public record Ref(String id, String name, boolean active) {
    }

    /** Counts of one month, keyed by what the evaluation documents. */
    public record MonthRow(String month, Map<String, Long> counts) {
    }

    public record PersonCount(Person person, long count) {
    }

    // --- winch book (operations)

    /** Incidents are broken down by incident type id, so the page filters by type without asking again. */
    public record WinchStatistics(LocalDate from, LocalDate to, long days, long launches, List<Ref> incidentTypes,
            Map<String, Long> incidents, List<WinchRopeRow> ropes, List<WinchDriverRow> drivers, List<WinchMonthRow> months,
            List<RetiredRopeRow> retiredRopes) {
    }

    /** retiredOn: the day the rope was retired ("ausgebucht"), null while in use. */
    public record WinchRopeRow(Ref rope, long days, long launches, Map<String, Long> incidents, LocalDate retiredOn) {
    }

    /**
     * A retired rope used in the period, with its totals over its whole life as kept at the retirement (not limited to
     * the period). usedFrom null: unknown (never used and put into service before this was recorded).
     */
    public record RetiredRopeRow(String id, String name, LocalDate usedFrom, LocalDate usedTo, long days, long launches,
            List<RetiredIncidents> incidents, String comment, Person retiredBy, Instant retiredAt) {
    }

    /** typeId null: the type was deleted meanwhile, its name is kept. */
    public record RetiredIncidents(String typeId, String typeName, long incidents) {
    }

    /** A driver gets the launches of every day they drove the winch (the counter is per day and rope, not per driver). */
    public record WinchDriverRow(Person driver, long days, long launches, Map<String, Long> incidents) {
    }

    public record WinchMonthRow(String month, long days, long launches, Map<String, Long> incidents) {
    }

    // --- operations checklists

    /** {@code completed} counts submitted and approved checklists; months are keyed by kind ({@code START}/{@code END}). */
    public record ChecklistStatistics(LocalDate from, LocalDate to, long total, long completed, long approved, long inProgress,
            Double averageApprovalHours, List<ChecklistAircraftRow> aircraft, List<ChecklistPersonRow> people,
            List<NotOkItemRow> notOkItems, List<MonthRow> months) {
    }

    public record ChecklistAircraftRow(String aircraftId, String label, long startCompleted, long endCompleted, long total, long notOkItems) {
    }

    /** started: initial recorder, submitted: confirmed complete, checkedItems: items checked, approved: approvals. */
    public record ChecklistPersonRow(Person person, long started, long submitted, long checkedItems, long approved) {
    }

    public record NotOkItemRow(String aircraftId, String label, String text, long count) {
    }

    // --- maintenance (workshop, tasks, logbook)

    /** Months are keyed {@code TASKS_DONE}, {@code REPAIR}, {@code MAINTENANCE} (logbook entries) and {@code WORKSHOP_DAYS}. */
    public record MaintenanceStatistics(LocalDate from, LocalDate to, MaintenanceTotals totals, List<MaintenanceAircraftRow> aircraft,
            List<WorkshopVisitRow> visits, List<PersonCount> taskPeople, List<PersonCount> logbookPeople, List<MonthRow> months) {
    }

    public record MaintenanceTotals(long visits, long workshopDays, Double averagePlannedDays, Double averageActualDays, long tasksDone,
            Double averageTaskHours, long logbookRepairs, long logbookMaintenance) {
    }

    /** workshopDays: planned days in the workshop inside the period. */
    public record MaintenanceAircraftRow(String aircraftId, String label, long visits, long workshopDays, Double averagePlannedDays,
            Double averageActualDays, long tasksDone, Double averageTaskHours, long logbookRepairs, long logbookMaintenance) {
    }

    /**
     * A workshop visit overlapping the period. The actual stay runs from the first start of one of its tasks to the last
     * task done; {@code null} while a task is not done (or the visit has no task).
     */
    public record WorkshopVisitRow(String id, String aircraftId, String label, LocalDate startDate, LocalDate endDate, long plannedDays,
            LocalDate actualStart, LocalDate actualEnd, Long actualDays, int taskCount, int doneCount) {
    }

    // --- defects

    /** Months are keyed {@code REPORTED} and {@code RESOLVED}; open ages are keyed {@code UNDER_7}, {@code UNDER_30}, {@code UNDER_90}, {@code OVER_90} (days). */
    public record DefectStatistics(LocalDate from, LocalDate to, long reported, long resolved, long rejected, long signed, long openNow,
            Double averageResolutionHours, Double averageSignOffHours, Map<String, Long> reportedByPriority,
            Map<String, Double> resolutionHoursByPriority, List<DefectAircraftRow> aircraft, List<MonthRow> months,
            Map<String, Long> openAges, List<OpenDefectRow> oldestOpen, List<PersonCount> reporters, List<PersonCount> resolvers) {
    }

    /** reported/resolved inside the period, openNow regardless of it. */
    public record DefectAircraftRow(String aircraftId, String label, long reported, long resolved, long openNow, Double averageResolutionHours) {
    }

    public record OpenDefectRow(String id, String aircraftId, String label, String title, String priority, String status,
            Instant reportedAt, long ageDays) {
    }

    // --- inventory

    /** Months are keyed {@code COUNTED} (counts) and {@code CONSUMED} (units booked out). Shortages are the current state. */
    public record InventoryStatistics(LocalDate from, LocalDate to, long items, Map<String, Long> byStatus, List<InventoryShortageRow> shortages,
            List<InventoryConsumptionRow> consumption, List<PersonCount> counters, List<MonthRow> months) {
    }

    public record InventoryShortageRow(String id, String name, String kind, String counting, int quantity, Integer minQuantity, String unit,
            String status) {
    }

    /** Units of a counted item: consumed (stock went down, bookings included), of that booked by logbook entries, tasks and defects, restocked. */
    public record InventoryConsumptionRow(String id, String name, String unit, long consumed, long consumedBooked, long restocked) {
    }

    // --- alarm system

    /**
     * Key events by {@code AlarmStatus} name; armings, disarmings, alarms … count the changes of the reported device state.
     * Months are keyed {@code ARMED}, {@code DISARMED}, {@code ALARM} and {@code KEY}. {@code activity} is weekday (0 = Monday)
     * × hour of key events, armings and disarmings in the club's time zone.
     */
    public record AlarmStatistics(LocalDate from, LocalDate to, long keyEvents, Map<String, Long> keyEventsByStatus, long armings,
            long disarmings, long alarms, long sabotages, long faults, Double armedHours, Map<String, Long> zoneAlarms,
            List<MonthRow> months, long[][] activity, List<AlarmKeyRow> keys) {
    }

    /** A key, shown with its last five characters only, as in the alarm list. */
    public record AlarmKeyRow(String key, long total, Map<String, Long> byStatus, LocalDateTime lastUsed) {
    }

    // --- service schedules

    /**
     * Evaluation across all plans of the period ({@code planId} null) or of a single plan ({@code from}/{@code to} = the
     * plan's range). {@code planOptions} lists every plan for choosing one.
     */
    public record ScheduleStatistics(LocalDate from, LocalDate to, boolean publishedOnly, String planId, List<Ref> services, long entries,
            long activeParticipants, Double averagePerActiveParticipant, List<ScheduleParticipantRow> participants,
            List<SchedulePlanRow> plans, List<SchedulePlanOption> planOptions) {
    }

    public record SchedulePlanOption(String id, String name, boolean published, LocalDate from, LocalDate to) {
    }

    /**
     * A participant with their services by service id. Active participants are listed even without a service; removed
     * participants appear with the name kept on their entries ({@code id} null, {@code removed} true). {@code deviation} is
     * the difference to the average of the active participants (null for others).
     */
    public record ScheduleParticipantRow(String id, String name, boolean active, boolean removed, long total, Map<String, Long> services,
            LocalDate first, LocalDate last, long availabilities, Double deviation) {
    }

    /** Required/assigned people of the service days of a plan inside the period; missing = places left empty. */
    public record SchedulePlanRow(String id, String name, boolean published, long serviceDays, long required, long assigned, long missing) {
    }
}
