package de.ct.manager.schedule.plan;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TimeZone;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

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
 * The generated plan does not depend on the time zone of the server: the dates lie around both changes of the clock in
 * Germany and a member turns 18 on one of them, so a day moved by the time zone would change the plan.
 */
class PlanServiceTimeZoneUnitTest {

    private static final TimeZone ORIGINAL = TimeZone.getDefault();

    @AfterEach
    void restoreTimeZone() {
        TimeZone.setDefault(ORIGINAL);
    }

    @Test
    void testThePlanIsTheSameInEveryTimeZone() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        List<String> expected = generate();
        Assertions.assertThat(expected).isNotEmpty();
        // 18 on the 25th of October: alone from that day on
        Assertions.assertThat(expected).doesNotContain("2026-10-24 Minor").contains("2026-10-25 Minor");

        for (String zone : List.of("Europe/Berlin", "Pacific/Kiritimati", "Pacific/Honolulu", "America/St_Johns")) {
            TimeZone.setDefault(TimeZone.getTimeZone(zone));
            Assertions.assertThat(generate()).as(zone).isEqualTo(expected);
        }
    }

    private static List<String> generate() {
        Plan plan = new Plan();
        Service service = new Service();
        service.setServicename("Startleiter");
        service.setMinimumAge(18);

        Participant minor = member("Minor", LocalDate.of(2008, 10, 25), service);
        List<Participant> adults = List.of(member("Anna", LocalDate.of(1980, 1, 1), service), member("Ben", LocalDate.of(1990, 12, 31), service),
            member("Cleo", LocalDate.of(2000, 2, 29), service));

        List<ServiceDate> serviceDates = new ArrayList<>();
        List<DateParticipantAvailability> availabilities = new ArrayList<>();
        for (LocalDate saturday : List.of(LocalDate.of(2026, 3, 28), LocalDate.of(2026, 4, 4), LocalDate.of(2026, 10, 17), LocalDate.of(2026, 10, 24))) {
            for (LocalDate day : List.of(saturday, saturday.plusDays(1))) {
                serviceDates.add(new ServiceDate(day, service, 1, LocalTime.of(0, 30), LocalTime.of(23, 30)));
                availabilities.add(new DateParticipantAvailability(day, null, minor, plan));
                if (!day.equals(LocalDate.of(2026, 10, 25))) {
                    adults.forEach(adult -> availabilities.add(new DateParticipantAvailability(day, null, adult, plan)));
                }
            }
        }

        PlanRepository planRepository = mock(PlanRepository.class);
        ServiceDateRepository serviceDateRepository = mock(ServiceDateRepository.class);
        DateParticipantAvailabilityRepository availabilityRepository = mock(DateParticipantAvailabilityRepository.class);
        when(planRepository.findById(plan.getId())).thenReturn(Optional.of(plan));
        when(planRepository.save(any(Plan.class))).thenAnswer(i -> i.getArgument(0));
        when(serviceDateRepository.findByPlan(plan)).thenReturn(Optional.of(serviceDates));
        when(availabilityRepository.findByPlan(plan)).thenReturn(Optional.of(availabilities));

        PlanService planService = new PlanService(planRepository, serviceDateRepository, availabilityRepository,
            mock(ServiceRepository.class), mock(ParticipantRepository.class), mock(MemberStatusService.class));
        return planService.generatePlan(plan.getId()).getEntries().stream()
            .map(entry -> entry.getStartTime().toLocalDate() + " " + entry.getParticipant().getFirstname())
            .sorted()
            .toList();
    }

    private static Participant member(String name, LocalDate dateOfBirth, Service service) {
        Participant participant = new Participant();
        participant.setFirstname(name);
        participant.setLastname("Test");
        participant.setEmail(name.toLowerCase() + "@test.de");
        participant.setDateOfBirth(dateOfBirth);
        participant.addService(service);
        return participant;
    }
}
