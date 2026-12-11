package de.ct.manager.schedule.plan;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
 * The whole generation (greedy assignment and balancing) with the range of services per member and kind of service,
 * requests and the history of earlier plans.
 */
@ExtendWith(MockitoExtension.class)
class PlanServiceAssignmentRangeUnitTest {

    private static final LocalDate D0 = LocalDate.of(2026, 4, 4);

    @Mock
    PlanRepository planRepository;

    @Mock
    ServiceRepository serviceRepository;

    @Mock
    ServiceDateRepository serviceDateRepository;

    @Mock
    DateParticipantAvailabilityRepository dateParticipantAvailabilityRepository;

    @Mock
    ParticipantRepository participantRepository;

    @Mock
    MemberStatusService memberStatusService;

    @InjectMocks
    PlanService planService;

    private final Plan plan = new Plan();
    private final Service service = service("Startleiter");
    private final List<ServiceDate> serviceDates = new ArrayList<>();
    private final List<DateParticipantAvailability> availabilities = new ArrayList<>();

    @BeforeEach
    void setUp() {
        plan.setDateFrom(toDate(D0));
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(planRepository.save(any(Plan.class))).thenAnswer(i -> i.getArgument(0));
        when(serviceDateRepository.findByPlan(plan)).thenReturn(Optional.of(serviceDates));
        when(dateParticipantAvailabilityRepository.findByPlan(plan)).thenReturn(Optional.of(availabilities));
        lenient().when(memberStatusService.rules()).thenReturn(null);
    }

    /** Day {@code n}, two weeks apart. */
    private static LocalDate day(int n) {
        return D0.plusWeeks(2L * n);
    }

    @Test
    void testARangeOf3To5GivesEverybody4() {
        List<Participant> members = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            members.add(member("m" + i, 3, 5));
        }
        for (int d = 0; d < 40; d++) {
            date(day(d), 1);
            for (Participant member : members) {
                available(member, d);
            }
        }

