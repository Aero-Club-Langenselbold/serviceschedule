package de.ct.manager.schedule.plan;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Month;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.data.util.Pair;
import org.mockito.junit.jupiter.MockitoExtension;

import de.ct.manager.schedule.participant.DateParticipantAvailability;
import de.ct.manager.schedule.participant.DateParticipantAvailabilityRepository;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantAssignment;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.participant.DefaultAvailability;
import de.ct.manager.schedule.participant.MemberStatus;
import de.ct.manager.schedule.participant.MemberStatusService;
import de.ct.manager.schedule.service.Service;
import de.ct.manager.schedule.service.ServiceDate;
import de.ct.manager.schedule.service.ServiceDateRepository;
import de.ct.manager.schedule.service.ServiceRepository;
import lombok.Data;

@ExtendWith(MockitoExtension.class)
class PlanServiceUnitTest {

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

    @Test
    void testLoadPlanList() {
        when(planRepository.findAllByOrderByDateFromDescDateUntilDescNameAsc()).thenReturn(generateListResponse());

        List<Plan> result = planService.listPlans();

        Assertions.assertThat(result).isNotNull().hasSize(10);
    }

    @Test
    void testGetPlan() {
        Plan plan = new Plan();
        plan.setName("Anger Management");
        plan.setDescription("What the world could look like if we all just got along.");
        plan.setDateFrom(LocalDate.now());
        plan.setDateUntil(LocalDate.now());

        when(planRepository.findById("1")).thenReturn(Optional.of(plan));
        when(planRepository.findById("0")).thenReturn(Optional.empty());

        Assertions.assertThat(planService.getPlan("1")).isNotNull();
        Assertions.assertThatThrownBy(() -> planService.getPlan("0"))
            .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
            .hasMessageContaining("404");
    }

    @Test
    void testCreateOrUpdatePlan() {
        Plan plan = new Plan();
        plan.setName("Anger Management");
        plan.setDescription("What the world could look like if we all just got along.");
        plan.setDateFrom(LocalDate.now());
        plan.setDateUntil(LocalDate.now());

        when(planRepository.save(plan)).thenReturn(plan);

        Assertions.assertThat(planService.createOrUpdatePlan(plan)).isNotNull();
    }

    @Test
    void testDeletePlan() {
        Plan plan = new Plan();
        plan.setName("Anger Management");
        plan.setDescription("What the world could look like if we all just got along.");
        plan.setDateFrom(LocalDate.now());
        plan.setDateUntil(LocalDate.now());

        when(planRepository.findById("1")).thenReturn(Optional.of(plan));
        when(planRepository.findById("0")).thenReturn(Optional.empty());

        planService.deletePlan("1");
        Assertions.assertThatThrownBy(() -> planService.deletePlan("0"))
            .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
            .hasMessageContaining("404");

        Mockito.verify(planRepository).delete(plan);
    }

