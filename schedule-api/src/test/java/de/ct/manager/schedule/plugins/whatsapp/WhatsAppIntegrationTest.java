package de.ct.manager.schedule.plugins.whatsapp;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import com.sun.net.httpserver.HttpServer;

import de.ct.manager.schedule.settings.SettingConstants;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import tools.jackson.databind.JsonNode;

/** The WhatsApp gateway in the settings, and the notifications that go through it (a small HTTP server plays the gateway). */
class WhatsAppIntegrationTest extends AbstractIntegrationTest {

    private static final String KEY = "Geheim%@7&x";

    private static final String APP = "https://verein.example.org";

    private record Received(String path, String key, JsonNode body) {
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private Tenants tenants;

    private final BlockingQueue<Received> received = new LinkedBlockingQueue<>();
    private volatile int answer = 200;
    private HttpServer server;
    private Set<ClubModule> modulesBefore;

    @BeforeEach
    void setUp() throws Exception {
        modulesBefore = tenants.modules(TestTenant.ID);
        tenants.setModules(TestTenant.ID, EnumSet.allOf(ClubModule.class));
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            received.add(new Received(exchange.getRequestURI().getPath(), exchange.getRequestHeaders().getFirst("x-api-key"),
                    objectMapper.readTree(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8))));
            if (answer == 302) {
                exchange.getResponseHeaders().add("Location", "/elsewhere");
            }
            exchange.sendResponseHeaders(answer, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void cleanUp() {
        server.stop(0);
        for (String table : List.of("user_notification", "club_event", "maintenance_defect_event", "maintenance_defect", "maintenance_aircraft", "request", "participant")) {
            jdbcTemplate.update("DELETE FROM " + table);
        }
        jdbcTemplate.update("DELETE FROM common_settings");
        jdbcTemplate.update("UPDATE auth_user SET super_admin = FALSE, whatsapp_notifications = TRUE");
        tenants.setModules(TestTenant.ID, modulesBefore);
    }

    private String gatewayUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/client/sendMessage/ABCD";
    }

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    private JsonNode saveGateway() {
        ResponseEntity<String> response = call(HttpMethod.PUT, "settings/whatsapp", UserRole.ROLE_ADMIN, Map.of("url", gatewayUrl(), "appUrl", APP + "/", "apiKey", " " + KEY + " "));
        Assertions.assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(HttpStatus.OK);
        return objectMapper.readTree(response.getBody());
    }

    private void member(String id, String email, String mobileNumber) {
        jdbcTemplate.update("INSERT INTO participant (id, version, firstname, lastname, email, date_of_birth, mobile_number, phone_number) VALUES (?, 0, 'Eva', 'Muster', ?, '1980-01-01', ?, '030 12345')",
                id, email, mobileNumber);
    }

    /** Told to the administrator of the tests. */
    private void reportDefect() {
        if (jdbcTemplate.queryForObject("SELECT count(*) FROM maintenance_aircraft", Integer.class) == 0) {
            jdbcTemplate.update("INSERT INTO maintenance_aircraft (id, version, category, registration, aircraft_type, created_at) VALUES ('w-a', 0, 'AIRCRAFT', 'D-1234', 'ASK 21', '2026-05-03 10:00:00+02')");
        }
        ResponseEntity<String> response = call(HttpMethod.POST, "maintenance/aircraft/w-a/defects", UserRole.ROLE_USER, Map.of("title", "Riss", "priority", "HIGH"));
        Assertions.assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(HttpStatus.CREATED);
    }

    private void createEvent() {
        ResponseEntity<String> response = call(HttpMethod.POST, "events", UserRole.ROLE_ADMIN, new HashMap<>(Map.of("name", "Versammlung", "startsAt", "2099-03-06T19:00", "joinMode", "CODE")));
        Assertions.assertThat(response.getStatusCode().is2xxSuccessful()).as(response.getBody()).isTrue();
    }

    private void expectNoMessage() throws InterruptedException {
        Assertions.assertThat(received.poll(Duration.ofMillis(700).toMillis(), TimeUnit.MILLISECONDS)).isNull();
    }

