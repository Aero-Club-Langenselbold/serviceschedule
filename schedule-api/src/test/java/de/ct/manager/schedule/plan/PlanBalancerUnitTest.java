package de.ct.manager.schedule.plan;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

import de.ct.manager.schedule.participant.DateParticipantAvailability;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.service.Service;
import de.ct.manager.schedule.service.ServiceDate;

/** The balancing after the generation, rule by rule (see {@link PlanBalancer}). */
class PlanBalancerUnitTest {

    private static final LocalDate D0 = LocalDate.of(2026, 5, 2);

    private final Plan plan = new Plan();
    private final Service service = service("Startleiter", 18);
    private final List<ServiceDate> serviceDates = new ArrayList<>();
    private final List<DateParticipantAvailability> availabilities = new ArrayList<>();
    private final List<PlanEntry> entries = new ArrayList<>();

    /** Day {@code n} of the plan, two weeks apart (outside the spacing of 8 days). */
    private static LocalDate day(int n) {
        return D0.plusWeeks(2L * n);
    }

    @Test
    void testAnEntryMovesToTheMemberWithFewerServices() {
        Participant many = member("many", 40, service);
        Participant none = member("none", 40, service);
        for (int i = 0; i < 4; i++) {
            entry(day(i), service, 1, many);
            available(many, day(i));
            available(none, day(i));
        }

        Assertions.assertThat(balance()).isEqualTo(2);

        Assertions.assertThat(countsByName()).containsExactlyInAnyOrderEntriesOf(Map.of("many", 2L, "none", 2L));
        // the earliest entries move first, so the order is fixed
        Assertions.assertThat(daysOf(none)).containsExactly(day(0), day(1));
    }

    @Test
    void testADifferenceOfOneStays() {
        Participant two = member("two", 40, service);
        Participant one = member("one", 40, service);
        entry(day(0), service, 1, two);
        entry(day(1), service, 1, two);
        entry(day(2), service, 1, one);
        for (int i = 0; i < 3; i++) {
            available(two, day(i));
            available(one, day(i));
        }

        Assertions.assertThat(balance()).isZero();
    }

    @Test
    void testOnlyMembersAvailableThatDayTakeOver() {
        Participant many = member("many", 40, service);
        Participant elsewhere = member("elsewhere", 40, service);
        for (int i = 0; i < 4; i++) {
            entry(day(i), service, 1, many);
            available(many, day(i));
        }
        available(elsewhere, day(5));

        Assertions.assertThat(balance()).isZero();
    }

    @Test
    void testWhoAskedForAnotherServiceThatDayIsOnlyAvailableForThatOne() {
        Service other = service("Windenfahrer", 18);
        Participant many = member("many", 40, service);
        Participant asked = member("asked", 40, service, other);
        for (int i = 0; i < 4; i++) {
            entry(day(i), service, 1, many);
            available(many, day(i));
            available(asked, day(i));
            requested(asked, day(i), other);
        }

        Assertions.assertThat(balance()).isZero();
    }

    @Test
    void testOnlyMembersWithTheServiceTakeOver() {
        Service other = service("Windenfahrer", 18);
        Participant many = member("many", 40, service);
        Participant otherService = member("other", 40, other);
        for (int i = 0; i < 4; i++) {
            entry(day(i), service, 1, many);
            available(many, day(i));
            available(otherService, day(i));
        }

        Assertions.assertThat(balance()).isZero();
    }

    @Test
    void testAServiceWithoutAutomaticAssignmentIsOnlyTakenWhenAskedFor() {
        Participant many = member("many", 40, service);
        Participant manual = member("manual", 40, service);
        manual.getParticipantServices().forEach(ps -> ps.setMaxAssignments(0)); // 0/0: only on request
        for (int i = 0; i < 4; i++) {
            entry(day(i), service, 1, many);
            available(many, day(i));
            available(manual, day(i));
        }
        Assertions.assertThat(balance()).isZero();

        requested(manual, day(3), service);
        Assertions.assertThat(balance()).isEqualTo(1);
        Assertions.assertThat(daysOf(manual)).containsExactly(day(3));
    }

    @Test
    void testTheMaximumOfServicesIsKept() {
        Participant many = member("many", 40, service);
        Participant limited = member("limited", 40, service);
        limited.getParticipantServices().forEach(ps -> ps.setMaxAssignments(1));
        for (int i = 0; i < 4; i++) {
            entry(day(i), service, 1, many);
            available(many, day(i));
            available(limited, day(i));
        }

        Assertions.assertThat(balance()).isEqualTo(1);
        Assertions.assertThat(daysOf(limited)).hasSize(1);
    }

    @Test
    void testServicesOfOneMemberStayAtLeast8DaysApart() {
        Participant many = member("many", 40, service);
        Participant none = member("none", 40, service);
        // weekly: 7 days apart
        for (int i = 0; i < 4; i++) {
            entry(D0.plusWeeks(i), service, 1, many);
            available(many, D0.plusWeeks(i));
            available(none, D0.plusWeeks(i));
        }

        // the spacing decides which entries move: both keep two weeks between their services
        Assertions.assertThat(balance()).isEqualTo(2);
        Assertions.assertThat(daysOf(none)).containsExactly(D0.plusWeeks(1), D0.plusWeeks(3));
        Assertions.assertThat(daysOf(many)).containsExactly(D0, D0.plusWeeks(2));
    }