    @Test
    void testGeneratePlanWithoutParticipants() {
        // result should be an empty plan
        PlanDummyData dummyData = new PlanDummyData(false, 0);

        when(planRepository.findById(dummyData.getPlan().getId())).thenReturn(Optional.of(dummyData.getPlan()));
        when(planRepository.save(any(Plan.class))).thenAnswer(i -> i.getArgument(0));
        when(serviceDateRepository.findByPlan(dummyData.getPlan())).thenReturn(Optional.of(dummyData.getServiceDates()));

        Plan plan = planService.generatePlan(dummyData.getPlan().getId());

        Assertions.assertThat(plan).isNotNull();
        Assertions.assertThat(plan.getEntries()).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void testOnlyMembersOnThePlansWhoCanByDefaultAreAvailableWithoutAnswer() {
        PlanDummyData dummyData = new PlanDummyData(false, 0);
        Service service = dummyData.getServiceDates().get(0).getService();
        Participant active = member("Aktiv", null, service);
        Participant passive = member("Passiv", null, service);
        Participant withoutService = member("Aktiv", null);
        Participant passiveButCan = member("Passiv", DefaultAvailability.AVAILABLE, service);
        Participant activeButCannot = member("Aktiv", DefaultAvailability.UNAVAILABLE, service);
        Participant unknownStatus = member("Ehrenmitglied", null, service);

        when(planRepository.findById(dummyData.getPlan().getId())).thenReturn(Optional.of(dummyData.getPlan()));
        when(planRepository.save(any(Plan.class))).thenAnswer(i -> i.getArgument(0));
        when(serviceDateRepository.findByPlan(dummyData.getPlan())).thenReturn(Optional.of(dummyData.getServiceDates()));
        when(participantRepository.findAll()).thenReturn(List.of(active, passive, withoutService, passiveButCan, activeButCannot, unknownStatus));
        when(memberStatusService.rules()).thenReturn(new MemberStatusService.Rules(Map.of(
                MemberStatus.key("Aktiv"), new MemberStatus("Aktiv", true, true, 0),
                MemberStatus.key("Passiv"), new MemberStatus("Passiv", true, false, 1))));

        planService.generatePlan(dummyData.getPlan().getId());

        org.mockito.ArgumentCaptor<List<DateParticipantAvailability>> saved = org.mockito.ArgumentCaptor.forClass(List.class);
        org.mockito.Mockito.verify(dateParticipantAvailabilityRepository, org.mockito.Mockito.times(2)).saveAll(saved.capture());
        Assertions.assertThat(saved.getAllValues()).extracting(list -> list.get(0).getParticipant()).containsExactly(active, passiveButCan);
        Assertions.assertThat(saved.getAllValues().get(0)).hasSize(dummyData.getServiceDates().size());
    }

    private static Participant member(String status, DefaultAvailability override, Service... services) {
        Participant participant = new Participant();
        participant.setFirstname("M");
        participant.setLastname(status);
        participant.setEmail(java.util.UUID.randomUUID() + "@test.de");
        participant.setDateOfBirth(LocalDate.now());
        participant.setMemberStatus(status);
        participant.setAvailabilityOverride(override);
        participant.setServices(List.of(services));
        return participant;
    }

    @Test
    void testGeneratePlan() {
        Plan plan = generatePlan();

        Assertions.assertThat(plan).isNotNull();

        // make sure each plan entry has the correct start and end time
        for (PlanEntry entry : plan.getEntries()) {
            Assertions.assertThat(entry.getStartTime().toLocalTime()).isEqualTo(LocalTime.of(10, 0));
            Assertions.assertThat(entry.getEndTime().toLocalTime()).isEqualTo(LocalTime.of(12, 0));
        }
    }

    @Test
    void testPlanHasAllDatesFullyCovered() {
        Plan plan = generatePlan();

        // plan has 52 assignable dates and 2 services. One Service has 2 participants on Sundays (Total of 26)
        // So needs to have 130 plan entries
        // also verifies that every service has an assignment for each date
        Assertions.assertThat(plan.getEntries()).isNotNull().hasSize(130);
    }

    @Test
    void testParticipantSingleServicePerDay() {
        Plan plan = generatePlan();

        // verify that that one participant may not have an entry for multiple servies on the same day
        for (PlanEntry entry : plan.getEntries()) {
            for (PlanEntry nextEntry : plan.getEntries()) {
                if (!entry.equals(nextEntry)
                    && entry.getParticipant().equals(nextEntry.getParticipant())
                    && entry.getStartTime().equals(nextEntry.getStartTime())) {
                    Assertions.fail("Participant " + entry.getParticipant().getFirstname() + " has entries for multiple services on the same day");
                }
            }
        }
    }

    @Test
    void testThresholdViolations() {
        Plan plan = generatePlan();

        // An even distribution per kind of service comes before the spacing: members available only for a short time
        // (e.g. participant 10 for the last 10 dates, participant 11 for the first 20 with both services) get their
        // share in that time, also closer than 8 days. Members available on every date keep the 8 days.
        Set<String> alwaysAvailable = Set.of("John.0", "John.5", "John.6", "John.15", "John.23", "John.30", "John.33", "John.34");
        Map<String, List<LocalDate>> assignedDates = new HashMap<>();
        for (PlanEntry planEntry : plan.getEntries()) {
            assignedDates.computeIfAbsent(planEntry.getParticipant().getFirstname(), name -> new ArrayList<>()).add(planEntry.getStartTime().toLocalDate());
        }
        Assertions.assertThat(assignedDates.keySet()).containsAll(alwaysAvailable);
        alwaysAvailable.forEach(name -> {
            List<LocalDate> dates = assignedDates.get(name);
            dates.sort(Comparator.naturalOrder());
            for (int i = 0; i < dates.size() - 1; i++) {
                Assertions.assertThat(ChronoUnit.DAYS.between(dates.get(i), dates.get(i + 1)))
                    .as("days between the services of %s", name).isGreaterThanOrEqualTo(8);
            }
        });
    }

    @Test
    void testParticipantAssignmentCounts() {
        Plan plan = generatePlan();

        HashMap<Participant, Integer> participantAssignments = new HashMap<>();
        for (PlanEntry planEntry : plan.getEntries()) {
            if (participantAssignments.containsKey(planEntry.getParticipant())) {
                participantAssignments.put(planEntry.getParticipant(), participantAssignments.get(planEntry.getParticipant()) + 1);
            } else {
                participantAssignments.put(planEntry.getParticipant(), 1);
            }
        }
        // john dow numbers 5, 7, 8 should have roughly the same number of assignments
        Map<Participant, Integer> filteredParticipantAssignments = participantAssignments.entrySet().stream()
            .filter(entry -> entry.getKey().getFirstname().endsWith(".5") ||
                    entry.getKey().getFirstname().endsWith(".7") ||
                    entry.getKey().getFirstname().endsWith(".8") ||
                    entry.getKey().getFirstname().endsWith(".30") ||
                    entry.getKey().getFirstname().endsWith(".31") ||
                    entry.getKey().getFirstname().endsWith(".32") ||
                    entry.getKey().getFirstname().endsWith(".33") ||
                    entry.getKey().getFirstname().endsWith(".34"))
            .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));

