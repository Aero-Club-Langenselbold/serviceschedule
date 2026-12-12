package de.ct.manager.schedule.plan;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.jdbc.Sql;

import de.ct.manager.schedule.participant.DateParticipantAvailability;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.service.Service;
import de.ct.manager.schedule.service.ServiceDate;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

@SuppressWarnings("null") // null warnings in assertions are false-positives
class PlanIntegrationTest extends AbstractIntegrationTest {

    @Test
    @Sql(scripts = "classpath:scripts/test-plans.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-test-plans.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testListPlans() {
        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        ResponseEntity<List<Plan>> response = restTemplate.exchange(
            createURLWithPort("plan/") + "list",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<List<Plan>>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody()).isNotEmpty();
        Assertions.assertThat(response.getBody()).hasSize(10);
        // newest plan first
        Assertions.assertThat(response.getBody().stream().map(Plan::getName).toList())
            .startsWith("New Year Kickoff", "Holiday Season Campaign")
            .endsWith("World Domination tour");
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-plans.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-test-plans.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testFetchPlan() {
        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        ResponseEntity<Plan> response = restTemplate.exchange(
            createURLWithPort("plan/") + "fetch/6000",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<Plan>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();

        Plan plan = response.getBody();
        Assertions.assertThat(plan.getName()).isEqualTo("World Domination tour");
        Assertions.assertThat(plan.getEntries()).isNotNull().isNotEmpty().hasSize(3);
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-plans.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-test-plans.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testDeletePlan() {
        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        restTemplate.exchange(
            createURLWithPort("plan/") + "delete/6000",
            HttpMethod.DELETE,
            entity,
            new ParameterizedTypeReference<Void>() {});

        // verify deletion
        ResponseEntity<List<Plan>> response = restTemplate.exchange(
            createURLWithPort("plan/") + "list",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<List<Plan>>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody()).hasSize(9);
        Assertions.assertThat(response.getBody()).isNotEmpty();
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-plans.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-test-plans.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testCreatePlan() throws Exception {

        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        // get required service and participant
        ResponseEntity<Service> serviceResponse = restTemplate.exchange(
            createURLWithPort("service/") + "fetch/5111",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<Service>() {});

        Assertions.assertThat(serviceResponse).isNotNull();
        Assertions.assertThat(serviceResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(serviceResponse.getBody()).isNotNull();

        ResponseEntity<Participant> participantResponse = restTemplate.exchange(
            createURLWithPort("participant/") + "fetch/4711",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<Participant>() {});

        Assertions.assertThat(participantResponse).isNotNull();
        Assertions.assertThat(participantResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(participantResponse.getBody()).isNotNull();

        // build new plan
        Plan newby = new Plan();
        newby.setName("Anger Management");
        newby.setDescription("What the world could look like if we all just got along.");
        newby.setDateFrom(LocalDate.now());
        newby.setDateUntil(LocalDate.now());
        newby.setEntries(new HashSet<>());

        PlanEntry entry = new PlanEntry();
        entry.setPlan(newby);
        entry.setStartTime(LocalDateTime.now());
        entry.setEndTime(LocalDateTime.now().plusHours(1));
        entry.setService(serviceResponse.getBody());
        entry.setParticipant(participantResponse.getBody());
        newby.getEntries().add(entry);

        entity = new HttpEntity<>(objectMapper.writeValueAsString(newby), createHeadersWithToken(UserRole.ROLE_ADMIN));

        ResponseEntity<Plan> plan = restTemplate.exchange(
            createURLWithPort("plan/") + "save",
            HttpMethod.POST,
            entity,
            new ParameterizedTypeReference<Plan>() {});

        Assertions.assertThat(plan.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(plan.getBody()).isNotNull();

        // verify creation
        ResponseEntity<List<Plan>> response = restTemplate.exchange(
            createURLWithPort("plan/") + "list",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<List<Plan>>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody()).hasSize(11);
        Assertions.assertThat(response.getBody()).isNotEmpty();
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-plans.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-test-plans.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testUpdatePlan() throws Exception {
        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        // fetch a plan
        ResponseEntity<Plan> response = restTemplate.exchange(
            createURLWithPort("plan/") + "fetch/6000",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<Plan>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody().getName()).isEqualTo("World Domination tour");

        // update plan
        Plan plan = response.getBody();
        plan.setName("Universe Domination tour");

        entity = new HttpEntity<>(objectMapper.writeValueAsString(plan), createHeadersWithToken(UserRole.ROLE_ADMIN));

        response = restTemplate.exchange(
            createURLWithPort("plan/") + "save",
            HttpMethod.POST,
            entity,
            new ParameterizedTypeReference<Plan>() {});

        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();

        // verify plan
        response = restTemplate.exchange(
            createURLWithPort("plan/") + "fetch/6000",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<Plan>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody().getName()).isEqualTo("Universe Domination tour");
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-participants-full.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-test-plans.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testGeneratePlan() throws Exception {
        // create new plan
        Plan newby = new Plan();
        newby.setName("Anger Management");
        newby.setDescription("What the world could look like if we all just got along.");
        newby.setDateFrom(LocalDate.now());
        newby.setDateUntil(LocalDate.now());

        HttpEntity<String> entity = new HttpEntity<>(objectMapper.writeValueAsString(newby), createHeadersWithToken(UserRole.ROLE_ADMIN));

        ResponseEntity<Plan> plan = restTemplate.exchange(
            createURLWithPort("plan/") + "save",
            HttpMethod.POST,
            entity,
            new ParameterizedTypeReference<Plan>() {});

        Assertions.assertThat(plan.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(plan.getBody()).isNotNull();

        // get particpants and services
        ResponseEntity<List<Service>> serviceResponse = restTemplate.exchange(
            createURLWithPort("service/") + "list",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<List<Service>>() {});

        Assertions.assertThat(serviceResponse).isNotNull();
        Assertions.assertThat(serviceResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(serviceResponse.getBody()).isNotEmpty();

        ResponseEntity<List<Participant>> participantResponse = restTemplate.exchange(
            createURLWithPort("participant/") + "list",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<List<Participant>>() {});

        Assertions.assertThat(participantResponse).isNotNull();
        Assertions.assertThat(participantResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(participantResponse.getBody()).isNotEmpty();

        List<Service> services = serviceResponse.getBody();
        List<Participant> participants = participantResponse.getBody();

        // generate plan entries
        LocalDate date = LocalDate.of(2020, 2, 1);
        // add service dates
        List<ServiceDate> sds = new ArrayList<>();
        for (Service s : services) {
            ServiceDate sd = new ServiceDate(date, s, 1, LocalTime.of(10, 0), LocalTime.of(12, 0));
            sd.setPlan(plan.getBody());
            sds.add(sd);
        }
        entity = new HttpEntity<>(objectMapper.writeValueAsString(sds), createHeadersWithToken(UserRole.ROLE_ADMIN));

        restTemplate.exchange(
            createURLWithPort("plan/") + "/serviceDates/save/" + plan.getBody().getId(),
            HttpMethod.POST,
            entity,
            new ParameterizedTypeReference<List<ServiceDate>>() {});
        // add availability dates
        for (Participant p : participants) {
            DateParticipantAvailability availability = new DateParticipantAvailability(date, null, p, plan.getBody());
            entity = new HttpEntity<>(objectMapper.writeValueAsString(List.of(availability)), createHeadersWithToken(UserRole.ROLE_ADMIN));

            restTemplate.exchange(
                createURLWithPort("plan/") + "/participantAvailability/save/" + plan.getBody().getId(),
                HttpMethod.POST,
                entity,
                new ParameterizedTypeReference<DateParticipantAvailability>() {});
        }

        entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        plan = restTemplate.exchange(
            createURLWithPort("plan/") + "generate/" + plan.getBody().getId(),
            HttpMethod.POST,
            entity,
            new ParameterizedTypeReference<Plan>() {});

        Assertions.assertThat(plan.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(plan.getBody()).isNotNull();
        Assertions.assertThat(plan.getBody().getEntries()).hasSize(5);
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-duplicate-assignment.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-duplicate-assignment.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testGeneratePlanWithoutDuplicateAssignments() {
        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        ResponseEntity<Plan> plan = restTemplate.exchange(
            createURLWithPort("plan/") + "generate/bb883bd7-53cb-4c1f-8596-b0ef222211f3", // plan id as in test-duplicate-assignment.sql
            HttpMethod.POST,
            entity,
            new ParameterizedTypeReference<Plan>() {});

        Assertions.assertThat(plan.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(plan.getBody()).isNotNull();

        // bug report: on April 5th, 2025 the same person was assigned to two different services at the same time
        Plan p = plan.getBody();
        long uniqueEmailCount = p.getEntries().stream()
            .filter(entry -> entry.getDate().equals(LocalDate.of(2025, 4, 5)))
            .map(entry -> entry.getParticipant().getEmail())
            .distinct()
            .count();

        long entryCount = p.getEntries().stream()
            .filter(entry -> entry.getDate().equals(LocalDate.of(2025, 4, 5)))
            .count();

        Assertions.assertThat(uniqueEmailCount).isEqualTo(entryCount);
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-even-distribution.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-duplicate-assignment.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testEvenDistribution() {
        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        ResponseEntity<Plan> plan = restTemplate.exchange(
            createURLWithPort("plan/") + "generate/5ef2162a-25c7-4f1c-beaa-f78c6e9907f7", // plan id as in test-even-distribution.sql
            HttpMethod.POST,
            entity,
            new ParameterizedTypeReference<Plan>() {});

        Assertions.assertThat(plan.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(plan.getBody()).isNotNull();

        // bug report: on April 22th, 2025 one person has way too many assignments. The services are evened out per
        // kind of service (a member with three kinds has more in total): within each kind at most one apart.
        Plan p = plan.getBody();
        Map<String, Map<String, Long>> countsPerKind = p.getEntries().stream()
            .collect(Collectors.groupingBy(entry -> entry.getService().getServicename(),
                Collectors.groupingBy(entry -> entry.getParticipant().getEmail(), Collectors.counting())));

        Assertions.assertThat(countsPerKind).hasSize(5);
        countsPerKind.forEach((kind, counts) -> {
            long maxEntries = counts.values().stream().max(Long::compare).orElse(0L);
            long minEntries = counts.values().stream().min(Long::compare).orElse(0L);
            Assertions.assertThat(maxEntries - minEntries).as("services of %s", kind).isLessThanOrEqualTo(1);
        });
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-plans.sql", statements = {
        "INSERT INTO service_date (id, version, date, service_id, plan_id, mandatory_assignees, start_time, end_time) VALUES ('sd1', 0, '2020-01-01', '5111', '6000', 1, '10:00:00', '18:00:00')",
        "INSERT INTO service_date (id, version, date, service_id, plan_id, mandatory_assignees, start_time, end_time) VALUES ('sd2', 0, '2020-01-02', '5113', '6000', 1, '09:00:00', '17:00:00')",
        "INSERT INTO service_date (id, version, date, service_id, plan_id, mandatory_assignees, start_time, end_time) VALUES ('sd3', 0, '2020-01-03', '5113', '6000', 2, '08:00:00', '16:00:00')"
    }, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-test-plans.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testUnfilledServiceDates() throws Exception {
        ResponseEntity<String> response = restTemplate.exchange(createURLWithPort("plan/unfilled/6000"), HttpMethod.GET,
            new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN)), String.class);

        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        tools.jackson.databind.JsonNode unfilled = objectMapper.readTree(response.getBody());
        // 2020-01-01 is staffed; nobody on 2020-01-02 and one of two people on 2020-01-03
        Assertions.assertThat(unfilled).hasSize(2);
        Assertions.assertThat(unfilled.get(0).get("date").asText()).isEqualTo("2020-01-02");
        Assertions.assertThat(unfilled.get(0).get("servicename").asText()).isEqualTo("Awesome Service");
        Assertions.assertThat(unfilled.get(0).get("assigned").asInt()).isZero();
        Assertions.assertThat(unfilled.get(0).get("startTime").asText()).startsWith("09:00");
        Assertions.assertThat(unfilled.get(1).get("date").asText()).isEqualTo("2020-01-03");
        Assertions.assertThat(unfilled.get(1).get("required").asInt()).isEqualTo(2);
        Assertions.assertThat(unfilled.get(1).get("assigned").asInt()).isEqualTo(1);

        Assertions.assertThat(restTemplate.exchange(createURLWithPort("plan/unfilled/6000"), HttpMethod.GET,
            new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_USER)), String.class).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(restTemplate.exchange(createURLWithPort("plan/unfilled/nope"), HttpMethod.GET,
            new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN)), String.class).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @Sql(statements = "DELETE FROM plan", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testTheBoundsOfAPlanArePlainDays() throws Exception {
        Map<String, Object> saved = savePlan("2026-07-01", "2026-10-31");
        Assertions.assertThat(saved).containsEntry("dateFrom", "2026-07-01").containsEntry("dateUntil", "2026-10-31");

        // a browser that still runs the former user interface sends points in time: the UTC day counts
        saved = savePlan("2026-07-01T00:00:00.000Z", "2026-10-31T00:00:00.000Z");
        Assertions.assertThat(saved).containsEntry("dateFrom", "2026-07-01").containsEntry("dateUntil", "2026-10-31");
    }

    private Map<String, Object> savePlan(String from, String until) {
        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
            createURLWithPort("plan/") + "save",
            HttpMethod.POST,
            new HttpEntity<>("{\"name\": \"Halbjahr\", \"dateFrom\": \"" + from + "\", \"dateUntil\": \"" + until + "\"}",
                createHeadersWithToken(UserRole.ROLE_ADMIN)),
            new ParameterizedTypeReference<Map<String, Object>>() {});
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody();
    }
}
