package de.ct.manager.schedule.request;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
import de.ct.manager.schedule.util.RestPageImpl;

@SuppressWarnings("null") // null warnings in assertions are false-positives
class RequestIntegrationTest extends AbstractIntegrationTest {

    @Test
    @Sql(scripts = "classpath:scripts/test-requests.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = { "DELETE FROM request", "DELETE FROM participant", "DELETE FROM auth_user_roles WHERE role_id = '00000000-0000-0000-0000-000000000006'" }, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testPageRequestsWithoutParams() {
        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        ResponseEntity<RestPageImpl<Request>> response = restTemplate.exchange(
            createURLWithPort("request/") + "page",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<RestPageImpl<Request>>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody().getNumberOfElements()).isEqualTo(5);
        Assertions.assertThat(response.getBody().getContent()).isNotEmpty();
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-requests.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = { "DELETE FROM request", "DELETE FROM participant", "DELETE FROM auth_user_roles WHERE role_id = '00000000-0000-0000-0000-000000000006'" }, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testPageRequestsWithoutParamsAsUser() {
        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_USER));

        ResponseEntity<RestPageImpl<Request>> response = restTemplate.exchange(
            createURLWithPort("request/") + "page",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<RestPageImpl<Request>>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody().getNumberOfElements()).isEqualTo(0);
        Assertions.assertThat(response.getBody().getContent()).isEmpty();
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-requests.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = { "DELETE FROM request", "DELETE FROM participant", "DELETE FROM auth_user_roles WHERE role_id = '00000000-0000-0000-0000-000000000006'" }, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testPageRequestsWithParams() {
        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        ResponseEntity<RestPageImpl<Request>> response = restTemplate.exchange(
            createURLWithPort("request/") + "page?page=0&size=3&sort=createdAt,desc",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<RestPageImpl<Request>>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody().getNumberOfElements()).isEqualTo(3);
        Assertions.assertThat(response.getBody().getContent()).isNotEmpty();
        Assertions.assertThat(response.getBody().getContent().getFirst().getHeadline()).isEqualTo("Bug in Login");
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-requests.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = { "DELETE FROM request", "DELETE FROM participant", "DELETE FROM auth_user_roles WHERE role_id = '00000000-0000-0000-0000-000000000006'" }, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testListRequests() {
        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        ResponseEntity<List<Request>> response = restTemplate.exchange(
            createURLWithPort("request/") + "list",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<List<Request>>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody()).hasSize(5);
        Assertions.assertThat(response.getBody()).isNotEmpty();
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-requests.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = { "DELETE FROM request", "DELETE FROM participant", "DELETE FROM auth_user_roles WHERE role_id = '00000000-0000-0000-0000-000000000006'" }, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testListRequestsAsUser() {
        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_USER));

        ResponseEntity<List<Request>> response = restTemplate.exchange(
            createURLWithPort("request/") + "list",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<List<Request>>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody()).hasSize(0);
        Assertions.assertThat(response.getBody()).isEmpty();
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-requests.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = { "DELETE FROM request", "DELETE FROM participant", "DELETE FROM auth_user_roles WHERE role_id = '00000000-0000-0000-0000-000000000006'" }, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testFetchRequest() {
        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        ResponseEntity<Request> response = restTemplate.exchange(
            createURLWithPort("request/") + "fetch/3c4d5e6f-7890-12cd-efgh-3456789012cd",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<Request>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody().getHeadline()).isEqualTo("UI Improvement: Button Alignment");
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-requests.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = { "DELETE FROM request", "DELETE FROM participant", "DELETE FROM auth_user_roles WHERE role_id = '00000000-0000-0000-0000-000000000006'" }, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testDeleteRequest() {
        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        restTemplate.exchange(
            createURLWithPort("request/") + "delete/3c4d5e6f-7890-12cd-efgh-3456789012cd",
            HttpMethod.DELETE,
            entity,
            new ParameterizedTypeReference<Void>() {});

        // verify deletion
        ResponseEntity<List<Request>> response = restTemplate.exchange(
            createURLWithPort("request/") + "list",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<List<Request>>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody()).hasSize(4);
        Assertions.assertThat(response.getBody()).isNotEmpty();
    }

    @Test
    @Sql(statements = "INSERT INTO participant (id, version, firstname, lastname, email, availability_override, date_of_birth) VALUES ('4711', 0, 'Donald', 'Duck', 'TEST@test.com', 'AVAILABLE', '1934-06-09')",
            executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = { "DELETE FROM user_notification", "DELETE FROM request", "DELETE FROM participant" }, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testCreateRequest() throws Exception {
        Request newby = new Request();
        newby.setHeadline("Anger Management");
        newby.setDescription("What the world could look like if we all just got along.");
        // a new request is open, whatever is sent
        newby.setStatus(RequestStatus.CLOSED);

        HttpEntity<String> entity = new HttpEntity<>(objectMapper.writeValueAsString(newby), createHeadersWithToken(UserRole.ROLE_USER));

        ResponseEntity<Request> request = restTemplate.exchange(
            createURLWithPort("request/") + "save",
            HttpMethod.POST,
            entity,
            new ParameterizedTypeReference<Request>() {});

        Assertions.assertThat(request.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(request.getBody().getStatus()).isEqualTo(RequestStatus.OPEN);
        Assertions.assertThat(request.getBody().isEditable()).isTrue();
        Assertions.assertThat(request.getBody().getCreatedAt()).isCloseTo(Instant.now(), Assertions.within(1, ChronoUnit.MINUTES));

        // the author is the signed in user, who finds it in their list, with the name of their member (e-mail ignoring case)
        Assertions.assertThat(jdbcTemplate.queryForMap("SELECT author_user_id, tenant_id FROM request"))
                .containsEntry("AUTHOR_USER_ID", "1234").containsEntry("TENANT_ID", de.ct.manager.schedule.tenant.CurrentTenant.LANGENSELBOLD);
        ResponseEntity<List<Request>> response = restTemplate.exchange(
            createURLWithPort("request/") + "list",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<List<Request>>() {});

        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).hasSize(1);
        Assertions.assertThat(response.getBody().getFirst().getAuthorName()).isEqualTo("Duck, Donald");
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-requests.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = { "DELETE FROM request", "DELETE FROM participant", "DELETE FROM auth_user_roles WHERE role_id = '00000000-0000-0000-0000-000000000006'" }, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testUpdateRequest() throws Exception {
        HttpEntity<String> entity = new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN));

        // fetch
        ResponseEntity<Request> response = restTemplate.exchange(
            createURLWithPort("request/") + "fetch/1a2b3c4d-5678-90ab-cdef-1234567890ab",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<Request>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody().getHeadline()).isEqualTo("Bug in Login");

        // update
        Request request = response.getBody();
        request.setHeadline("Major bug in Login");

        entity = new HttpEntity<>(objectMapper.writeValueAsString(request), createHeadersWithToken(UserRole.ROLE_ADMIN));

        response = restTemplate.exchange(
            createURLWithPort("request/") + "save",
            HttpMethod.POST,
            entity,
            new ParameterizedTypeReference<Request>() {});

        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();

        // verify
        response = restTemplate.exchange(
            createURLWithPort("request/") + "fetch/1a2b3c4d-5678-90ab-cdef-1234567890ab",
            HttpMethod.GET,
            entity,
            new ParameterizedTypeReference<Request>() {});

        Assertions.assertThat(response).isNotNull();
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getBody()).isNotNull();
        Assertions.assertThat(response.getBody().getHeadline()).isEqualTo("Major bug in Login");
    }

    private static final String OPEN_BUG = "1a2b3c4d-5678-90ab-cdef-1234567890ab";
    private static final String CLOSED_ONE = "3c4d5e6f-7890-12cd-efgh-3456789012cd";

    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-requests.sql", statements = "UPDATE request SET author_user_id = '1234' WHERE id = '1a2b3c4d-5678-90ab-cdef-1234567890ab'",
            executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = { "DELETE FROM user_notification", "DELETE FROM request_comment", "DELETE FROM request", "DELETE FROM participant", "DELETE FROM auth_user_roles WHERE role_id = '00000000-0000-0000-0000-000000000006'" }, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testOwnersReadEditAndDeleteTheirOwnRequestsButNeverSetTheStatus() throws Exception {
        tools.jackson.databind.JsonNode page = objectMapper.readTree(call(HttpMethod.GET, "request/page", UserRole.ROLE_USER, null).getBody());
        Assertions.assertThat(page.get("totalElements").asInt()).isEqualTo(1);
        Assertions.assertThat(page.at("/content/0/editable").asBoolean()).isTrue();

        // saving changes the text, not the status
        tools.jackson.databind.node.ObjectNode own = (tools.jackson.databind.node.ObjectNode) objectMapper.readTree(
                call(HttpMethod.GET, "request/fetch/" + OPEN_BUG, UserRole.ROLE_USER, null).getBody());
        own.put("headline", "Login still broken");
        own.put("status", "CLOSED");
        ResponseEntity<String> saved = call(HttpMethod.POST, "request/save", UserRole.ROLE_USER, own.toString());
        Assertions.assertThat(saved.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(objectMapper.readTree(saved.getBody()).get("headline").asText()).isEqualTo("Login still broken");
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT status FROM request WHERE id = ?", String.class, OPEN_BUG)).isEqualTo("OPEN");
        Assertions.assertThat(call(HttpMethod.PUT, "request/" + OPEN_BUG + "/status", UserRole.ROLE_USER, java.util.Map.of("status", "CLOSED")).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        // requests of others do not exist for them
        Assertions.assertThat(call(HttpMethod.GET, "request/fetch/" + CLOSED_ONE, UserRole.ROLE_USER, null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        tools.jackson.databind.node.ObjectNode foreign = (tools.jackson.databind.node.ObjectNode) objectMapper.readTree(
                call(HttpMethod.GET, "request/fetch/" + CLOSED_ONE, UserRole.ROLE_ADMIN, null).getBody());
        foreign.put("headline", "hijacked");
        Assertions.assertThat(call(HttpMethod.POST, "request/save", UserRole.ROLE_USER, foreign.toString()).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(call(HttpMethod.DELETE, "request/delete/" + CLOSED_ONE, UserRole.ROLE_USER, null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT headline FROM request WHERE id = ?", String.class, CLOSED_ONE)).isNotEqualTo("hijacked");

        Assertions.assertThat(call(HttpMethod.DELETE, "request/delete/" + OPEN_BUG, UserRole.ROLE_USER, null).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM request", Integer.class)).isEqualTo(4);
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-requests.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = { "DELETE FROM user_notification", "DELETE FROM request_comment", "DELETE FROM request", "DELETE FROM participant", "DELETE FROM auth_user_roles WHERE role_id = '00000000-0000-0000-0000-000000000006'" }, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testAdministratorsOfTheClubWithoutThePlatformRoleAreMembersHere() throws Exception {
        jdbcTemplate.update("DELETE FROM auth_user_roles WHERE role_id = ?", "00000000-0000-0000-0000-000000000006");

        Assertions.assertThat(objectMapper.readTree(call(HttpMethod.GET, "request/page", UserRole.ROLE_ADMIN, null).getBody()).get("totalElements").asInt()).isZero();
        Assertions.assertThat(call(HttpMethod.GET, "request/fetch/" + OPEN_BUG, UserRole.ROLE_ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(call(HttpMethod.DELETE, "request/delete/" + OPEN_BUG, UserRole.ROLE_ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(call(HttpMethod.POST, "request/" + OPEN_BUG + "/comments", UserRole.ROLE_ADMIN, java.util.Map.of("content", "x", "status", "CLOSED"))
                .getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(call(HttpMethod.PUT, "request/" + OPEN_BUG + "/status", UserRole.ROLE_ADMIN, java.util.Map.of("status", "CLOSED")).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM request", Integer.class)).isEqualTo(5);
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-requests.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = { "DELETE FROM user_notification", "DELETE FROM request_comment", "DELETE FROM request", "DELETE FROM participant", "DELETE FROM auth_user_roles WHERE role_id = '00000000-0000-0000-0000-000000000006'" }, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testSuperAdministratorsSetTheStatus() throws Exception {
        ResponseEntity<String> changed = call(HttpMethod.PUT, "request/" + OPEN_BUG + "/status", UserRole.ROLE_ADMIN, java.util.Map.of("status", "IN_PROGRESS"));
        Assertions.assertThat(changed.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(objectMapper.readTree(changed.getBody()).get("status").asText()).isEqualTo("IN_PROGRESS");
        Assertions.assertThat(call(HttpMethod.PUT, "request/" + OPEN_BUG + "/status", UserRole.ROLE_ADMIN, "{}").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.PUT, "request/nope/status", UserRole.ROLE_ADMIN, java.util.Map.of("status", "CLOSED")).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }
}