        Assertions.assertThat(counts(generate()).values()).hasSize(10).containsOnly(4L);
    }

    @Test
    void testEvenAlsoWhenTheDatesDoNotDivideEvenly() {
        List<Participant> members = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            members.add(member("m" + i, 0, null));
        }
        for (int d = 0; d < 10; d++) {
            date(day(d), 1);
            for (Participant member : members) {
                available(member, d);
            }
        }

        Assertions.assertThat(counts(generate()).values()).containsExactlyInAnyOrder(2L, 2L, 3L, 3L);
    }

    @Test
    void testRequestsNeverExceedTheMaximum() {
        Participant asks = member("asks", 0, 2);
        Participant other = member("other", 0, null);
        for (int d = 0; d < 6; d++) {
            date(day(d), 1);
            requested(asks, d);
            available(other, d);
        }

        Map<String, Long> counts = counts(generate());

        // asked for 6, the maximum is 2: the other dates go to the other member
        Assertions.assertThat(counts).containsEntry("asks", 2L).containsEntry("other", 4L);
    }

    @Test
    void testOnlyOnRequestGetsEveryRequestedDateButNothingElse() {
        Participant manual = member("manual", 0, 0);
        Participant other = member("other", 0, null);
        for (int d = 0; d < 6; d++) {
            date(day(d), 1);
            available(other, d);
        }
        for (int d = 0; d < 4; d++) {
            requested(manual, d);
        }
        available(manual, 5);

        Plan result = generate();

        // 0/0 has no maximum for requests; available on day 5, but not assigned automatically
        Assertions.assertThat(daysOf(result, "manual")).containsExactly(day(0), day(1), day(2), day(3));
        Assertions.assertThat(daysOf(result, "other")).containsExactly(day(4), day(5));
    }

    @Test
    void testOnlyOnRequestStaysEmptyEvenWhenADateRemainsUnfilled() {
        Participant manual = member("manual", 0, 0);
        date(day(0), 1);
        available(manual, 0);

        Assertions.assertThat(generate().getEntries()).isEmpty();
    }

    @Test
    void testTheMaximumIsPerKindOfService() {
        Service other = service("Windenfahrer");
        Participant both = new Participant();
        both.setFirstname("both");
        both.setLastname("Test");
        both.setEmail("both@test.de");
        both.setDateOfBirth(toDate(D0.minusYears(40)));
        both.addService(service, 0, 1);
        both.addService(other, 0, null);
        for (int d = 0; d < 4; d++) {
            date(day(d), 1);
            serviceDates.add(new ServiceDate(toDate(day(d).plusWeeks(1)), other, 1, LocalTime.of(9, 0), LocalTime.of(17, 0)));
            available(both, d);
            availabilities.add(new DateParticipantAvailability(toDate(day(d).plusWeeks(1)), null, both, plan));
        }

        Map<String, Long> perKind = generate().getEntries().stream()
            .collect(Collectors.groupingBy(entry -> entry.getService().getServicename(), Collectors.counting()));

        Assertions.assertThat(perKind).containsEntry("Startleiter", 1L).containsEntry("Windenfahrer", 4L);
    }

    @Test
    void testMembersWithFewerServicesBeforeGetTheServiceLeftOver() {
        Participant often = member("often", 0, null);
        Participant seldom = member("seldom", 0, null);
        for (int d = 0; d < 3; d++) {
            date(day(d), 1);
            available(often, d);
            available(seldom, d);
        }
        // earlier plans: often 4 services in 1 plan, seldom 1 service in 2 plans
        when(planRepository.findHistoryEntries(eq(plan), any(Date.class))).thenReturn(List.of(
            new PlanHistory.Row(often.getId(), "p1"), new PlanHistory.Row(often.getId(), "p1"),
            new PlanHistory.Row(often.getId(), "p1"), new PlanHistory.Row(often.getId(), "p1"),
            new PlanHistory.Row(seldom.getId(), "p1")));
        when(planRepository.findHistoryAnswers(eq(plan), any(Date.class))).thenReturn(List.of(
            new PlanHistory.Row(seldom.getId(), "p2")));

        Assertions.assertThat(counts(generate())).containsExactlyInAnyOrderEntriesOf(Map.of("often", 1L, "seldom", 2L));
    }

    @Test
    void testTheHistoryOnlyComparesPlansBeforeThisOne() {
        member("a", 0, null);
        date(day(0), 1);

        generate();

        org.mockito.Mockito.verify(planRepository).findHistoryEntries(plan, toDate(D0));
        org.mockito.Mockito.verify(planRepository).findHistoryAnswers(plan, toDate(D0));
    }

    private Plan generate() {
        return planService.generatePlan(plan.getId());
    }

    private static Map<String, Long> counts(Plan result) {
        return result.getEntries().stream().collect(Collectors.groupingBy(entry -> entry.getParticipant().getFirstname(), Collectors.counting()));
    }

    private static List<LocalDate> daysOf(Plan result, String name) {
        return result.getEntries().stream()
            .filter(entry -> entry.getParticipant().getFirstname().equals(name))
            .map(PlanEntry::getDate)
            .sorted()
            .toList();
    }

    private void date(LocalDate day, int assignees) {
        serviceDates.add(new ServiceDate(toDate(day), service, assignees, LocalTime.of(9, 0), LocalTime.of(17, 0)));
    }

    private void available(Participant participant, int d) {
        availabilities.add(new DateParticipantAvailability(toDate(day(d)), null, participant, plan));
    }

    private void requested(Participant participant, int d) {
        availabilities.add(new DateParticipantAvailability(toDate(day(d)), service, participant, plan));
    }

    private Participant member(String name, int min, Integer max) {
        Participant participant = new Participant();
        participant.setFirstname(name);
        participant.setLastname("Test");
        participant.setEmail(name + "@test.de");
        participant.setDateOfBirth(toDate(D0.minusYears(40)));
        participant.addService(service, min, max);
        return participant;
    }

    private static Service service(String name) {
        Service service = new Service();
        service.setServicename(name);
        service.setMinimumAge(18);
        return service;
    }

    private static Date toDate(LocalDate date) {
        return Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }
}
