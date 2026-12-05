package de.ct.manager.schedule.service;

import java.util.List;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.jdbc.Sql;

import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

@SuppressWarnings("null") // null warnings in assertions are false-positives
class ServiceIntegrationTest extends AbstractIntegrationTest {

    @Test
    @Sql(scripts = "classpath:scripts/test-services.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = "DELETE FROM service", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testListServices() {
        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        ResponseEntity<List<Service>> response = restTemplate.exchange(
            createURLWithPort("service/") + "list",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<List<Service>>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody()).isNotEmpty();
        Assertions.assertThat(response.getBody()).hasSize(5);
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-services.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = "DELETE FROM service", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testFetchService() {
        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        ResponseEntity<Service> response = restTemplate.exchange(
            createURLWithPort("service/") + "fetch/5111",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<Service>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody().getServicename()).isEqualTo("Funky Service");
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-services.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = "DELETE FROM service", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testDeleteService() {
        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        restTemplate.exchange(
            createURLWithPort("service/") + "delete/5111",
            HttpMethod.DELETE,
            entity,
            new ParameterizedTypeReference<Void>() {});

        // verify deletion
        ResponseEntity<List<Service>> response = restTemplate.exchange(
            createURLWithPort("service/") + "list",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<List<Service>>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody()).hasSize(4);
        Assertions.assertThat(response.getBody()).isNotEmpty();
    }

    @Test
    @Sql(statements = "DELETE FROM service", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testCreateService() throws Exception {
        Service newby = new Service();
        newby.setServicename("Nullpointer service");

        HttpEntity<String> entity = new HttpEntity<>(objectMapper.writeValueAsString(newby), createHeadersWithToken(UserRole.ROLE_ADMIN));

        ResponseEntity<Service> service = restTemplate.exchange(
            createURLWithPort("service/") + "save",
            HttpMethod.POST,
            entity,
            new ParameterizedTypeReference<Service>() {});

        Assertions.assertThat(service.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(service.getBody()).isNotNull();

        // verify creation
        ResponseEntity<List<Service>> response = restTemplate.exchange(
            createURLWithPort("service/") + "list",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<List<Service>>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody()).hasSize(1);
        Assertions.assertThat(response.getBody()).isNotEmpty();
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-services.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = "DELETE FROM service", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testUpdateService() throws Exception {
        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        // fetch funky service
        ResponseEntity<Service> response = restTemplate.exchange(
            createURLWithPort("service/") + "fetch/5111",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<Service>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody().getServicename()).isEqualTo("Funky Service");

        // update funky service
        Service service = response.getBody();
        service.setServicename("Even funkier Service");

        entity = new HttpEntity<>(objectMapper.writeValueAsString(service), createHeadersWithToken(UserRole.ROLE_ADMIN));

        response = restTemplate.exchange(
            createURLWithPort("service/") + "save",
            HttpMethod.POST,
            entity,
            new ParameterizedTypeReference<Service>() {});

        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();

        // verify funky service
        response = restTemplate.exchange(
            createURLWithPort("service/") + "fetch/5111",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<Service>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody().getServicename()).isEqualTo("Even funkier Service");
    }

    @Test
    @Sql(statements = {"DELETE FROM service_settings", "DELETE FROM service"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testSaveDayAccurateRange() throws Exception {
        Service service = new Service();
        service.setServicename("Season service");
        service.setSettings(java.util.Set.of(settings("04-01", "10-15")));

        HttpEntity<String> entity = new HttpEntity<>(objectMapper.writeValueAsString(service), createHeadersWithToken(UserRole.ROLE_ADMIN));
        ResponseEntity<Service> response = restTemplate.exchange(
            createURLWithPort("service/") + "save", HttpMethod.POST, entity, new ParameterizedTypeReference<Service>() {});

        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody().getSettings()).singleElement()
            .satisfies(s -> {
                Assertions.assertThat(s.getRangeFrom()).isEqualTo("04-01");
                Assertions.assertThat(s.getRangeTo()).isEqualTo("10-15");
            });
    }

    @Test
    @Sql(statements = {"DELETE FROM service_settings", "DELETE FROM service"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testSaveRejectsInvalidRange() throws Exception {
        Service service = new Service();
        service.setServicename("Broken service");
        service.setSettings(java.util.Set.of(settings("04-01", "04-31")));

        HttpEntity<String> entity = new HttpEntity<>(objectMapper.writeValueAsString(service), createHeadersWithToken(UserRole.ROLE_ADMIN));
        ResponseEntity<String> response = restTemplate.exchange(
            createURLWithPort("service/") + "save", HttpMethod.POST, entity, String.class);

        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    private static ServiceSettings settings(String from, String to) {
        ServiceSettings settings = new ServiceSettings();
        settings.setRangeFrom(from);
        settings.setRangeTo(to);
        settings.setMandatoryAssignees(2);
        settings.setSaturdays(true);
        settings.setSundays(true);
        settings.setStartTime(java.time.LocalTime.of(9, 0));
        settings.setEndTime(java.time.LocalTime.of(17, 0));
        return settings;
    }
}
