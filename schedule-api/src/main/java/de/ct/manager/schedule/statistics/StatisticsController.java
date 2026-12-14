package de.ct.manager.schedule.statistics;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import de.ct.manager.schedule.statistics.StatisticsDtos.AlarmStatistics;
import de.ct.manager.schedule.statistics.StatisticsDtos.ChecklistStatistics;
import de.ct.manager.schedule.statistics.StatisticsDtos.DefectStatistics;
import de.ct.manager.schedule.statistics.StatisticsDtos.InventoryStatistics;
import de.ct.manager.schedule.statistics.StatisticsDtos.MaintenanceStatistics;
import de.ct.manager.schedule.statistics.StatisticsDtos.ScheduleStatistics;
import de.ct.manager.schedule.statistics.StatisticsDtos.WinchStatistics;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;
import de.ct.manager.schedule.util.ClubClock;

/**
 * Statistics page. Every evaluation is restricted to the administrators of its area (administrators hold every right):
 * operations (winch book, checklists), maintenance (workshop, tasks, logbook), defects and inventory (maintenance or
 * operations), alarm system, service schedules. Kiosk sessions never get here ({@code WebSecurityConfig}). The period is
 * {@code from}–{@code to} (ISO dates, inclusive), by default the current year.
 */
@RestController
@RequestMapping("/statistics")
@RequiresModule(ClubModule.STATISTICS)
public class StatisticsController {

    private final OperationsStatisticsService operations;
    private final MaintenanceStatisticsService maintenance;
    private final DefectInventoryStatisticsService defectInventory;
    private final AlarmStatisticsService alarm;
    private final ScheduleStatisticsService schedule;
    private final ClubClock clock;

    public StatisticsController(OperationsStatisticsService operations, MaintenanceStatisticsService maintenance,
            DefectInventoryStatisticsService defectInventory, AlarmStatisticsService alarm, ScheduleStatisticsService schedule,
            ClubClock clock) {
        this.operations = operations;
        this.maintenance = maintenance;
        this.defectInventory = defectInventory;
        this.alarm = alarm;
        this.schedule = schedule;
        this.clock = clock;
    }

    private StatisticsPeriod period(LocalDate from, LocalDate to) {
        return StatisticsPeriod.of(from, to, clock);
    }

    @GetMapping("/winch")
    @RequiresModule(ClubModule.WINCH)
    @PreAuthorize("hasAuthority('PERMISSION_OPERATIONS_MANAGE')")
    public WinchStatistics winch(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return operations.winch(period(from, to));
    }

    @GetMapping("/checklists")
    @RequiresModule(ClubModule.CHECKLISTS)
    @PreAuthorize("hasAuthority('PERMISSION_OPERATIONS_MANAGE')")
    public ChecklistStatistics checklists(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return operations.checklists(period(from, to));
    }

    @GetMapping("/maintenance")
    @RequiresModule(ClubModule.MAINTENANCE)
    @PreAuthorize("hasAuthority('PERMISSION_MAINTENANCE_MANAGE')")
    public MaintenanceStatistics maintenance(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return maintenance.maintenance(period(from, to));
    }

    @GetMapping("/defects")
    @RequiresModule(ClubModule.DEFECTS)
    @PreAuthorize("hasAnyAuthority('PERMISSION_MAINTENANCE_MANAGE', 'PERMISSION_OPERATIONS_MANAGE')")
    public DefectStatistics defects(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return defectInventory.defects(period(from, to));
    }

    @GetMapping("/inventory")
    @RequiresModule(ClubModule.INVENTORY)
    @PreAuthorize("hasAnyAuthority('PERMISSION_MAINTENANCE_MANAGE', 'PERMISSION_OPERATIONS_MANAGE')")
    public InventoryStatistics inventory(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return defectInventory.inventory(period(from, to));
    }

    @GetMapping("/alarm")
    @RequiresModule(ClubModule.ALARM)
    @PreAuthorize("hasAuthority('PERMISSION_ALARM_MANAGE')")
    public AlarmStatistics alarm(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return alarm.alarm(period(from, to));
    }

    /**
     * {@code publishedOnly} (default true) leaves out plans not published yet. With {@code planId} only that plan is
     * evaluated, over its whole range and whether published or not (period and {@code publishedOnly} are ignored).
     */
    @GetMapping("/schedule")
    @RequiresModule(ClubModule.SCHEDULE)
    @PreAuthorize("hasAuthority('PERMISSION_SCHEDULE_MANAGE')")
    public ScheduleStatistics schedule(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "true") boolean publishedOnly, @RequestParam(required = false) String planId) {
        return planId != null && !planId.isBlank() ? schedule.plan(planId, clock.zone()) : schedule.schedule(period(from, to), publishedOnly);
    }
}
