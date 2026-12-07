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
 * The minimum age of a service in the plan generation: from it a member serves alone and accompanies younger members,
 * who are only assigned to dates with at least two people. The age counts on the day of the service.
 */
@ExtendWith(MockitoExtension.class)
class PlanServiceMinimumAgeUnitTest {

    private static final LocalDate FIRST = LocalDate.of(2026, 5, 2);
    // two weeks later, outside the threshold of 8 days between two services of one member
    private static final LocalDate SECOND = LocalDate.of(2026, 5, 16);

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
    void testNewServicesDefaultToTheFormerAgeOf18() {
        Assertions.assertThat(new Service().getMinimumAge()).isEqualTo(18);
    }

    @Test
    void testAMemberOfTheMinimumAgeServesAlone() {
        Service service = service("Startleiter", 16);
        serviceDate(FIRST, service, 1);
        Participant sixteen = member("sixteen", FIRST.minusYears(16), service);
        available(sixteen, FIRST);

        Plan result = generate();

        Assertions.assertThat(result.getEntries()).extracting(PlanEntry::getParticipant).containsExactly(sixteen);
    }

    @Test
    void testAMemberBelowTheMinimumAgeNeverServesAlone() {
        Service service = service("Startleiter", 16);
        serviceDate(FIRST, service, 1);
        Participant fifteen = member("fifteen", FIRST.minusYears(16).plusDays(1), service);
        available(fifteen, FIRST);

        Assertions.assertThat(generate().getEntries()).isEmpty();
    }

    @Test
    void testTheDefaultOf18KeepsMinorsFromServingAlone() {
        Service service = service("Startleiter", Service.DEFAULT_MINIMUM_AGE);
        serviceDate(FIRST, service, 1);
        Participant seventeen = member("seventeen", FIRST.minusYears(18).plusDays(1), service);
        available(seventeen, FIRST);

        Assertions.assertThat(generate().getEntries()).isEmpty();
    }

    @Test
    void testAMinimumAgeOf0LetsEverybodyServeAlone() {
        Service service = service("Kuchendienst", 0);
        serviceDate(FIRST, service, 1);
        Participant ten = member("ten", FIRST.minusYears(10), service);
        available(ten, FIRST);

        Assertions.assertThat(generate().getEntries()).extracting(PlanEntry::getParticipant).containsExactly(ten);
    }

    @Test
    void testTheMinimumAgeCountsOnTheDayOfTheService() {
        Service service = service("Startleiter", 16);
        // the later date first: a date nobody may take ends the generation (it is processed first among equals)
        serviceDate(SECOND, service, 1);
        serviceDate(FIRST, service, 1);
        // turns 16 between both dates
        Participant birthday = member("birthday", FIRST.plusDays(7).minusYears(16), service);
        available(birthday, FIRST, SECOND);

        Plan result = generate();

        Assertions.assertThat(result.getEntries()).hasSize(1);
        PlanEntry entry = result.getEntries().iterator().next();
        Assertions.assertThat(entry.getParticipant()).isEqualTo(birthday);
        Assertions.assertThat(entry.getStartTime().toLocalDate()).isEqualTo(SECOND);
    }

    @Test
    void testAMemberOfTheMinimumAgeAccompaniesAYoungerOne() {
        Service service = service("Startleiter", 16);
        serviceDate(FIRST, service, 2);
        Participant fourteen = member("fourteen", FIRST.minusYears(14), service);
        Participant sixteen = member("sixteen", FIRST.minusYears(16), service);
        available(fourteen, FIRST);
        available(sixteen, FIRST);

        Plan result = generate();

        Assertions.assertThat(result.getEntries()).extracting(PlanEntry::getParticipant).containsExactlyInAnyOrder(fourteen, sixteen);
    }

    @Test
    void testTwoMembersBelowTheMinimumAgeAreNeverAssignedTogether() {
        Service service = service("Startleiter", 16);
        serviceDate(FIRST, service, 2);
        Participant fourteen = member("fourteen", FIRST.minusYears(14), service);
        Participant fifteen = member("fifteen", FIRST.minusYears(15), service);
        available(fourteen, FIRST);
        available(fifteen, FIRST);

        Assertions.assertThat(generate().getEntries()).hasSizeLessThanOrEqualTo(1);
    }

    @Test
    void testBelowTheDefaultOf18ASixteenYearOldDoesNotAccompany() {
        Service service = service("Startleiter", Service.DEFAULT_MINIMUM_AGE);
        serviceDate(FIRST, service, 2);
        Participant fourteen = member("fourteen", FIRST.minusYears(14), service);
        Participant sixteen = member("sixteen", FIRST.minusYears(16), service);
        available(fourteen, FIRST);
        available(sixteen, FIRST);

        Assertions.assertThat(generate().getEntries()).hasSizeLessThanOrEqualTo(1);
    }

    @Test
    void testTheMinimumAgeIsTheOneOfEachService() {
        Service youth = service("Startleiter", 16);
        Service adults = service("Windenfahrer", 18);
        serviceDate(FIRST, youth, 1);
        serviceDate(SECOND, adults, 1);
        Participant sixteen = member("sixteen", FIRST.minusYears(16), youth, adults);
        Participant adult = member("adult", FIRST.minusYears(40), adults);
        available(sixteen, FIRST, SECOND);
        available(adult, SECOND);

        Plan result = generate();

        Assertions.assertThat(result.getEntries()).hasSize(2);
        result.getEntries().forEach(entry -> Assertions.assertThat(entry.getParticipant())
            .isEqualTo(entry.getService().equals(youth) ? sixteen : adult));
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
