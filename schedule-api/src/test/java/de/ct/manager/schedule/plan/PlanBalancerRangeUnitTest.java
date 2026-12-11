package de.ct.manager.schedule.plan;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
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

/**
 * The balancing per kind of service with the range of each member (see {@link PlanBalancer}): even within each kind,
 * minimum first, maximum kept (also with requests), chains, history for the services left over, spacing last.
 */
class PlanBalancerRangeUnitTest {

    private static final LocalDate D0 = LocalDate.of(2026, 5, 2);

    private final Plan plan = new Plan();
    private final Service service = service("Startleiter");
    private final Service other = service("Windenfahrer");
    private final List<ServiceDate> serviceDates = new ArrayList<>();
    private final List<DateParticipantAvailability> availabilities = new ArrayList<>();
    private final List<PlanEntry> entries = new ArrayList<>();

    /** Day {@code n} of the plan, two weeks apart (outside the spacing of 8 days). */
    private static LocalDate day(int n) {
        return D0.plusWeeks(2L * n);
    }

    @Test
    void testARangeOf3To5GivesEverybody4() {
        List<Participant> members = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            members.add(member("m" + i, 3, 5, service));
        }
        // 40 dates: the first member got 5, the second 3, the rest as the greedy assignment left them
        int[] greedy = {5, 3, 6, 2, 4, 4, 5, 3, 4, 4};
        int n = 0;
        for (int i = 0; i < members.size(); i++) {
            for (int k = 0; k < greedy[i]; k++, n++) {
                entry(day(n), service, 1, members.get(i));
            }
        }
        for (int d = 0; d < n; d++) {
            for (Participant member : members) {
                available(member, day(d));
            }
        }

        balance();

