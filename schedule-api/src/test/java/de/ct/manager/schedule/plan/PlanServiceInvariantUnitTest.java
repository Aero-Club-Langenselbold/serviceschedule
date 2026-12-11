package de.ct.manager.schedule.plan;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.stream.Collectors;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.data.util.Pair;

import de.ct.manager.schedule.participant.DateParticipantAvailability;
import de.ct.manager.schedule.participant.DateParticipantAvailabilityRepository;
import de.ct.manager.schedule.participant.MemberStatusService;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.service.Service;
import de.ct.manager.schedule.service.ServiceDate;
import de.ct.manager.schedule.service.ServiceDateRepository;
import de.ct.manager.schedule.service.ServiceRepository;

/**
 * Rules every generated plan keeps, checked on many random (but fixed by seed, so reproducible) clubs: never more
 * people on a date than it needs, nobody twice on one day, every entry has a participant who was available, and the
 * balancing ({@link PlanBalancer}) left no move.
 */
class PlanServiceInvariantUnitTest {

    private static final LocalDate START = LocalDate.of(2026, 4, 4); // a Saturday

    static List<Long> seeds() {
        List<Long> seeds = new ArrayList<>();
        for (long seed = 0; seed < 300; seed++) {
            seeds.add(seed);
        }
        return seeds;
    }

