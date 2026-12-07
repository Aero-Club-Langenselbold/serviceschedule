package de.ct.manager.schedule.plan;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import org.assertj.core.api.Assertions;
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
 * A date nobody may take (only members below the minimum age are available) stays unfilled, but the generation goes
 * on with the other dates instead of stopping there.
 */
@ExtendWith(MockitoExtension.class)
class PlanServiceUnassignableDateUnitTest {

    private static final LocalDate FIRST = LocalDate.of(2026, 5, 2);
    private static final LocalDate SECOND = LocalDate.of(2026, 5, 16);
    private static final LocalDate THIRD = LocalDate.of(2026, 5, 30);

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
    private final List<ServiceDate> serviceDates = new ArrayList<>();
    private final List<DateParticipantAvailability> availabilities = new ArrayList<>();

    @Test
    void testADateNobodyMayTakeDoesNotStopTheGeneration() {
        Service service = service("Startleiter", 18);
        // the unassignable date first: it is processed first among dates with as many candidates
        serviceDate(FIRST, service, 1);
        serviceDate(SECOND, service, 1);
        Participant minor = member("minor", FIRST.minusYears(15), service);
        Participant adult = member("adult", FIRST.minusYears(40), service);
        available(minor, FIRST, SECOND);
        available(adult, SECOND);

        Plan result = generate();

        Assertions.assertThat(result.getEntries()).singleElement().satisfies(entry -> {
            Assertions.assertThat(entry.getParticipant()).isEqualTo(adult);
            Assertions.assertThat(entry.getStartTime().toLocalDate()).isEqualTo(SECOND);
        });
    }

    @Test
    void testAHalfFilledDateDoesNotStopTheGeneration() {
        // two people needed, only minors available: one is assigned, nobody may join them
        Service pair = service("Startleiter", 18);
        Service single = service("Windenfahrer", 18);
        serviceDate(FIRST, pair, 2);
        serviceDate(SECOND, single, 1);
        serviceDate(THIRD, single, 1);
        Participant minor1 = member("minor1", FIRST.minusYears(15), pair);
        Participant minor2 = member("minor2", FIRST.minusYears(14), pair);
        available(minor1, FIRST);
        available(minor2, FIRST);
        // three candidates for each single date, so the date with two candidates is processed first
        for (int i = 0; i < 3; i++) {
            available(member("adult" + i, FIRST.minusYears(40), single), SECOND, THIRD);
        }

        Plan result = generate();

        Assertions.assertThat(result.getEntries()).filteredOn(entry -> entry.getService().equals(pair)).hasSize(1);
        Assertions.assertThat(result.getEntries()).filteredOn(entry -> entry.getService().equals(single))
            .extracting(entry -> entry.getStartTime().toLocalDate()).containsExactlyInAnyOrder(SECOND, THIRD);
    }

    private Plan generate() {
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(planRepository.save(any(Plan.class))).thenAnswer(i -> i.getArgument(0));
        when(serviceDateRepository.findByPlan(plan)).thenReturn(Optional.of(serviceDates));
        when(dateParticipantAvailabilityRepository.findByPlan(plan)).thenReturn(Optional.of(availabilities));

        return planService.generatePlan(plan.getId());
    }

    private static Service service(String name, int minimumAge) {
        Service service = new Service();
        service.setServicename(name);
        service.setMinimumAge(minimumAge);
        return service;
    }

    private void serviceDate(LocalDate date, Service service, int assignees) {
        serviceDates.add(new ServiceDate(toDate(date), service, assignees, LocalTime.of(10, 0), LocalTime.of(18, 0)));
    }

    private static Participant member(String name, LocalDate dateOfBirth, Service... services) {
        Participant participant = new Participant();
        participant.setFirstname(name);
        participant.setLastname("Test");
        participant.setEmail(name + "@test.de");
        participant.setDateOfBirth(toDate(dateOfBirth));
        for (Service service : services) {
            participant.addService(service);
        }
        return participant;
    }

    private void available(Participant participant, LocalDate... dates) {
        for (LocalDate date : dates) {
            availabilities.add(new DateParticipantAvailability(toDate(date), null, participant, plan));
        }
    }

    private static Date toDate(LocalDate date) {
        return Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }
}