        Assertions.assertThat(countsByName(service).values()).hasSize(10).containsOnly(4L);
        assertNoMoveLeft();
    }

    @Test
    void testFiveAndThreeOfTheSameKindAreEvenedOut() {
        Participant five = member("five", 3, 5, service);
        Participant three = member("three", 3, 5, service);
        for (int i = 0; i < 8; i++) {
            entry(day(i), service, 1, i < 5 ? five : three);
            available(five, day(i));
            available(three, day(i));
        }

        Assertions.assertThat(balance()).isEqualTo(1);
        Assertions.assertThat(countsByName(service)).containsExactlyInAnyOrderEntriesOf(Map.of("five", 4L, "three", 4L));
    }

    @Test
    void testEveryKindOfServiceIsEvenedOutOnItsOwn() {
        // the same number of services in total (4 each), but 3:1 and 1:3 per kind
        Participant a = member("a", 0, null, service, other);
        Participant b = member("b", 0, null, service, other);
        for (int i = 0; i < 4; i++) {
            entry(day(i), service, 1, i < 3 ? a : b);
            entry(day(i).plusDays(1), other, 1, i < 3 ? b : a);
            for (Participant member : List.of(a, b)) {
                available(member, day(i));
                available(member, day(i).plusDays(1));
            }
        }

        balance();

        Assertions.assertThat(countsByName(service)).containsExactlyInAnyOrderEntriesOf(Map.of("a", 2L, "b", 2L));
        Assertions.assertThat(countsByName(other)).containsExactlyInAnyOrderEntriesOf(Map.of("a", 2L, "b", 2L));
    }

    @Test
    void testAnEntryIsHandedOnThroughAChainOfMembers() {
        Participant many = member("many", 0, null, service);
        Participant middle = member("middle", 0, null, service);
        Participant late = member("late", 0, null, service);
        // many: days 0-2 (3), middle: days 3-4 (2), late: day 5 (1); late is also available on day 3, middle on day 0
        for (int i = 0; i < 6; i++) {
            Participant holder = i < 3 ? many : i < 5 ? middle : late;
            entry(day(i), service, 1, holder);
            available(holder, day(i));
        }
        available(middle, day(0));
        available(late, day(3));
        // no single move helps (many -> middle 2:3, middle -> late 1:2, many -> late not available): one chain
        Assertions.assertThat(balance()).isEqualTo(1);

        Assertions.assertThat(countsByName(service)).containsExactlyInAnyOrderEntriesOf(Map.of("many", 2L, "middle", 2L, "late", 2L));
        Assertions.assertThat(daysOf(late)).containsExactly(day(3), day(5));
        Assertions.assertThat(daysOf(middle)).containsExactly(day(0), day(4));
        Assertions.assertThat(daysOf(many)).containsExactly(day(1), day(2));
    }

    @Test
    void testAnEvenDistributionComesBeforeTheSpacing() {
        Participant many = member("many", 0, null, service);
        Participant weekend = member("weekend", 0, null, service);
        // weekend has a service on Sunday and is only available on the Saturday before besides
        entry(D0, service, 1, many);
        entry(D0.plusDays(1), service, 1, weekend);
        entry(day(2), service, 1, many);
        entry(day(4), service, 1, many);
        available(many, D0);
        available(many, day(2));
        available(many, day(4));
        available(weekend, D0);
        available(weekend, D0.plusDays(1));

        Assertions.assertThat(balance()).isEqualTo(1);

        // two services on successive days, but 2:2 instead of 3:1
        Assertions.assertThat(daysOf(weekend)).containsExactly(D0, D0.plusDays(1));
    }

    @Test
    void testNobodyGetsTwoServicesOnOneDay() {
        Participant many = member("many", 0, null, service, other);
        Participant busy = member("busy", 0, null, service, other);
        // busy does the other service on the only day they could take over
        for (int i = 0; i < 3; i++) {
            entry(day(i), service, 1, many);
            available(many, day(i));
        }
        entry(D0, other, 1, busy);
        available(busy, D0);

        Assertions.assertThat(balance()).isZero();
    }

    @Test
    void testTheSpacingDecidesBetweenEquallyEvenPlans() {
        Participant a = member("a", 0, null, service);
        Participant b = member("b", 0, null, service);
        // a: Saturday and Sunday of the first weekend, b: two weekends later; both available everywhere
        LocalDate[] days = {D0, D0.plusDays(1), D0.plusWeeks(2), D0.plusWeeks(2).plusDays(1)};
        for (int i = 0; i < days.length; i++) {
            entry(days[i], service, 1, i < 2 ? a : b);
            available(a, days[i]);
            available(b, days[i]);
        }

        Assertions.assertThat(balance()).isEqualTo(1);

        // one swap: each serves once per weekend
        Assertions.assertThat(daysOf(a)).hasSize(2).doesNotContainSequence(D0, D0.plusDays(1));
        Assertions.assertThat(daysOf(b)).hasSize(2);
        assertNoMoveLeft();
    }

    @Test
    void testTheMinimumComesBeforeAnEvenDistribution() {
        Participant needs = member("needs", 4, 5, service);
        Participant free = member("free", 0, 5, service);
        for (int i = 0; i < 6; i++) {
            entry(day(i), service, 1, i < 3 ? needs : free);
            available(needs, day(i));
            available(free, day(i));
        }

        balance();

        Assertions.assertThat(countsByName(service)).containsExactlyInAnyOrderEntriesOf(Map.of("needs", 4L, "free", 2L));
    }

    @Test
    void testDifferentRangesGetTheSameNumberAsFarAsTheMaximumAllows() {
        Participant small = member("small", 0, 2, service);
        Participant b = member("b", 0, null, service);
        Participant c = member("c", 0, null, service);
        for (int i = 0; i < 9; i++) {
            entry(day(i), service, 1, b);
            for (Participant member : List.of(small, b, c)) {
                available(member, day(i));
            }
        }

        balance();

        Map<String, Long> counts = countsByName(service);
        Assertions.assertThat(counts.get("small")).isEqualTo(2L);
        Assertions.assertThat(counts.get("b") + counts.get("c")).isEqualTo(7L);
        Assertions.assertThat(Math.abs(counts.get("b") - counts.get("c"))).isEqualTo(1L);
    }

    @Test
    void testOnlyOnRequestTakesOnlyTheRequestedDates() {
        Participant many = member("many", 0, null, service);
        Participant manual = member("manual", 0, 0, service);
        for (int i = 0; i < 6; i++) {
            entry(day(i), service, 1, many);
            available(many, day(i));
            available(manual, day(i));
        }
        requested(manual, day(1), service);
        requested(manual, day(4), service);

        balance();

        // 3:3 would be even, but 0/0 takes only what was asked for
        Assertions.assertThat(daysOf(manual)).containsExactly(day(1), day(4));
    }

    @Test
    void testARequestNeverExceedsTheMaximum() {
        Participant many = member("many", 0, null, service);
        Participant limited = member("limited", 0, 1, service);
        entry(day(0), service, 1, limited);
        available(limited, day(0));
        for (int i = 1; i < 4; i++) {
            entry(day(i), service, 1, many);
            available(many, day(i));
            requested(limited, day(i), service);
        }

        Assertions.assertThat(balance()).isZero();
        Assertions.assertThat(daysOf(limited)).containsExactly(day(0));
    }

    @Test
    void testFewerServicesBeforeGetTheServiceLeftOver() {
        Participant often = member("often", 0, null, service);
        Participant seldom = member("seldom", 0, null, service);
        for (int i = 0; i < 3; i++) {
            entry(day(i), service, 1, i < 2 ? often : seldom);
            available(often, day(i));
            available(seldom, day(i));
        }
        // without history a difference of one stays
        Assertions.assertThat(PlanBalancer.nextMove(entries, serviceDates, availabilities)).isEmpty();

        PlanHistory history = new PlanHistory(Map.of(often.getId(), 4.0, seldom.getId(), 1.5));
        Assertions.assertThat(PlanBalancer.balance(entries, serviceDates, availabilities, history)).isEqualTo(1);

        Assertions.assertThat(countsByName(service)).containsExactlyInAnyOrderEntriesOf(Map.of("often", 1L, "seldom", 2L));
        Assertions.assertThat(PlanBalancer.nextMove(entries, serviceDates, availabilities, history)).isEmpty();
    }

    @Test
    void testTheHistoryNeverOutweighsAnEvenDistribution() {
        Participant often = member("often", 0, null, service);
        Participant seldom = member("seldom", 0, null, service);
        for (int i = 0; i < 4; i++) {
            entry(day(i), service, 1, i < 2 ? often : seldom);
            available(often, day(i));
            available(seldom, day(i));
        }
        PlanHistory history = new PlanHistory(Map.of(often.getId(), 10.0, seldom.getId(), 0.0));

        Assertions.assertThat(PlanBalancer.balance(entries, serviceDates, availabilities, history)).isZero();
        Assertions.assertThat(countsByName(service)).containsExactlyInAnyOrderEntriesOf(Map.of("often", 2L, "seldom", 2L));
    }

    private int balance() {
        return PlanBalancer.balance(entries, serviceDates, availabilities);
    }

    private void assertNoMoveLeft() {
        Assertions.assertThat(PlanBalancer.nextMove(entries, serviceDates, availabilities)).isEmpty();
    }

    private Map<String, Long> countsByName(Service kind) {
        return entries.stream()
            .filter(entry -> entry.getService() == kind)
            .collect(Collectors.groupingBy(entry -> entry.getParticipant().getFirstname(), Collectors.counting()));
    }

    private List<LocalDate> daysOf(Participant participant) {
        return entries.stream()
            .filter(entry -> entry.getParticipant() == participant)
            .map(PlanEntry::getDate)
            .sorted()
            .toList();
    }

    private void entry(LocalDate day, Service kind, int assignees, Participant... people) {
        serviceDates.add(new ServiceDate(toDate(day), kind, assignees, LocalTime.of(10, 0), LocalTime.of(18, 0)));
        for (Participant participant : people) {
            PlanEntry entry = new PlanEntry();
            entry.setService(kind);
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

    private static Service service(String name) {
        Service service = new Service();
        service.setServicename(name);
        service.setMinimumAge(18);
        return service;
    }

    /** An adult member with the services, each with the range {@code min}–{@code max} ({@code null} = no limit). */
    private static Participant member(String name, int min, Integer max, Service... services) {
        Participant participant = new Participant();
        participant.setFirstname(name);
        participant.setLastname("Test");
        participant.setEmail(name + "@test.de");
        participant.setDateOfBirth(toDate(D0.minusYears(40)));
        for (Service service : services) {
            participant.addService(service, min, max);
        }
        return participant;
    }

    private static Date toDate(LocalDate date) {
        return Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }
}