    @ParameterizedTest
    @MethodSource("seeds")
    void testTheGeneratedPlanKeepsTheRules(long seed) {
        Random random = new Random(seed);
        Plan plan = new Plan();

        List<Service> services = new ArrayList<>();
        for (int i = 0, count = 1 + random.nextInt(3); i < count; i++) {
            Service service = new Service();
            service.setServicename("Service " + i);
            service.setMinimumAge(14 + random.nextInt(5));
            services.add(service);
        }

        // every weekend day for some weeks, each service with 1 to 3 people
        List<LocalDate> days = new ArrayList<>();
        for (int week = 0, weeks = 4 + random.nextInt(10); week < weeks; week++) {
            days.add(START.plusWeeks(week));
            days.add(START.plusWeeks(week).plusDays(1));
        }
        List<ServiceDate> serviceDates = new ArrayList<>();
        for (LocalDate day : days) {
            for (Service service : services) {
                if (random.nextInt(4) > 0) {
                    serviceDates.add(new ServiceDate(toDate(day), service, 1 + random.nextInt(3), LocalTime.of(9, 0), LocalTime.of(17, 0)));
                }
            }
        }
        Assertions.assertThat(serviceDates).isNotEmpty();

        List<DateParticipantAvailability> availabilities = new ArrayList<>();
        for (int i = 0, count = 3 + random.nextInt(20); i < count; i++) {
            Participant participant = new Participant();
            participant.setFirstname("P" + i);
            participant.setLastname("Seed" + seed);
            participant.setEmail("p" + i + "@test.de");
            participant.setDateOfBirth(toDate(START.minusYears(12 + random.nextInt(50)).minusDays(random.nextInt(365))));
            int max = random.nextInt(4) == 0 ? 1 + random.nextInt(4) : 0;
            int min = random.nextInt(3);
            List<Service> own = new ArrayList<>(services);
            Collections.shuffle(own, random);
            // the former limits of the member, now per kind of service (no maximum = no limit, never below the minimum)
            own.subList(0, 1 + random.nextInt(own.size()))
                .forEach(service -> participant.addService(service, min, max == 0 ? null : Math.max(min, max)));
            if (i % 7 == 6) {
                // some members only on request (0/0) for their first service; no random draw, the clubs stay the same
                participant.getParticipantServices().get(0).setMinAssignments(0);
                participant.getParticipantServices().get(0).setMaxAssignments(0);
            }

            List<Service> participantServices = participant.getServices();
            for (LocalDate day : days) {
                int answer = random.nextInt(10);
                if (answer < 5) {
                    availabilities.add(new DateParticipantAvailability(toDate(day), null, participant, plan));
                } else if (answer == 5) {
                    Service requested = participantServices.get(random.nextInt(participantServices.size()));
                    availabilities.add(new DateParticipantAvailability(toDate(day), requested, participant, plan));
                }
            }
        }

        Plan result = generate(plan, serviceDates, availabilities);

        Map<Pair<LocalDate, String>, Integer> required = serviceDates.stream().collect(Collectors.toMap(
            sd -> Pair.of(toLocalDate(sd.getDate()), sd.getService().getId()), ServiceDate::getMandatoryAssignees));
        Map<Pair<LocalDate, String>, Long> assigned = result.getEntries().stream().collect(Collectors.groupingBy(
            entry -> Pair.of(entry.getStartTime().toLocalDate(), entry.getService().getId()), Collectors.counting()));
        assigned.forEach((key, count) -> Assertions.assertThat(count)
            .as("seed %d: people on %s", seed, key).isLessThanOrEqualTo(required.get(key)));

        Assertions.assertThat(result.getEntries()).as("seed %d: entries without participant", seed)
            .allSatisfy(entry -> Assertions.assertThat(entry.getParticipant()).isNotNull());

        // every entry: the member has the service and was available that day (or asked for this very service)
        java.util.Set<String> plain = new java.util.HashSet<>();
        java.util.Set<String> requestedDay = new java.util.HashSet<>();
        java.util.Set<String> requests = new java.util.HashSet<>();
        for (DateParticipantAvailability dpa : availabilities) {
            String day = dpa.getParticipant().getId() + "|" + toLocalDate(dpa.getDate());
            if (dpa.getRequestedService() == null) {
                plain.add(day);
            } else {
                requestedDay.add(day);
                requests.add(day + "|" + dpa.getRequestedService().getId());
            }
        }
        Assertions.assertThat(result.getEntries()).as("seed %d: entries of members not available", seed).allSatisfy(entry -> {
            String day = entry.getParticipant().getId() + "|" + entry.getStartTime().toLocalDate();
            Assertions.assertThat(entry.getParticipant().getServices()).contains(entry.getService());
            Assertions.assertThat(requests.contains(day + "|" + entry.getService().getId())
                || (plain.contains(day) && !requestedDay.contains(day))).isTrue();
        });

        // balanced: no member has two services more than somebody who could take one of them over
        Assertions.assertThat(PlanBalancer.nextMove(new ArrayList<>(result.getEntries()), serviceDates, availabilities))
            .as("seed %d: balancing left a move", seed).isEmpty();

        // the range per kind of service: never above the maximum (also not by requests), 0/0 only on request
        Map<Pair<String, String>, Long> perKind = result.getEntries().stream().collect(Collectors.groupingBy(
            entry -> Pair.of(entry.getParticipant().getId(), entry.getService().getId()), Collectors.counting()));
        Assertions.assertThat(result.getEntries()).as("seed %d: range of services", seed).allSatisfy(entry -> {
            var setting = entry.getParticipant().serviceSetting(entry.getService()).orElseThrow();
            long count = perKind.get(Pair.of(entry.getParticipant().getId(), entry.getService().getId()));
            if (setting.isAutoAssign() && setting.getMaxAssignments() != null) {
                Assertions.assertThat(count).isLessThanOrEqualTo(setting.getMaxAssignments());
            }
            if (!setting.isAutoAssign()) {
                Assertions.assertThat(requests).contains(entry.getParticipant().getId() + "|" + entry.getStartTime().toLocalDate() + "|" + entry.getService().getId());
            }
        });

        Map<Pair<LocalDate, String>, Long> perDay = result.getEntries().stream().collect(Collectors.groupingBy(
            entry -> Pair.of(entry.getStartTime().toLocalDate(), entry.getParticipant().getId()), Collectors.counting()));
        perDay.forEach((key, count) -> Assertions.assertThat(count)
            .as("seed %d: services of one participant on %s", seed, key).isEqualTo(1L));
    }

    private static Plan generate(Plan plan, List<ServiceDate> serviceDates, List<DateParticipantAvailability> availabilities) {
        PlanRepository planRepository = mock(PlanRepository.class);
        ServiceDateRepository serviceDateRepository = mock(ServiceDateRepository.class);
        DateParticipantAvailabilityRepository availabilityRepository = mock(DateParticipantAvailabilityRepository.class);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(planRepository.save(any(Plan.class))).thenAnswer(i -> i.getArgument(0));
        when(serviceDateRepository.findByPlan(plan)).thenReturn(Optional.of(serviceDates));
        when(availabilityRepository.findByPlan(plan)).thenReturn(Optional.of(availabilities));

        PlanService planService = new PlanService(planRepository, serviceDateRepository, availabilityRepository,
            mock(ServiceRepository.class), mock(ParticipantRepository.class), mock(MemberStatusService.class));
        return planService.generatePlan(plan.getId());
    }

    private static Date toDate(LocalDate date) {
        return Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }

    private static LocalDate toLocalDate(Date date) {
        return date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }
}