    @Test
    void testTheKeyIsStoredEncryptedAndNeverReturned() {
        JsonNode saved = saveGateway();
        Assertions.assertThat(saved.get("url").asString()).isEqualTo(gatewayUrl());
        Assertions.assertThat(saved.get("appUrl").asString()).isEqualTo(APP);
        Assertions.assertThat(saved.get("keySet").asBoolean()).isTrue();
        Assertions.assertThat(saved.get("unreadable").asBoolean()).isFalse();
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT setting_value FROM common_settings WHERE setting_key = ?", String.class, SettingConstants.WHATSAPP_API_KEY))
                .startsWith("v2:").doesNotContain(KEY);
        Assertions.assertThat(saved.toString()).doesNotContain(KEY).doesNotContain("v2:");
        Assertions.assertThat(call(HttpMethod.GET, "settings/whatsapp", UserRole.ROLE_ADMIN, null).getBody()).doesNotContain(KEY).doesNotContain("v2:");
        Assertions.assertThat(call(HttpMethod.GET, "settings/common-settings", UserRole.ROLE_ADMIN, null).getBody()).doesNotContain("whatsapp");
        Assertions.assertThat(call(HttpMethod.POST, "settings/common-settings", UserRole.ROLE_ADMIN,
                List.of(Map.of("settingKey", SettingConstants.WHATSAPP_URL, "settingValue", "http://example.org"))).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        JsonNode removed = objectMapper.readTree(call(HttpMethod.DELETE, "settings/whatsapp", UserRole.ROLE_ADMIN, null).getBody());
        Assertions.assertThat(removed.get("url").isNull()).isTrue();
        Assertions.assertThat(removed.get("keySet").asBoolean()).isFalse();
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM common_settings", Integer.class)).isZero();
    }

    @Test
    void testOnlyAdministratorsAndOnlyWithAddressAndKey() {
        Map<String, String> valid = Map.of("url", gatewayUrl(), "appUrl", APP, "apiKey", KEY);
        Assertions.assertThat(call(HttpMethod.GET, "settings/whatsapp", UserRole.ROLE_USER, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(call(HttpMethod.PUT, "settings/whatsapp", UserRole.ROLE_USER, valid).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(call(HttpMethod.DELETE, "settings/whatsapp", UserRole.ROLE_USER, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        for (Map<String, String> invalid : List.of(Map.of("url", gatewayUrl(), "appUrl", APP), Map.of("appUrl", APP, "apiKey", KEY), Map.of("url", gatewayUrl(), "apiKey", KEY),
                Map.of("url", gatewayUrl(), "appUrl", APP, "apiKey", "a b"), Map.of("url", gatewayUrl(), "appUrl", "javascript:alert(1)", "apiKey", KEY),
                Map.of("url", "127.0.0.1:8085", "appUrl", APP, "apiKey", KEY), Map.of("url", "file:///etc/passwd", "appUrl", APP, "apiKey", KEY), Map.of("url", "http://user:pw@host/", "appUrl", APP, "apiKey", KEY),
                Map.of("url", "http://", "appUrl", APP, "apiKey", KEY))) {
            Assertions.assertThat(call(HttpMethod.PUT, "settings/whatsapp", UserRole.ROLE_ADMIN, invalid).getStatusCode()).as(invalid.toString()).isEqualTo(HttpStatus.BAD_REQUEST);
        }
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM common_settings WHERE setting_key LIKE 'whatsapp%'", Integer.class)).isZero();
    }

    @Test
    void testANotificationGoesToTheMobileNumberOfTheMember() throws Exception {
        saveGateway();
        // the e-mail address is compared ignoring case
        member("w-1", "Admin@test.de", "0173 / 123 45 67");
        reportDefect();

        Received message = received.poll(10, TimeUnit.SECONDS);
        Assertions.assertThat(message).isNotNull();
        Assertions.assertThat(message.path()).isEqualTo("/client/sendMessage/ABCD");
        Assertions.assertThat(message.key()).isEqualTo(KEY);
        Assertions.assertThat(message.body().size()).isEqualTo(3);
        Assertions.assertThat(message.body().get("chatId").asString()).isEqualTo("491731234567@c.us");
        Assertions.assertThat(message.body().get("contentType").asString()).isEqualTo("string");
        Assertions.assertThat(message.body().get("content").asString()).isEqualTo("test@test.com hat einen neuen Mangel gemeldet\nD-1234 · Riss\n"
                + APP + "/maintenance/defects?defect=" + jdbcTemplate.queryForObject("SELECT id FROM maintenance_defect", String.class));
        expectNoMessage();
    }

    @Test
    void testNothingIsSentWithoutMobileNumberOrGateway() throws Exception {
        member("w-1", "admin@test.de", "0173 1234567");
        reportDefect();
        expectNoMessage();

        saveGateway();
        jdbcTemplate.update("UPDATE participant SET mobile_number = NULL");
        reportDefect();
        expectNoMessage();
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM user_notification WHERE type = 'DEFECT_REPORTED'", Integer.class)).isEqualTo(2);
    }

    @Test
    void testNothingIsSentToMembersWhoSwitchedItOff() throws Exception {
        JsonNode settings = objectMapper.readTree(call(HttpMethod.GET, "user/me/settings", UserRole.ROLE_ADMIN, null).getBody());
        Assertions.assertThat(settings.get("whatsAppNotifications").asBoolean()).isTrue();
        Assertions.assertThat(settings.get("whatsAppAvailable").asBoolean()).isFalse();
        saveGateway();
        jdbcTemplate.update("UPDATE auth_user SET super_admin = TRUE WHERE username = 'admin@test.de'");
        member("w-1", "admin@test.de", "0173 1234567");

        settings = objectMapper.readTree(call(HttpMethod.PUT, "user/me/whatsapp-notifications", UserRole.ROLE_ADMIN, Map.of("enabled", false)).getBody());
        Assertions.assertThat(settings.get("whatsAppNotifications").asBoolean()).isFalse();
        Assertions.assertThat(settings.get("whatsAppAvailable").asBoolean()).isTrue();
        // neither the ones of the club nor the ones of the bug list, but the bell still has both
        reportDefect();
        call(HttpMethod.POST, "request/save", UserRole.ROLE_USER, Map.of("headline", "Knopf fehlt", "description", "Text", "type", "BUG"));
        expectNoMessage();
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM user_notification", Integer.class)).isEqualTo(2);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM auth_user WHERE NOT whatsapp_notifications", Integer.class)).isEqualTo(1);

        call(HttpMethod.PUT, "user/me/whatsapp-notifications", UserRole.ROLE_ADMIN, Map.of("enabled", true));
        reportDefect();
        Assertions.assertThat(received.poll(10, TimeUnit.SECONDS)).isNotNull();
    }

    @Test
    void testAdministratorsDecideWhileWorkingAsTheMember() {
        Assertions.assertThat(call(HttpMethod.PUT, "user/me/whatsapp-notifications", UserRole.ROLE_USER, Map.of()).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        String token = objectMapper.readTree(call(HttpMethod.POST, "user/1234/impersonate", UserRole.ROLE_ADMIN, null).getBody()).get("token").asString();
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        Assertions.assertThat(restTemplate.exchange(createURLWithPort("user/me/whatsapp-notifications"), HttpMethod.PUT, new HttpEntity<>(Map.of("enabled", false), headers), String.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        // of the member, not of the administrator
        Assertions.assertThat(jdbcTemplate.queryForList("SELECT username FROM auth_user WHERE NOT whatsapp_notifications", String.class)).containsExactly("test@test.com");
    }

    @Test
    void testEventsAreOnlyShownInTheHeader() throws Exception {
        saveGateway();
        member("w-1", "test@test.com", "0173 1234567");
        createEvent();
        expectNoMessage();
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM user_notification WHERE user_id = '1234' AND type = 'EVENT_PUBLISHED'", Integer.class)).isEqualTo(1);
    }

    @Test
    void testSuperAdministratorsHearOfTheBugList() throws Exception {
        saveGateway();
        jdbcTemplate.update("UPDATE auth_user SET super_admin = TRUE WHERE username = 'admin@test.de'");
        member("w-1", "test@test.com", null);
        member("w-2", "admin@test.de", "+49 (0)170 7654321");
        Assertions.assertThat(call(HttpMethod.POST, "request/save", UserRole.ROLE_USER, Map.of("headline", "Knopf fehlt", "description", "Text", "type", "BUG")).getStatusCode())
                .isEqualTo(HttpStatus.OK);

        Received message = received.poll(10, TimeUnit.SECONDS);
        Assertions.assertThat(message).isNotNull();
        Assertions.assertThat(message.body().get("chatId").asString()).isEqualTo("491707654321@c.us");
        Assertions.assertThat(message.body().get("content").asString()).isEqualTo("Eva Muster hat einen neuen Bug/Feature Request gemeldet\nBug · Knopf fehlt\n"
                + APP + "/request/list?request=" + jdbcTemplate.queryForObject("SELECT id FROM request", String.class));
    }

    @Test
    void testAFailingGatewayBreaksNothingAndRedirectsAreNotFollowed() throws Exception {
        saveGateway();
        member("w-1", "admin@test.de", "0173 1234567");
        for (int status : new int[] { 500, 302 }) {
            answer = status;
            reportDefect();
            Assertions.assertThat(received.poll(10, TimeUnit.SECONDS)).isNotNull();
            expectNoMessage();
        }
        server.stop(0);
        reportDefect();
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM user_notification WHERE type = 'DEFECT_REPORTED'", Integer.class)).isEqualTo(3);
    }
}