        int totalAssignments = filteredParticipantAssignments.values().stream().mapToInt(Integer::intValue).sum();
        int numberOfParticipants = filteredParticipantAssignments.size();
        double averageAssignments = (double) totalAssignments / numberOfParticipants;

        // Verify that each participant's assignment count is within +/-3 of the average
        filteredParticipantAssignments.forEach((participant, count) -> {
            Assertions.assertThat(count).isBetween((int) Math.floor(averageAssignments) - 3, (int) Math.ceil(averageAssignments) + 3);
        });
    }

    @Test
    void testMinorParticipantsNotAssignedWithoutAdult() {
        Plan plan = generatePlan();

        // Verify that minors are never assigned to services alone
        for (PlanEntry planEntry : plan.getEntries()) {
            if (planEntry.getParticipant().getAgeAtDate(planEntry.getStartTime().toLocalDate()) < 18 && !hasAdult(planEntry.getService(), planEntry.getStartTime(), plan.getEntries(), planEntry.getParticipant())) {
                Assertions.fail("Minor participant " + planEntry.getParticipant().getFirstname() + " is not assigned to a service with another an adult");
            }
        }
    }

    @Test
    void testAgeOfParticpant() {
        // Participant 5 will turn 18 on 2020-04-01 and may then be assigned solo. Before that it always needs to be with an adult
        Plan plan = generatePlan();

        // consider the date of the assignment and the current age of the participant
        int soloCount = 0;
        for (PlanEntry planEntry : plan.getEntries()) {
            Participant participant = planEntry.getParticipant();
            if (participant.getFirstname().endsWith(".5")) {
                if (participant.getAgeAtDate(planEntry.getStartTime().toLocalDate()) < 18) {
                    // Make sure there is an adult assigned with the minor
                    if (!hasAdult(planEntry.getService(), planEntry.getStartTime(), plan.getEntries(), participant)) {
                        Assertions.fail("Participant " + participant.getEmail() + " is not assigned to a service with an adult");
                    }
                } else if (!hasAdult(planEntry.getService(), planEntry.getStartTime(), plan.getEntries(), participant)) {
                    // the participant is an adult and there is no adult needed to be assigned with him
                    soloCount++;
                }
            }
        }

        // if the then adult has no assignments without adult something is off
        if (soloCount == 0) {
            Assertions.fail("Participant 5 is not assigned to a service without an adult");
        }
    }

    @Test
    void testAtLeastOneAssignmentPerParticipant() {
        Plan plan = generatePlan();

        // Verify that every participant has at least one assignment
        List<Participant> participants = plan.getEntries().stream()
            .map(PlanEntry::getParticipant)
            .distinct()
            .sorted(Comparator.comparing(Participant::getEmail))
            .toList();

        // 35 assignees, however number 4 does not have any dates available and number 2 only Saturdays
        // but may not be assigned to single services because of being a minor
        Assertions.assertThat(participants).hasSize(33);
    }

    @Test
    void testEqualServiceDistribution() {
        Plan plan = generatePlan();

        // affects participants 5 - 12
        Map<Participant, List<PlanEntry>> participantAssignments = new HashMap<>();
        for (PlanEntry planEntry : plan.getEntries()) {
            if (!planEntry.getParticipant().getFirstname().endsWith(".5") &&
                    !planEntry.getParticipant().getFirstname().endsWith(".6") &&
                    !planEntry.getParticipant().getFirstname().endsWith(".7") &&
                    !planEntry.getParticipant().getFirstname().endsWith(".8") &&
                    !planEntry.getParticipant().getFirstname().endsWith(".9") &&
                    !planEntry.getParticipant().getFirstname().endsWith(".10") &&
                    !planEntry.getParticipant().getFirstname().endsWith(".11") &&
                    !planEntry.getParticipant().getFirstname().endsWith(".12")) {
                continue;
            }
            if (participantAssignments.containsKey(planEntry.getParticipant())) {
                participantAssignments.get(planEntry.getParticipant()).add(planEntry);
            } else {
                List<PlanEntry> entries = new ArrayList<>();
                entries.add(planEntry);
                participantAssignments.put(planEntry.getParticipant(), entries);
            }
        }

        // verify that participants eligible for multiple services have roughly the same number of assignments for each service
        participantAssignments.forEach((participant, entries) -> {
            Map<Service, Integer> serviceAssignments = new HashMap<>();
            for (PlanEntry entry : entries) {
                if (serviceAssignments.containsKey(entry.getService())) {
                    serviceAssignments.put(entry.getService(), serviceAssignments.get(entry.getService()) + 1);
                } else {
                    serviceAssignments.put(entry.getService(), 1);
                }
            }

            int totalAssignments = serviceAssignments.values().stream().mapToInt(Integer::intValue).sum();
            int numberOfServices = serviceAssignments.size();
            double averageAssignments = (double) totalAssignments / numberOfServices;

            // Verify that each service's assignment count is within +/-1 of the average
            serviceAssignments.forEach((service, count) -> {
                Assertions.assertThat(count).isBetween((int) Math.floor(averageAssignments) - 1, (int) Math.ceil(averageAssignments) + 1);
            });
        });
    }

    @Test
    void testGeneratePlanPDF() {
        Plan plan = generatePlan();

        byte[] file = planService.generatePlanPDF(plan.getId(), java.util.Map.of(), org.mockito.Mockito.mock(PlanPdfHeader.class));

        Assertions.assertThat(file).hasSizeGreaterThan(0);
    }

    @Test
    void testSpecialRequestsAreFulfilled() {
        Plan plan = generatePlan(true);

        for (PlanEntry entry : plan.getEntries()) {
            LocalDate date = entry.getStartTime().toLocalDate();
            if (date.equals(LocalDate.of(2020, 1, 19)) && entry.getService().getServicename().equals("Fancy Funky Service")) {
                // sunday with two asignees for this service
                Assertions.assertThat(entry.getParticipant().getEmail()).isIn("john.doe.18@funwithflags.com", "john.doe.14@funwithflags.com");
            } else if (date.equals(LocalDate.of(2020, 1, 25)) && entry.getService().getServicename().equals("Fancy Funky Service")) {
                Assertions.assertThat(entry.getParticipant().getEmail()).isEqualTo("john.doe.14@funwithflags.com");
            } else if (date.equals(LocalDate.of(2020, 1, 26)) && entry.getService().getServicename().equals("Not so Funky Service")) {
                Assertions.assertThat(entry.getParticipant().getEmail()).isEqualTo("john.doe.29@funwithflags.com");
            }
        }
    }

    @Test
    void testMaximumAssignmentsAreConsidered() {
        // gernate plan without maximum assignments
        Plan plan = generatePlan();

        // get the number of assignments for participant 5
        int assignments = plan.getEntries().stream()
            .filter(entry -> entry.getParticipant().getFirstname().endsWith(".5"))
            .toList()
            .size();
        // more than the maximum below (the exact number depends on the balancing afterwards)
        Assertions.assertThat(assignments).isGreaterThan(2);

        // set maximum assignments to 2 (per kind of service; participant 5 has both) and regnerate the plan
        plan = generatePlan(false, 2);

        // get the number of assignments for participant 5, per kind of service
        Map<String, Long> perService = plan.getEntries().stream()
            .filter(entry -> entry.getParticipant().getFirstname().endsWith(".5"))
            .collect(Collectors.groupingBy(entry -> entry.getService().getServicename(), Collectors.counting()));
        Assertions.assertThat(perService.values()).hasSize(2).allSatisfy(count -> Assertions.assertThat(count).isEqualTo(2L));
    }

    @Test
    void testGetAvailableServices() {
        Plan plan = generatePlan();

        List<Service> availableServices = planService.getAvailableServices(plan.getId(), "2020-01-04");

        Assertions.assertThat(availableServices).isNotNull().hasSize(2);
    }

    private Plan generatePlan() {
        return generatePlan(false);
    }

    private Plan generatePlan(boolean withSpecialRequestDates) {
        return generatePlan(withSpecialRequestDates, 0);
    }

    private Plan generatePlan(boolean withSpecialRequestDates, int maxAssignments) {
        PlanDummyData dummyData = new PlanDummyData(withSpecialRequestDates, maxAssignments);

        List<DateParticipantAvailability> participantAvailability = new ArrayList<>();
        for (ParticipantAssignment pa : dummyData.getParticipantAvailability()) {
            for (LocalDate date : pa.getDatesAvailable()) {
                participantAvailability.add(new DateParticipantAvailability(date, null, pa.getParticipant(), dummyData.getPlan()));
            }
            for (Pair<LocalDate, Service> date : pa.getDatesRequested()) {
                participantAvailability.add(new DateParticipantAvailability(date.getFirst(), date.getSecond(), pa.getParticipant(), dummyData.getPlan()));
            }
        }

        when(planRepository.findById(dummyData.getPlan().getId())).thenReturn(Optional.of(dummyData.getPlan()));
        when(planRepository.save(any(Plan.class))).thenAnswer(i -> i.getArgument(0));
        when(serviceDateRepository.findByPlan(dummyData.getPlan())).thenReturn(Optional.of(dummyData.getServiceDates()));
        when(dateParticipantAvailabilityRepository.findByPlan(dummyData.getPlan())).thenReturn(Optional.of(participantAvailability));

        return planService.generatePlan(dummyData.getPlan().getId());
    }

    private List<Plan> generateListResponse() {
        List<Plan> plans = new ArrayList<>();

        for (int i = 0; i < 10; i++) {
            Plan plan = new Plan();
            plan.setName("Anger Management " + i);
            plan.setDescription("What the world could look like if we all just got along.");
            plan.setDateFrom(LocalDate.now());
            plan.setDateUntil(LocalDate.now());
            plans.add(plan);
        }

        return plans;
    }

    private boolean hasAdult(Service service, LocalDateTime date, Set<PlanEntry> entries, Participant participantToIgnore) {
        for (PlanEntry entry : entries) {
            if (entry.getStartTime().equals(date) &&
                    entry.getService().equals(service) &&
                    entry.getParticipant().getAgeAtDate(date.toLocalDate()) >= 18 &&
                    !entry.getParticipant().equals(participantToIgnore)) {
                return true;
            }
        }
        return false;
    }

    @Data
    private class PlanDummyData {
        private Plan plan;
        private List<ServiceDate> serviceDates;
        private List<Service> services;
        private List<LocalDate> assignableDates;
        private List<ParticipantAssignment> participantAvailability;

        private int limitedMaximum;

        public PlanDummyData(boolean withSpecialRequestDates, int maxAssignments) {
            generateDummyData(withSpecialRequestDates, maxAssignments);
        }

        private void generateDummyData(boolean withSpecialRequestDates, int maxAssignments) {
            generateDummyPlan();
            generateDummyServices();
            generateDummyDates();
            generateDummyServiceDates();

            assignDummyAvailabilities(generateDummyParticipants(maxAssignments), withSpecialRequestDates);
        }

        private void generateDummyPlan() {
            this.plan = new Plan();
            this.plan.setName("Anger Management");
            this.plan.setDescription("What the world could look like if we all just got along.");
            this.plan.setDateFrom(LocalDate.now());
            this.plan.setDateUntil(LocalDate.now());
        }

        private void generateDummyServiceDates() {
            this.serviceDates = new ArrayList<>();

            for (LocalDate date : this.assignableDates) {
                for (Service service : this.services) {
                    // the "fancy funky service" requires 2 participants on sundays
                    if (service.getServicename().equals("Fancy Funky Service") && date.getDayOfWeek() == DayOfWeek.SUNDAY) {
                        this.serviceDates.add(new ServiceDate(date, service, 2, LocalTime.of(10, 0), LocalTime.of(12, 0)));
                    } else {
                        this.serviceDates.add(new ServiceDate(date, service, 1, LocalTime.of(10, 0), LocalTime.of(12, 0)));
                    }
                }
            }
        }

        private void generateDummyServices() {
            this.services = new ArrayList<>();

            Service service1 = new Service();
            service1.setServicename("Fancy Funky Service");
            service1.setParticipantServices(null);

            Service service2 = new Service();
            service2.setServicename("Not so Funky Service");
            service2.setParticipantServices(null);

            this.services.add(service1);
            this.services.add(service2);
        }

        private void generateDummyDates() {
            this.assignableDates = new ArrayList<>();

            // Assign every Saturday and Sunday for 6 months starting January 2020
            LocalDate startDate = LocalDate.of(2020, 1, 1);
            LocalDate endDate = startDate.plusMonths(6);

            LocalDate currentDate = startDate;
            while (!currentDate.isAfter(endDate)) {
                if (currentDate.getDayOfWeek() == DayOfWeek.SATURDAY || currentDate.getDayOfWeek() == DayOfWeek.SUNDAY) {
                    assignableDates.add(currentDate);
                }
                currentDate = currentDate.plusDays(1);
            }

            // should be 26 Saturdays and 26 Sundays
            Assertions.assertThat(this.assignableDates).hasSize(52);
        }

        private List<Participant> generateDummyParticipants(int maxAssignments) {
            List<Participant> participants = new ArrayList<>();

            for (int i = 0; i < 35; i++) {
                Participant participant = new Participant();
                participant.setFirstname("John." + i);
                participant.setLastname("Doe");
                participant.setAvailabilityOverride(DefaultAvailability.AVAILABLE);
                participant.setEmail("john.doe." + i + "@funwithflags.com");
                // create 5 minors (under the age of 18): Birthyear starting 13 years before 2020 increasing by 1 year each loop
                participant.setDateOfBirth(LocalDate.of(2020, Month.APRIL, 1).minusYears(13 + i));

                participants.add(participant);
            }
            this.limitedMaximum = maxAssignments;

            return participants;
        }

        private void assignDummyAvailabilities(List<Participant> participants, boolean withSpecialRequestDates) {
            // NOTE: For deterministic test results no random assignments are made
            participantAvailability = new ArrayList<>();

            // assign services to participants
            for (int i = 0;i < 5;i++) {
                // minors are only assigned to one service
                participants.get(i).addService(services.get(0));
            }
            for (int i = 5;i < 12;i++) {
                // some adults are assigned to both services
                participants.get(i).addService(services.get(0));
                participants.get(i).addService(services.get(1));
            }
            for (int i = 12;i < 24;i++) {
                // some adults are assigned to the first service only
                participants.get(i).addService(services.get(0));
            }
            for (int i = 24;i < 35;i++) {
                // some adults are assigned to the second service only
                participants.get(i).addService(services.get(1));
            }
            // only participant 5 has a maximum, per kind of service
            if (limitedMaximum > 0) {
                participants.get(5).getParticipantServices().forEach(ps -> ps.setMaxAssignments(limitedMaximum));
            }

            // every sunday
            List<LocalDate> assignableSundays = assignableDates.stream()
                .filter(j -> j.getDayOfWeek() == DayOfWeek.SUNDAY)
                .toList();
            Assertions.assertThat(assignableSundays).hasSize(26);
            // every saturday
            List<LocalDate> assignableSaturdays = assignableDates.stream()
                .filter(j -> j.getDayOfWeek() == DayOfWeek.SATURDAY)
                .toList();
            Assertions.assertThat(assignableSaturdays).hasSize(26);

            // requested dates for special requests
            List<Pair<LocalDate, Service>> assignableSpecialRequestDates14 = new ArrayList<>();
            for (LocalDate date : assignableDates.subList(5, 7)) {
                assignableSpecialRequestDates14.add(Pair.of(date, this.services.get(0)));
            }
            List<Pair<LocalDate, Service>> assignableSpecialRequestDates18 = new ArrayList<>();
            for (LocalDate date : assignableDates.subList(5, 6)) {
                assignableSpecialRequestDates18.add(Pair.of(date, this.services.get(0)));
            }
            List<Pair<LocalDate, Service>> assignableSpecialRequestDates21 = new ArrayList<>();
            for (LocalDate date : assignableDates.subList(6, 8)) {
                assignableSpecialRequestDates21.add(Pair.of(date, this.services.get(1)));
            }

            // REMINDER: participants 0 - 4 are minors
            // If special request dates are allowed, Participants 14, 18 and 29 have special requests
            // assign dates to participants
            participantAvailability.add(new ParticipantAssignment(participants.get(0), assignableDates)); // particiant 0 can cover all dates
            participantAvailability.add(new ParticipantAssignment(participants.get(1), assignableSundays)); // particiant 1 can cover every sunday
            participantAvailability.add(new ParticipantAssignment(participants.get(2), assignableSaturdays)); // particiant 2 can cover every saturday
            participantAvailability.add(new ParticipantAssignment(participants.get(3), assignableSundays.subList(0, 3))); // particiant 3 can cover 3 sundays
            participantAvailability.add(new ParticipantAssignment(participants.get(4), new ArrayList<>())); // particiant 4 cannot cover anything

            participantAvailability.add(new ParticipantAssignment(participants.get(5), assignableDates)); // particiant 5 can cover all dates
            participantAvailability.add(new ParticipantAssignment(participants.get(6), assignableDates)); // particiant 6 can cover all dates
            participantAvailability.add(new ParticipantAssignment(participants.get(7), assignableSundays)); // particiant 7 can cover every sunday
            participantAvailability.add(new ParticipantAssignment(participants.get(8), assignableSaturdays)); // particiant 8 can cover every saturday
            participantAvailability.add(new ParticipantAssignment(participants.get(9), assignableSaturdays.subList(10, 12))); // particiant 9 can cover 2 saturdays
            participantAvailability.add(new ParticipantAssignment(participants.get(10), assignableDates.subList(42, 52))); // particiant 10 can cover the last 10 dates
            participantAvailability.add(new ParticipantAssignment(participants.get(11), assignableDates.subList(0, 20))); // particiant 11 can cover the first 20 dates
            participantAvailability.add(new ParticipantAssignment(participants.get(12), assignableDates.subList(15, 43))); // particiant 12 can cover lots of dates
            participantAvailability.add(new ParticipantAssignment(participants.get(13), assignableDates.subList(10, 50))); // particiant 13 can cover lots of dates
            participantAvailability.add(new ParticipantAssignment(participants.get(14), assignableDates.subList(5, 30), withSpecialRequestDates ? assignableSpecialRequestDates14 : null)); // particiant 14 can cover lots of dates
            participantAvailability.add(new ParticipantAssignment(participants.get(15), assignableDates)); // particiant 15 can cover all dates
            participantAvailability.add(new ParticipantAssignment(participants.get(16), assignableDates.subList(10, 11))); // particiant 16 can cover only one date
            participantAvailability.add(new ParticipantAssignment(participants.get(17), assignableDates.subList(19, 20))); // particiant 17 can cover only one date
            participantAvailability.add(new ParticipantAssignment(participants.get(18), assignableDates.subList(5, 6), withSpecialRequestDates ? assignableSpecialRequestDates18 : null)); // particiant 18 can cover only one date
            participantAvailability.add(new ParticipantAssignment(participants.get(19), assignableDates.subList(42, 43))); // particiant 19 can cover only one date
            participantAvailability.add(new ParticipantAssignment(participants.get(20), assignableDates.subList(38, 41))); // particiant 20 can cover only 3 dates
            participantAvailability.add(new ParticipantAssignment(participants.get(21), assignableSundays)); // particiant 21 can cover every sunday
            participantAvailability.add(new ParticipantAssignment(participants.get(22), assignableSaturdays)); // particiant 22 can cover every saturday
            participantAvailability.add(new ParticipantAssignment(participants.get(23), assignableDates)); // particiant 23 can cover all dates
            participantAvailability.add(new ParticipantAssignment(participants.get(24), assignableDates.subList(0, 35))); // particiant 24 can cover lots of dates
            participantAvailability.add(new ParticipantAssignment(participants.get(25), assignableDates.subList(12, 52))); // particiant 25 can cover lots of dates
            participantAvailability.add(new ParticipantAssignment(participants.get(26), assignableDates.subList(32, 52))); // particiant 26 can cover lots of dates
            participantAvailability.add(new ParticipantAssignment(participants.get(27), assignableDates.subList(8, 27))); // particiant 27 can cover lots of dates
            participantAvailability.add(new ParticipantAssignment(participants.get(28), assignableDates.subList(40, 45))); // particiant 28 can cover some dates
            participantAvailability.add(new ParticipantAssignment(participants.get(29), assignableDates.subList(3, 16), withSpecialRequestDates ? assignableSpecialRequestDates21 : null)); // particiant 29 can cover lots of dates
            participantAvailability.add(new ParticipantAssignment(participants.get(30), assignableDates)); // particiant 30 can cover all dates
            participantAvailability.add(new ParticipantAssignment(participants.get(31), assignableSundays)); // particiant 31 can cover every sunday
            participantAvailability.add(new ParticipantAssignment(participants.get(32), assignableSaturdays)); // particiant 32 can cover every saturday
            participantAvailability.add(new ParticipantAssignment(participants.get(33), assignableDates)); // particiant 33 can cover everything
            participantAvailability.add(new ParticipantAssignment(participants.get(34), assignableDates)); // particiant 34 cannot cover everything
        }
    }
}