    @Test
    void testAnEntrySomebodyAskedForStaysWithThem() {
        Participant many = member("many", 40, service);
        Participant none = member("none", 40, service);
        for (int i = 0; i < 4; i++) {
            entry(day(i), service, 1, many);
            available(none, day(i));
        }
        requested(many, day(0), service);
        requested(many, day(1), service);
        available(many, day(2));
        available(many, day(3));

        Assertions.assertThat(balance()).isEqualTo(2);
        Assertions.assertThat(daysOf(many)).containsExactly(day(0), day(1));
    }

    @Test
    void testNobodyBelowTheMinimumAgeTakesADateAlone() {
        Participant many = member("many", 40, service);
        Participant sixteen = member("sixteen", 16, service);
        for (int i = 0; i < 4; i++) {
            entry(day(i), service, 1, many);
            available(many, day(i));
            available(sixteen, day(i));
        }
        Assertions.assertThat(balance()).isZero();

        service.setMinimumAge(16);
        Assertions.assertThat(balance()).isEqualTo(2);
    }

    @Test
    void testTwoMembersBelowTheMinimumAgeAreNeverPaired() {
        Participant many = member("many", 40, service);
        Participant minor = member("minor", 15, service);
        Participant youngster = member("youngster", 14, service);
        entry(day(0), service, 2, many, minor);
        for (int i = 1; i < 4; i++) {
            entry(day(i), service, 1, many);
        }
        for (int i = 0; i < 4; i++) {
            available(many, day(i));
        }
        available(youngster, day(0));

        // only day 0 is open to the youngster, and there the minor would lose the companion
        Assertions.assertThat(balance()).isZero();

        Participant adult = member("adult", 30, service);
        available(adult, day(0));
        Assertions.assertThat(balance()).isEqualTo(1);
        Assertions.assertThat(daysOf(adult)).containsExactly(day(0));
    }

    @Test
    void testTheResultDoesNotDependOnTheOrderOfTheEntries() {
        Participant many = member("many", 40, service);
        Participant a = member("a", 40, service);
        Participant b = member("b", 40, service);
        for (int i = 0; i < 6; i++) {
            entry(day(i), service, 1, many);
            available(many, day(i));
            available(a, day(i));
            available(b, day(i));
        }
        List<PlanEntry> shuffled = new ArrayList<>(entries);
        Collections.reverse(shuffled);

        PlanBalancer.balance(shuffled, serviceDates, availabilities);

        Assertions.assertThat(countsByName()).containsExactlyInAnyOrderEntriesOf(Map.of("many", 2L, "a", 2L, "b", 2L));
        Assertions.assertThat(daysOf(a)).containsExactly(day(0), day(2));
        Assertions.assertThat(daysOf(b)).containsExactly(day(1), day(3));
        Assertions.assertThat(PlanBalancer.nextMove(entries, serviceDates, availabilities)).isEmpty();
    }

    private int balance() {
        return PlanBalancer.balance(entries, serviceDates, availabilities);
    }

    private Map<String, Long> countsByName() {
        return entries.stream().collect(Collectors.groupingBy(entry -> entry.getParticipant().getFirstname(), Collectors.counting()));
    }

    private List<LocalDate> daysOf(Participant participant) {
        return entries.stream()
            .filter(entry -> entry.getParticipant() == participant)
            .map(PlanEntry::getDate)
            .sorted()
            .toList();
    }

    private void entry(LocalDate day, Service service, int assignees, Participant... people) {
        serviceDates.add(new ServiceDate(toDate(day), service, assignees, LocalTime.of(10, 0), LocalTime.of(18, 0)));
        for (Participant participant : people) {
            PlanEntry entry = new PlanEntry();
            entry.setService(service);
            entry.setParticipant(participant);
            entry.setStartTime(day.atTime(10, 0));
            entry.setEndTime(day.atTime(18, 0));
            entries.add(entry);
        }
    }

    private void available(Participant participant, LocalDate day) {
        availabilities.add(new DateParticipantAvailability(toDate(day), null, participant, plan));
    }

    private void requested(Participant participant, LocalDate day, Service requested) {
        availabilities.add(new DateParticipantAvailability(toDate(day), requested, participant, plan));
    }

    private static Service service(String name, int minimumAge) {
        Service service = new Service();
        service.setServicename(name);
        service.setMinimumAge(minimumAge);
        return service;
    }

    private static Participant member(String name, int age, Service... services) {
        Participant participant = new Participant();
        participant.setFirstname(name);
        participant.setLastname("Test");
        participant.setEmail(name + "@test.de");
        participant.setDateOfBirth(toDate(D0.minusYears(age)));
        for (Service service : services) {
            participant.addService(service);
        }
        return participant;
    }

    private static Date toDate(LocalDate date) {
        return Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }
}
