package de.ct.manager.schedule.statistics;

import static de.ct.manager.schedule.statistics.StatisticsSupport.add;
import static de.ct.manager.schedule.statistics.StatisticsSupport.zeros;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.Status;
import de.ct.manager.schedule.plan.Plan;
import de.ct.manager.schedule.plan.PlanEntry;
import de.ct.manager.schedule.service.ServiceDate;
import de.ct.manager.schedule.statistics.StatisticsDtos.Ref;
import de.ct.manager.schedule.statistics.StatisticsDtos.ScheduleParticipantRow;
import de.ct.manager.schedule.statistics.StatisticsDtos.SchedulePlanOption;
import de.ct.manager.schedule.statistics.StatisticsDtos.SchedulePlanRow;
import de.ct.manager.schedule.statistics.StatisticsDtos.ScheduleStatistics;
import jakarta.persistence.EntityManager;

/**
 * Evaluations of the service schedules: who did which services how often, the places left empty per plan and the
 * availabilities members entered. Either across all plans in a period or for a single plan (its whole range).
 */
@Service
@Transactional(readOnly = true)
public class ScheduleStatisticsService {

    private final EntityManager entityManager;

    public ScheduleStatisticsService(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public ScheduleStatistics schedule(StatisticsPeriod period, boolean publishedOnly) {
        return evaluate(period, publishedOnly, null);
    }

    /** One plan, whatever its period or publication: every entry and service day of the plan; unknown plan {@code 404}. */
    public ScheduleStatistics plan(String planId, ZoneId zone) {
        Plan plan = entityManager.find(Plan.class, planId);
        if (plan == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Plan not found");
        }
        LocalDate from = toLocalDate(plan.getDateFrom());
        LocalDate to = toLocalDate(plan.getDateUntil());
        return evaluate(new StatisticsPeriod(from, to.isBefore(from) ? from : to, zone), false, plan);
    }

    private ScheduleStatistics evaluate(StatisticsPeriod period, boolean publishedOnly, Plan plan) {
        List<de.ct.manager.schedule.service.Service> serviceList = entityManager.createQuery(
                "SELECT s FROM Service s ORDER BY s.servicename", de.ct.manager.schedule.service.Service.class).getResultList();
        List<Ref> services = serviceList.stream().map(service -> new Ref(service.getId(), service.getServicename(), true)).toList();
        List<String> serviceIds = services.stream().map(Ref::id).toList();

        List<PlanEntry> entries = plan != null
                ? entityManager.createQuery(
                        "SELECT e FROM PlanEntry e JOIN FETCH e.plan p JOIN FETCH e.service LEFT JOIN FETCH e.participant WHERE p = :plan", PlanEntry.class)
                        .setParameter("plan", plan).getResultList()
                : entityManager.createQuery(
                        "SELECT e FROM PlanEntry e JOIN FETCH e.plan p JOIN FETCH e.service LEFT JOIN FETCH e.participant "
                                + "WHERE e.startTime >= :start AND e.startTime < :end AND (p.published = true OR :all = true)", PlanEntry.class)
                        .setParameter("start", period.from().atStartOfDay()).setParameter("end", period.to().plusDays(1).atStartOfDay())
                        .setParameter("all", !publishedOnly).getResultList();
        List<ServiceDate> serviceDates = plan != null
                ? entityManager.createQuery("SELECT d FROM ServiceDate d JOIN FETCH d.plan p JOIN FETCH d.service WHERE p = :plan", ServiceDate.class)
                        .setParameter("plan", plan).getResultList()
                : entityManager.createQuery(
                        "SELECT d FROM ServiceDate d JOIN FETCH d.plan p JOIN FETCH d.service "
                                + "WHERE d.date >= :from AND d.date < :until AND (p.published = true OR :all = true)", ServiceDate.class)
                        .setParameter("from", java.sql.Date.valueOf(period.from())).setParameter("until", java.sql.Date.valueOf(period.to().plusDays(1)))
                        .setParameter("all", !publishedOnly).getResultList();
        List<Participant> participants = entityManager.createQuery("SELECT p FROM Participant p", Participant.class).getResultList();
        Map<String, Long> availabilities = new HashMap<>();
        entityManager.createQuery(
                "SELECT a.participant.id, COUNT(a) FROM DateParticipantAvailability a WHERE a.date >= :from AND a.date < :until GROUP BY a.participant.id",
                Object[].class)
                .setParameter("from", java.sql.Date.valueOf(period.from())).setParameter("until", java.sql.Date.valueOf(period.to().plusDays(1)))
                .getResultList().forEach(row -> availabilities.put((String) row[0], (Long) row[1]));

        // per participant (by id; removed participants by the name kept on their entries)
        Map<String, Tally> tallies = new LinkedHashMap<>();
        participants.stream().filter(participant -> participant.getStatus() == Status.ACTIVE)
                .forEach(participant -> tallies.put(participant.getId(), new Tally(participant, null, serviceIds)));
        for (PlanEntry entry : entries) {
            String serviceId = entry.getService().getId();
            Participant participant = entry.getParticipant();
            String key = participant != null ? participant.getId() : "removed:" + entry.getParticipantName();
            tallies.computeIfAbsent(key, id -> new Tally(participant, entry.getParticipantName(), serviceIds)).add(serviceId, entry.getDate());
        }

        List<Tally> active = tallies.values().stream().filter(Tally::isActive).toList();
        Double average = active.isEmpty() ? null : StatisticsSupport.round(active.stream().mapToLong(tally -> tally.total).average().orElse(0));
        List<ScheduleParticipantRow> rows = tallies.values().stream()
                .map(tally -> tally.row(availabilities, average))
                .sorted(Comparator.comparingLong(ScheduleParticipantRow::total).reversed()
                        .thenComparing(ScheduleParticipantRow::name, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();

        return new ScheduleStatistics(period.from(), period.to(), publishedOnly, plan != null ? plan.getId() : null, services, entries.size(),
                active.size(), average, rows, plans(serviceDates, entries), planOptions());
    }

    /** Every plan for the selection of a single plan, newest first. */
    private List<SchedulePlanOption> planOptions() {
        return entityManager.createQuery("SELECT p FROM Plan p", Plan.class).getResultList().stream()
                .map(plan -> new SchedulePlanOption(plan.getId(), plan.getName(), plan.isPublished(), toLocalDate(plan.getDateFrom()),
                        toLocalDate(plan.getDateUntil())))
                .sorted(Comparator.comparing(SchedulePlanOption::from, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(SchedulePlanOption::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /** Required and assigned people of every service day of the period, per plan. */
    private static List<SchedulePlanRow> plans(List<ServiceDate> serviceDates, List<PlanEntry> entries) {
        Map<String, Long> assigned = new HashMap<>();
        entries.forEach(entry -> add(assigned, slot(entry.getPlan(), entry.getDate(), entry.getService().getId()), 1));
        Map<String, Plan> plans = new LinkedHashMap<>();
        Map<String, long[]> perPlan = new HashMap<>(); // service days, required, assigned
        for (ServiceDate serviceDate : serviceDates) {
            Plan plan = serviceDate.getPlan();
            plans.putIfAbsent(plan.getId(), plan);
            long required = serviceDate.getMandatoryAssignees();
            long present = assigned.getOrDefault(slot(plan, toLocalDate(serviceDate.getDate()), serviceDate.getService().getId()), 0L);
            long[] sums = perPlan.computeIfAbsent(plan.getId(), id -> new long[3]);
            sums[0]++;
            sums[1] += required;
            sums[2] += Math.min(present, required);
        }
        List<SchedulePlanRow> rows = new ArrayList<>();
        plans.values().forEach(plan -> {
            long[] sums = perPlan.get(plan.getId());
            rows.add(new SchedulePlanRow(plan.getId(), plan.getName(), plan.isPublished(), sums[0], sums[1], sums[2], sums[1] - sums[2]));
        });
        rows.sort(Comparator.comparing(SchedulePlanRow::name, String.CASE_INSENSITIVE_ORDER));
        return rows;
    }

    private static String slot(Plan plan, LocalDate date, String serviceId) {
        return plan.getId() + "|" + date + "|" + serviceId;
    }

    // java.sql.Date (as loaded from a DATE column) does not support toInstant()
    private static LocalDate toLocalDate(Date date) {
        if (date == null) {
            return null;
        }
        return date instanceof java.sql.Date sqlDate ? sqlDate.toLocalDate() : date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }

    /** Services of one participant (or of a removed one, by name). */
    private static final class Tally {
        private final Participant participant;
        private final String name;
        private final Map<String, Long> services;
        private long total;
        private LocalDate first;
        private LocalDate last;

        Tally(Participant participant, String name, List<String> serviceIds) {
            this.participant = participant;
            this.name = participant != null ? participant.getFullname() : name;
            this.services = zeros(serviceIds);
        }

        boolean isActive() {
            return participant != null && participant.getStatus() == Status.ACTIVE;
        }

        void add(String serviceId, LocalDate date) {
            StatisticsSupport.add(services, serviceId, 1);
            total++;
            first = first == null || date.isBefore(first) ? date : first;
            last = last == null || date.isAfter(last) ? date : last;
        }

        ScheduleParticipantRow row(Map<String, Long> availabilities, Double average) {
            String id = participant != null ? participant.getId() : null;
            return new ScheduleParticipantRow(id, name, isActive(), participant == null, total, services, first, last,
                    id != null ? availabilities.getOrDefault(id, 0L) : 0, isActive() && average != null ? StatisticsSupport.round(total - average) : null);
        }
    }
}
