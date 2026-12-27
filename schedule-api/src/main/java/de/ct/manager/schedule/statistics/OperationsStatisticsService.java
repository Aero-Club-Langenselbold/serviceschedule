package de.ct.manager.schedule.statistics;

import static de.ct.manager.schedule.statistics.StatisticsSupport.add;
import static de.ct.manager.schedule.statistics.StatisticsSupport.average;
import static de.ct.manager.schedule.statistics.StatisticsSupport.hours;
import static de.ct.manager.schedule.statistics.StatisticsSupport.monthBuckets;
import static de.ct.manager.schedule.statistics.StatisticsSupport.monthRows;
import static de.ct.manager.schedule.statistics.StatisticsSupport.zeros;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.maintenance.MaintenanceAircraft;
import de.ct.manager.schedule.operations.ChecklistItemResult;
import de.ct.manager.schedule.operations.ChecklistKind;
import de.ct.manager.schedule.operations.ChecklistStatus;
import de.ct.manager.schedule.operations.OperationsChecklist;
import de.ct.manager.schedule.operations.OperationsChecklistItem;
import de.ct.manager.schedule.operations.OperationsSettingsService;
import de.ct.manager.schedule.statistics.StatisticsDtos.ChecklistAircraftRow;
import de.ct.manager.schedule.statistics.StatisticsDtos.ChecklistPersonRow;
import de.ct.manager.schedule.statistics.StatisticsDtos.ChecklistStatistics;
import de.ct.manager.schedule.statistics.StatisticsDtos.NotOkItemRow;
import de.ct.manager.schedule.statistics.StatisticsDtos.Ref;
import de.ct.manager.schedule.statistics.StatisticsDtos.RetiredIncidents;
import de.ct.manager.schedule.statistics.StatisticsDtos.RetiredRopeRow;
import de.ct.manager.schedule.statistics.StatisticsDtos.WinchDriverRow;
import de.ct.manager.schedule.statistics.StatisticsDtos.WinchMonthRow;
import de.ct.manager.schedule.statistics.StatisticsDtos.WinchRopeRow;
import de.ct.manager.schedule.statistics.StatisticsDtos.WinchStatistics;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.winch.WinchDay;
import de.ct.manager.schedule.winch.WinchIncident;
import de.ct.manager.schedule.winch.WinchIncidentTypeRepository;
import de.ct.manager.schedule.winch.WinchLaunchCount;
import de.ct.manager.schedule.winch.WinchRope;
import de.ct.manager.schedule.winch.WinchRopeRepository;
import de.ct.manager.schedule.winch.WinchRopeRetirement;
import de.ct.manager.schedule.winch.WinchRopeRetirementRepository;
import jakarta.persistence.EntityManager;

/** Evaluations of the operations: winch book and operations checklists ("Betrieb"). */
@Service
@Transactional(readOnly = true)
public class OperationsStatisticsService {

    private static final int NOT_OK_TOP = 10;

    private final EntityManager entityManager;
    private final MaintenanceAccess access;
    private final WinchRopeRepository ropeRepository;
    private final WinchIncidentTypeRepository incidentTypeRepository;
    private final WinchRopeRetirementRepository retirementRepository;
    private final OperationsSettingsService operationsSettings;

    public OperationsStatisticsService(EntityManager entityManager, MaintenanceAccess access, WinchRopeRepository ropeRepository,
            WinchIncidentTypeRepository incidentTypeRepository, WinchRopeRetirementRepository retirementRepository,
            OperationsSettingsService operationsSettings) {
        this.entityManager = entityManager;
        this.access = access;
        this.ropeRepository = ropeRepository;
        this.incidentTypeRepository = incidentTypeRepository;
        this.retirementRepository = retirementRepository;
        this.operationsSettings = operationsSettings;
    }

    // --- winch book

