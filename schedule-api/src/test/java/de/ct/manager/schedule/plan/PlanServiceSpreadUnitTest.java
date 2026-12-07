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
 * Between members with as many services, the generation picks the one whose services are farthest from the date.
 */
@ExtendWith(MockitoExtension.class)
class PlanServiceSpreadUnitTest {

    private static final LocalDate EARLY = LocalDate.of(2026, 3, 7);
    // two weeks before TARGET, outside the threshold of 8 days
    private static final LocalDate CLOSE = LocalDate.of(2026, 5, 2);
    private static final LocalDate TARGET = LocalDate.of(2026, 5, 16);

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
    void testTheMemberWhoseServiceIsFartherAwayGetsTheDate() {
        assertTargetGoesToEarly(true);
    }

    @Test
    void testTheResultDoesNotDependOnTheOrderOfTheMembers() {
        assertTargetGoesToEarly(false);
    }

    /**
     * Two members with one service each before TARGET (one on EARLY, one on CLOSE, each the only candidate of its
     * date, so they are processed first); both are available on TARGET.
     */
    private void assertTargetGoesToEarly(boolean earlyFirst) {
        Service service = service("Startleiter", 18);
        serviceDate(EARLY, service, 1);
        serviceDate(CLOSE, service, 1);
        serviceDate(TARGET, service, 1);
        Participant early = member("early", EARLY.minusYears(40), service);
        Participant close = member("close", EARLY.minusYears(40), service);
        if (earlyFirst) {
            available(early, EARLY, TARGET);
            available(close, CLOSE, TARGET);
        } else {
            available(close, CLOSE, TARGET);
            available(early, EARLY, TARGET);
        }

        Plan result = generate();

        Assertions.assertThat(result.getEntries()).hasSize(3);
        Assertions.assertThat(result.getEntries())
            .filteredOn(entry -> entry.getStartTime().toLocalDate().equals(TARGET))
            .singleElement()
            .extracting(PlanEntry::getParticipant)
            .isEqualTo(early);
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
