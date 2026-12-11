package de.ct.manager.schedule.request;

import java.util.HashMap;
import java.util.Map;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/** Super administrators hear of new bug reports and feature requests, authors of a changed status. */
@SuppressWarnings("null") // null warnings in assertions are false-positives
class RequestNotificationIntegrationTest extends AbstractIntegrationTest {

    private static final UserRole ADMIN = UserRole.ROLE_ADMIN;
    private static final UserRole USER = UserRole.ROLE_USER;
    /** The open bug of test-requests.sql, written by test@test.com (participant 4711) in these tests. */
    private static final String OPEN_BUG = "1a2b3c4d-5678-90ab-cdef-1234567890ab";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    private JsonNode notifications(UserRole role) throws Exception {
        ResponseEntity<String> response = call(HttpMethod.GET, "notifications", role, null);
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return objectMapper.readTree(response.getBody());
    }

    private void authoredByTheUser() {
        jdbcTemplate.update("UPDATE request SET participant_id = '4711' WHERE id = ?", OPEN_BUG);
    }

    private JsonNode fetch(String id) throws Exception {
        return objectMapper.readTree(call(HttpMethod.GET, "request/fetch/" + id, ADMIN, null).getBody());
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-requests.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = { "DELETE FROM user_notification", "DELETE FROM request_comment", "DELETE FROM request", "DELETE FROM participant", "DELETE FROM auth_user_roles WHERE role_id = '00000000-0000-0000-0000-000000000006'" },
            executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testSuperAdministratorsHearOfANewRequest() throws Exception {
        Map<String, Object> request = new HashMap<>();
        request.put("headline", "Knopf fehlt");
        request.put("description", "Der Knopf zum Speichern fehlt.");
        request.put("type", "FEATURE");
        request.put("author", Map.of("id", "4711"));
        ResponseEntity<String> saved = call(HttpMethod.POST, "request/save", USER, request);
        Assertions.assertThat(saved.getStatusCode()).isEqualTo(HttpStatus.OK);
        String id = objectMapper.readTree(saved.getBody()).get("id").asText();

        JsonNode admin = notifications(ADMIN);
        Assertions.assertThat(admin.get("unreadCount").asLong()).isEqualTo(1);
        JsonNode item = admin.get("items").get(0);
        Assertions.assertThat(item.get("type").asText()).isEqualTo("REQUEST_CREATED");
        Assertions.assertThat(item.at("/request/id").asText()).isEqualTo(id);
        Assertions.assertThat(item.at("/request/headline").asText()).isEqualTo("Knopf fehlt");
        Assertions.assertThat(item.at("/request/type").asText()).isEqualTo("FEATURE");
        Assertions.assertThat(item.at("/request/status").asText()).isEqualTo("OPEN");
        Assertions.assertThat(item.at("/actor/name").asText()).isEqualTo("Duck, Donald");
        // the author is not told of their own request
        Assertions.assertThat(notifications(USER).get("unreadCount").asLong()).isZero();

        // editing it is no new request
        JsonNode stored = fetch(id);
        ((tools.jackson.databind.node.ObjectNode) stored).put("headline", "Speichern-Knopf fehlt");
        Assertions.assertThat(restTemplate.exchange(createURLWithPort("request/save"), HttpMethod.POST,
                new HttpEntity<>(stored.toString(), createHeadersWithToken(USER)), String.class).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(notifications(ADMIN).get("unreadCount").asLong()).isEqualTo(1);

        // deleting the request removes its notifications
        Assertions.assertThat(call(HttpMethod.DELETE, "request/delete/" + id, ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(notifications(ADMIN).get("items")).isEmpty();
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-requests.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = { "DELETE FROM user_notification", "DELETE FROM request_comment", "DELETE FROM request", "DELETE FROM participant", "DELETE FROM auth_user_roles WHERE role_id = '00000000-0000-0000-0000-000000000006'" },
            executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testAnAdministratorCreatingARequestIsNotToldOfIt() throws Exception {
        Map<String, Object> request = Map.of("headline", "Neu", "description", "Text", "type", "BUG");
        Assertions.assertThat(call(HttpMethod.POST, "request/save", ADMIN, request).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(notifications(ADMIN).get("items")).isEmpty();
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-requests.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = { "DELETE FROM user_notification", "DELETE FROM request_comment", "DELETE FROM request", "DELETE FROM participant", "DELETE FROM auth_user_roles WHERE role_id = '00000000-0000-0000-0000-000000000006'" },
            executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testTheAuthorHearsOfAClosedOrRejectedRequest() throws Exception {
        authoredByTheUser();
        ResponseEntity<String> closed = call(HttpMethod.POST, "request/" + OPEN_BUG + "/comments", ADMIN,
                Map.of("content", "Behoben in Version 2", "status", "CLOSED"));
        Assertions.assertThat(closed.getStatusCode()).as(closed.getBody()).isEqualTo(HttpStatus.OK);

        JsonNode user = notifications(USER);
        Assertions.assertThat(user.get("unreadCount").asLong()).isEqualTo(1);
        JsonNode item = user.get("items").get(0);
        Assertions.assertThat(item.get("type").asText()).isEqualTo("REQUEST_STATUS_CHANGED");
        Assertions.assertThat(item.at("/request/id").asText()).isEqualTo(OPEN_BUG);
        Assertions.assertThat(item.at("/request/status").asText()).isEqualTo("CLOSED");
        Assertions.assertThat(item.at("/actor/name").asText()).isEqualTo("admin@test.de");
        Assertions.assertThat(notifications(ADMIN).get("items")).isEmpty();

        // a comment without status change tells nobody anything
        jdbcTemplate.update("UPDATE request SET status = 'OPEN' WHERE id = ?", OPEN_BUG);
        Assertions.assertThat(call(HttpMethod.POST, "request/" + OPEN_BUG + "/comments", ADMIN, Map.of("content", "Nachfrage")).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        Assertions.assertThat(notifications(USER).get("items")).hasSize(1);
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-requests.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = { "DELETE FROM user_notification", "DELETE FROM request_comment", "DELETE FROM request", "DELETE FROM participant", "DELETE FROM auth_user_roles WHERE role_id = '00000000-0000-0000-0000-000000000006'" },
            executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testTheAuthorHearsOfEveryStatusAsItWasSet() throws Exception {
        authoredByTheUser();
        Assertions.assertThat(call(HttpMethod.PUT, "request/" + OPEN_BUG + "/status", ADMIN, Map.of("status", "IN_PROGRESS")).getStatusCode()).isEqualTo(HttpStatus.OK);
        // setting the same status again and saving are no change
        Assertions.assertThat(call(HttpMethod.PUT, "request/" + OPEN_BUG + "/status", ADMIN, Map.of("status", "IN_PROGRESS")).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(save(fetch(OPEN_BUG)).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(call(HttpMethod.POST, "request/" + OPEN_BUG + "/comments", ADMIN, Map.of("content", "Abgelehnt", "status", "REJECTED"))
                .getStatusCode()).isEqualTo(HttpStatus.OK);

        JsonNode items = notifications(USER).get("items");
        Assertions.assertThat(items).hasSize(2);
        // latest first, each with the status it was set to
        Assertions.assertThat(items.at("/0/request/status").asText()).isEqualTo("REJECTED");
        Assertions.assertThat(items.at("/1/request/status").asText()).isEqualTo("IN_PROGRESS");
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-requests.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = { "DELETE FROM user_notification", "DELETE FROM request_comment", "DELETE FROM request", "DELETE FROM participant", "DELETE FROM auth_user_roles WHERE role_id = '00000000-0000-0000-0000-000000000006'" },
            executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testRequestsWithoutAuthorTellNobody() throws Exception {
        Assertions.assertThat(call(HttpMethod.POST, "request/" + OPEN_BUG + "/comments", ADMIN, Map.of("content", "Erledigt", "status", "CLOSED"))
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(notifications(USER).get("items")).isEmpty();
        Assertions.assertThat(notifications(ADMIN).get("items")).isEmpty();
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-requests.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(statements = { "DELETE FROM user_notification", "DELETE FROM request_comment", "DELETE FROM request", "DELETE FROM participant", "DELETE FROM auth_user_roles WHERE role_id = '00000000-0000-0000-0000-000000000006'" }, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testAdministratorsOfTheClubWithoutThePlatformRoleHearNothing() throws Exception {
        jdbcTemplate.update("DELETE FROM auth_user_roles WHERE role_id = ?", "00000000-0000-0000-0000-000000000006");

        Assertions.assertThat(call(HttpMethod.POST, "request/save", USER, Map.of("headline", "Neu", "description", "Text", "type", "BUG")).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        Assertions.assertThat(notifications(ADMIN).get("items")).isEmpty();
    }

    private ResponseEntity<String> save(JsonNode request) {
        org.springframework.http.HttpHeaders headers = createHeadersWithToken(ADMIN);
        return restTemplate.exchange(createURLWithPort("request/save"), HttpMethod.POST, new HttpEntity<>(request.toString(), headers), String.class);
    }
}