    public WinchStatistics winch(StatisticsPeriod period) {
        List<WinchDay> days = entityManager.createQuery(
                "SELECT DISTINCT d FROM WinchDay d LEFT JOIN FETCH d.drivers WHERE d.date BETWEEN :from AND :to ORDER BY d.date", WinchDay.class)
                .setParameter("from", period.from()).setParameter("to", period.to()).getResultList();
        List<WinchLaunchCount> launches = entityManager.createQuery(
                "SELECT l FROM WinchLaunchCount l JOIN FETCH l.day d JOIN FETCH l.rope WHERE d.date BETWEEN :from AND :to", WinchLaunchCount.class)
                .setParameter("from", period.from()).setParameter("to", period.to()).getResultList();
        List<WinchIncident> incidents = entityManager.createQuery(
                "SELECT i FROM WinchIncident i JOIN FETCH i.day d JOIN FETCH i.rope JOIN FETCH i.type LEFT JOIN FETCH i.driver "
                        + "WHERE d.date BETWEEN :from AND :to", WinchIncident.class)
                .setParameter("from", period.from()).setParameter("to", period.to()).getResultList();

        List<Ref> types = incidentTypeRepository.findAllByOrderByPositionAscNameAsc().stream()
                .map(type -> new Ref(type.getId(), type.getName(), type.isActive())).toList();
        List<String> typeIds = types.stream().map(Ref::id).toList();

        Map<String, Long> launchesByDay = new HashMap<>();
        launches.forEach(count -> add(launchesByDay, count.getDay().getId(), count.getLaunches()));

        // per month
        Map<String, Long> monthDays = new LinkedHashMap<>();
        Map<String, Long> monthLaunches = new LinkedHashMap<>();
        Map<String, Map<String, Long>> monthIncidents = monthBuckets(period, typeIds);
        period.months().forEach(month -> {
            monthDays.put(month, 0L);
            monthLaunches.put(month, 0L);
        });
        days.forEach(day -> add(monthDays, StatisticsPeriod.month(day.getDate()), 1));
        launches.forEach(count -> add(monthLaunches, StatisticsPeriod.month(count.getDay().getDate()), count.getLaunches()));
        incidents.forEach(incident -> add(monthIncidents.get(StatisticsPeriod.month(incident.getDay().getDate())), incident.getType().getId(), 1));
        List<WinchMonthRow> months = period.months().stream()
                .map(month -> new WinchMonthRow(month, monthDays.get(month), monthLaunches.get(month), monthIncidents.get(month))).toList();

        // per rope: all ropes still active plus the ones used in the period
        Map<String, Set<String>> ropeDays = new HashMap<>();
        Map<String, Long> ropeLaunches = new HashMap<>();
        Map<String, Map<String, Long>> ropeIncidents = new HashMap<>();
        launches.forEach(count -> {
            ropeDays.computeIfAbsent(count.getRope().getId(), id -> new HashSet<>()).add(count.getDay().getId());
            add(ropeLaunches, count.getRope().getId(), count.getLaunches());
        });
        incidents.forEach(incident -> {
            ropeDays.computeIfAbsent(incident.getRope().getId(), id -> new HashSet<>()).add(incident.getDay().getId());
            add(ropeIncidents.computeIfAbsent(incident.getRope().getId(), id -> zeros(typeIds)), incident.getType().getId(), 1);
        });
        List<WinchRopeRow> ropes = new ArrayList<>();
        List<WinchRopeRetirement> retirements = retirementRepository.findUsedBetween(period.from(), period.to());
        Map<String, LocalDate> retiredOn = new HashMap<>();
        retirementRepository.findAll().forEach(retirement -> retiredOn.put(retirement.getRope().getId(), retirement.getUsedTo()));
        // the names may follow the operating direction, what is counted belongs to the position
        Map<String, String> ropeLabels = operationsSettings.ropeLabels();
        for (WinchRope rope : ropeRepository.findAllByOrderByPositionAscNameAsc()) {
            if (rope.isActive() || ropeDays.containsKey(rope.getId())) {
                ropes.add(new WinchRopeRow(new Ref(rope.getId(), ropeLabels.getOrDefault(rope.getId(), rope.getName()), rope.isActive()), ropeDays.getOrDefault(rope.getId(), Set.of()).size(),
                        ropeLaunches.getOrDefault(rope.getId(), 0L), ropeIncidents.getOrDefault(rope.getId(), zeros(typeIds)), retiredOn.get(rope.getId())));
            }
        }
        MaintenanceAccess.Names retiredBy = access.names(retirements.stream().map(WinchRopeRetirement::getRetiredBy).toList());
        List<RetiredRopeRow> retiredRopes = retirements.stream()
                .map(retirement -> new RetiredRopeRow(retirement.getRope().getId(), retirement.getRopeName(), retirement.getUsedFrom(), retirement.getUsedTo(),
                        retirement.getDays(), retirement.getLaunches(),
                        retirement.getIncidents().stream()
                                .map(row -> new RetiredIncidents(row.getType() == null ? null : row.getType().getId(), row.getTypeName(), row.getIncidents()))
                                .toList(),
                        retirement.getComment(), retiredBy.of(retirement.getRetiredBy()), retirement.getRetiredAt()))
                .toList();

        // per driver: the days they drove, the launches of those days and the incidents they recorded
        Map<String, User> drivers = new LinkedHashMap<>();
        Map<String, Long> driverDays = new HashMap<>();
        Map<String, Long> driverLaunches = new HashMap<>();
        Map<String, Map<String, Long>> driverIncidents = new HashMap<>();
        days.forEach(day -> day.getDrivers().forEach(driver -> {
            drivers.putIfAbsent(driver.getId(), driver);
            add(driverDays, driver.getId(), 1);
            add(driverLaunches, driver.getId(), launchesByDay.getOrDefault(day.getId(), 0L));
        }));
        incidents.stream().filter(incident -> incident.getDriver() != null).forEach(incident -> {
            drivers.putIfAbsent(incident.getDriver().getId(), incident.getDriver());
            add(driverIncidents.computeIfAbsent(incident.getDriver().getId(), id -> zeros(typeIds)), incident.getType().getId(), 1);
        });
        MaintenanceAccess.Names names = access.names(drivers.values());
        List<WinchDriverRow> driverRows = drivers.values().stream()
                .map(driver -> new WinchDriverRow(names.of(driver), driverDays.getOrDefault(driver.getId(), 0L),
                        driverLaunches.getOrDefault(driver.getId(), 0L), driverIncidents.getOrDefault(driver.getId(), zeros(typeIds))))
                .sorted(Comparator.comparingLong(WinchDriverRow::days).reversed()
                        .thenComparing(row -> row.driver().name(), Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();

        Map<String, Long> incidentTotals = zeros(typeIds);
        incidents.forEach(incident -> add(incidentTotals, incident.getType().getId(), 1));
        return new WinchStatistics(period.from(), period.to(), days.size(), launches.stream().mapToLong(WinchLaunchCount::getLaunches).sum(),
                types, incidentTotals, ropes, driverRows, months, retiredRopes);
    }

    // --- operations checklists

    public ChecklistStatistics checklists(StatisticsPeriod period) {
        List<OperationsChecklist> checklists = entityManager.createQuery(
                "SELECT c FROM OperationsChecklist c JOIN FETCH c.aircraft LEFT JOIN FETCH c.createdBy LEFT JOIN FETCH c.submittedBy "
                        + "LEFT JOIN FETCH c.approvedBy WHERE c.date BETWEEN :from AND :to", OperationsChecklist.class)
                .setParameter("from", period.from()).setParameter("to", period.to()).getResultList();
        List<OperationsChecklistItem> items = entityManager.createQuery(
                "SELECT i FROM OperationsChecklistItem i JOIN FETCH i.checklist c JOIN FETCH c.aircraft LEFT JOIN FETCH i.checkedBy "
                        + "WHERE c.date BETWEEN :from AND :to", OperationsChecklistItem.class)
                .setParameter("from", period.from()).setParameter("to", period.to()).getResultList();

        long completed = checklists.stream().filter(OperationsStatisticsService::isCompleted).count();
        long approved = checklists.stream().filter(checklist -> checklist.getStatus() == ChecklistStatus.APPROVED).count();
        long inProgress = checklists.stream().filter(checklist -> checklist.getStatus() == ChecklistStatus.IN_PROGRESS).count();
        Double averageApprovalHours = average(checklists.stream()
                .filter(checklist -> checklist.getSubmittedAt() != null && checklist.getApprovedAt() != null)
                .map(checklist -> hours(checklist.getSubmittedAt(), checklist.getApprovedAt())).toList());

        // per aircraft
        Map<String, MaintenanceAircraft> aircraft = new HashMap<>();
        Map<String, long[]> perAircraft = new HashMap<>(); // start completed, end completed, total, not ok items
        checklists.forEach(checklist -> {
            aircraft.putIfAbsent(checklist.getAircraft().getId(), checklist.getAircraft());
            long[] counts = perAircraft.computeIfAbsent(checklist.getAircraft().getId(), id -> new long[4]);
            if (isCompleted(checklist)) {
                counts[checklist.getKind() == ChecklistKind.START ? 0 : 1]++;
            }
            counts[2]++;
        });
        List<OperationsChecklistItem> notOk = items.stream().filter(item -> item.getResult() == ChecklistItemResult.NOT_OK).toList();
        notOk.forEach(item -> perAircraft.get(item.getChecklist().getAircraft().getId())[3]++);
        List<ChecklistAircraftRow> aircraftRows = perAircraft.entrySet().stream()
                .map(entry -> new ChecklistAircraftRow(entry.getKey(), label(aircraft.get(entry.getKey())), entry.getValue()[0], entry.getValue()[1],
                        entry.getValue()[2], entry.getValue()[3]))
                .sorted(Comparator.comparing(ChecklistAircraftRow::label, String.CASE_INSENSITIVE_ORDER))
                .toList();

        // the items found not fine most often, per aircraft
        Map<String, Long> notOkCounts = new HashMap<>();
        Map<String, OperationsChecklistItem> notOkSample = new HashMap<>();
        notOk.forEach(item -> {
            String key = item.getChecklist().getAircraft().getId() + "|" + item.getText();
            add(notOkCounts, key, 1);
            notOkSample.putIfAbsent(key, item);
        });
        List<NotOkItemRow> notOkRows = notOkCounts.entrySet().stream()
                .map(entry -> {
                    OperationsChecklistItem item = notOkSample.get(entry.getKey());
                    MaintenanceAircraft itemAircraft = item.getChecklist().getAircraft();
                    return new NotOkItemRow(itemAircraft.getId(), label(itemAircraft), item.getText(), entry.getValue());
                })
                .sorted(Comparator.comparingLong(NotOkItemRow::count).reversed().thenComparing(NotOkItemRow::label).thenComparing(NotOkItemRow::text))
                .limit(NOT_OK_TOP)
                .toList();

        // per person
        Map<String, User> users = new LinkedHashMap<>();
        Map<String, long[]> perPerson = new HashMap<>(); // started, submitted, checked items, approved
        checklists.forEach(checklist -> {
            count(users, perPerson, checklist.getCreatedBy(), 0);
            count(users, perPerson, checklist.getSubmittedBy(), 1);
            count(users, perPerson, checklist.getApprovedBy(), 3);
        });
        items.stream().filter(item -> item.getResult() != null).forEach(item -> count(users, perPerson, item.getCheckedBy(), 2));
        MaintenanceAccess.Names names = access.names(users.values());
        List<ChecklistPersonRow> people = users.values().stream()
                .map(user -> {
                    long[] counts = perPerson.get(user.getId());
                    return new ChecklistPersonRow(names.of(user), counts[0], counts[1], counts[2], counts[3]);
                })
                .sorted(Comparator.comparingLong(ChecklistPersonRow::submitted).reversed()
                        .thenComparing(Comparator.comparingLong(ChecklistPersonRow::checkedItems).reversed())
                        .thenComparing(row -> row.person().name(), Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();

        Map<String, Map<String, Long>> months = monthBuckets(period, StatisticsSupport.names(ChecklistKind.values()));
        checklists.stream().filter(OperationsStatisticsService::isCompleted)
                .forEach(checklist -> add(months.get(StatisticsPeriod.month(checklist.getDate())), checklist.getKind().name(), 1));

        return new ChecklistStatistics(period.from(), period.to(), checklists.size(), completed, approved, inProgress, averageApprovalHours,
                aircraftRows, people, notOkRows, monthRows(months));
    }

    /** Worked off: confirmed complete (submitted or completed) or approved. */
    private static boolean isCompleted(OperationsChecklist checklist) {
        return checklist.getStatus() != ChecklistStatus.IN_PROGRESS;
    }

    private static void count(Map<String, User> users, Map<String, long[]> counts, User user, int index) {
        if (user != null) {
            users.putIfAbsent(user.getId(), user);
            counts.computeIfAbsent(user.getId(), id -> new long[4])[index]++;
        }
    }

    static String label(MaintenanceAircraft aircraft) {
        return aircraft.getRegistration() + " · " + aircraft.getType();
    }
}
