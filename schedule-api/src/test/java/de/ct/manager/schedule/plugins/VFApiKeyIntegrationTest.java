package de.ct.manager.schedule.plugins;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.authentication.LoginRequest;
import de.ct.manager.schedule.plugins.vf.VFApiKeyStore;
import de.ct.manager.schedule.plugins.vf.VFConnector;
import de.ct.manager.schedule.plugins.vf.VFUserResponse;
import de.ct.manager.schedule.settings.SettingConstants;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import de.ct.manager.schedule.util.TestUtils;

/**
 * The Vereinsflieger API key in the settings: write only, stored encrypted after a test sign in, and it decides whether
 * members sign in through Vereinsflieger, then always with the security question. Vereinsflieger itself is mocked.
 */
@SuppressWarnings("null") // null warnings in assertions are false-positives
class VFApiKeyIntegrationTest extends AbstractIntegrationTest {

    private static final String API_KEY = "4f1c2e3d4f1c2e3d4f1c2e3d4f1c2e3d";
    private static final String ADMIN = "admin@test.de";

    @MockitoBean
    private VFConnector vfConnector;

    @Autowired
    private VFApiKeyStore store;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private de.ct.manager.schedule.util.SecretCipher cipher;

    @BeforeEach
    void setSecurityQuestion() {
        store.storeSecurityQuestion("Lieblingsfarbe?", "Blau");
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM common_settings");
    }

    private ResponseEntity<String> exchange(HttpMethod method, String path, UserRole role, Object body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    private boolean vfLogin() throws Exception {
        ResponseEntity<String> response = exchange(HttpMethod.GET, "auth/login-options", null, null);
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return objectMapper.readTree(response.getBody()).get("vfLogin").asBoolean();
    }

    private static Map<String, String> request(String apiKey) {
        return Map.of("apiKey", apiKey, "username", ADMIN, "password", "vf-passwort", "authSecret", "123456");
    }

    private void vereinsfliegerAccepts(String email) {
        VFUserResponse user = new VFUserResponse();
        user.setEmail(email);
        when(vfConnector.verify(eq(API_KEY), any())).thenReturn(user);
    }

    private ResponseEntity<String> signIn(String securityAnswer) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return restTemplate.exchange(createURLWithPort("auth/signin"), HttpMethod.POST,
                new HttpEntity<>(new LoginRequest("test@test.com", "vf-passwort", "123456", securityAnswer), headers), String.class);
    }

    private void vereinsfliegerSignsIn() {
        UserDetailsImpl details = new UserDetailsImpl("1234", "test@test.com", "x", TestUtils.createAuthorities(UserRole.ROLE_USER));
        when(vfConnector.signIn(any())).thenReturn(new UsernamePasswordAuthenticationToken(details, "x"));
    }

    private ResponseEntity<String> save(UserRole role, Object body) {
        return exchange(HttpMethod.PUT, "settings/vf-api-key", role, body);
    }

    private JsonNode status() throws Exception {
        ResponseEntity<String> response = exchange(HttpMethod.GET, "settings/vf-api-key", UserRole.ROLE_ADMIN, null);
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return objectMapper.readTree(response.getBody());
    }

    private String storedValue() {
        return jdbcTemplate.queryForObject("SELECT setting_value FROM common_settings WHERE setting_key = ?", String.class, SettingConstants.VF_API_KEY);
    }

    @Test
    void testAKeyFromBeforeTheClubsIsBoundToTheClub() {
        String former = cipher.encrypt(API_KEY, SettingConstants.VF_API_KEY);
        jdbcTemplate.update("INSERT INTO common_settings (id, version, setting_key, setting_value) VALUES ('former', 0, ?, ?)", SettingConstants.VF_API_KEY, former);

        store.atStart();

        Assertions.assertThat(storedValue()).startsWith("v2:");
        Assertions.assertThat(store.currentKey()).contains(API_KEY);
        // what the rollback restores for the old code
        String legacy = jdbcTemplate.queryForObject("SELECT legacy_value FROM common_settings WHERE id = 'former'", String.class);
        Assertions.assertThat(cipher.decrypt(legacy, SettingConstants.VF_API_KEY)).isEqualTo(API_KEY);
    }

    @Test
    void testWithoutKeyMembersSignInLocally() throws Exception {
        Assertions.assertThat(vfLogin()).isFalse();
        // the security question belongs to the Vereinsflieger sign in
        Assertions.assertThat(exchange(HttpMethod.GET, "auth/login-options", null, null).getBody()).startsWith("{\"vfLogin\":false,\"securityQuestion\":null,\"modules\":[");
        JsonNode status = status();
        Assertions.assertThat(status.get("source").asText()).isEqualTo("NONE");
        Assertions.assertThat(status.get("encryptionAvailable").asBoolean()).isTrue();
        Assertions.assertThat(status.get("unreadable").asBoolean()).isFalse();

        jdbcTemplate.update("UPDATE auth_user SET password = ? WHERE username = ?", passwordEncoder.encode("lokal"), ADMIN);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<String> signIn = restTemplate.exchange(createURLWithPort("auth/signin"), HttpMethod.POST,
                new HttpEntity<>(new LoginRequest(ADMIN, "lokal", null, null), headers), String.class);
        Assertions.assertThat(signIn.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(vfConnector, never()).signIn(any());
    }

    @Test
    void testAdministratorsStoreTheKeyAfterATestSignInAndNeverSeeItAgain() throws Exception {
        vereinsfliegerAccepts("Admin@Test.de");

        ResponseEntity<String> saved = save(UserRole.ROLE_ADMIN, request("  " + API_KEY + " "));

        Assertions.assertThat(saved.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(saved.getBody()).doesNotContain(API_KEY);
        Assertions.assertThat(objectMapper.readTree(saved.getBody()).get("source").asText()).isEqualTo("DATABASE");
        // the test sign in used the new key (trimmed) and the credentials of the request
        verify(vfConnector).verify(eq(API_KEY), any());
        // stored encrypted
        Assertions.assertThat(storedValue()).startsWith("v2:").doesNotContain(API_KEY);
        Assertions.assertThat(store.currentKey()).contains(API_KEY);

        // never returned: not by its status, not with the other common settings, not publicly
        Assertions.assertThat(exchange(HttpMethod.GET, "settings/vf-api-key", UserRole.ROLE_ADMIN, null).getBody()).doesNotContain(API_KEY).doesNotContain("v1:").doesNotContain("v2:");
        ResponseEntity<String> common = exchange(HttpMethod.GET, "settings/common-settings", UserRole.ROLE_ADMIN, null);
        Assertions.assertThat(common.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(common.getBody()).doesNotContain(SettingConstants.VF_API_KEY).doesNotContain("v1:").doesNotContain("v2:");
        Assertions.assertThat(exchange(HttpMethod.GET, "settings/common-setting/" + SettingConstants.VF_API_KEY, null, null).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        // publicly only that Vereinsflieger is used and the security question, never the answer
        ResponseEntity<String> options = exchange(HttpMethod.GET, "auth/login-options", null, null);
        Assertions.assertThat(objectMapper.readTree(options.getBody()).propertyNames()).containsExactlyInAnyOrder("vfLogin", "securityQuestion", "modules");
        Assertions.assertThat(options.getBody()).startsWith("{\"vfLogin\":true,\"securityQuestion\":\"Lieblingsfarbe?\",").doesNotContain("Blau");
    }

    @Test
    void testMembersSignInThroughVereinsfliegerOnceAKeyIsSet() throws Exception {
        store.store(API_KEY);
        Assertions.assertThat(vfLogin()).isTrue();
        vereinsfliegerSignsIn();

        // the answer ignores case and surrounding spaces
        Assertions.assertThat(signIn("  bLAU ").getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(vfConnector).signIn(any());
    }

    @Test
    void testAWrongOrMissingSecurityAnswerNeverReachesVereinsflieger() {
        store.store(API_KEY);
        vereinsfliegerSignsIn();

        Assertions.assertThat(signIn("Rot").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(signIn(null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(signIn("").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(vfConnector, never()).signIn(any());
    }

    @Test
    void testWithoutSecurityQuestionTheVereinsfliegerSignInIsClosed() {
        // e.g. the key of the configuration and nobody set the question: fail closed, nothing goes to Vereinsflieger
        store.store(API_KEY);
        jdbcTemplate.update("DELETE FROM common_settings WHERE setting_key = ?", SettingConstants.SECURITY_ANSWER);
        vereinsfliegerSignsIn();

        Assertions.assertThat(signIn("Blau").getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        verify(vfConnector, never()).signIn(any());
    }

    @Test
    void testTheKeyNeedsTheSecurityQuestionFirst() throws Exception {
        jdbcTemplate.update("DELETE FROM common_settings");
        vereinsfliegerAccepts(ADMIN);

        Assertions.assertThat(save(UserRole.ROLE_ADMIN, request(API_KEY)).getStatusCode()).isEqualTo(HttpStatus.PRECONDITION_REQUIRED);
        verify(vfConnector, never()).verify(any(), any());
        Assertions.assertThat(status().get("source").asText()).isEqualTo("NONE");
    }

    @Test
    void testAdministratorsMaintainTheSecurityQuestion() throws Exception {
        ResponseEntity<String> saved = exchange(HttpMethod.PUT, "settings/vf-api-key/security-question", UserRole.ROLE_ADMIN,
                Map.of("question", " Wie heißt die Winde? ", "answer", " Herkules "));

        Assertions.assertThat(saved.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode status = objectMapper.readTree(saved.getBody());
        Assertions.assertThat(status.get("securityQuestion").asText()).isEqualTo("Wie heißt die Winde?");
        Assertions.assertThat(status.get("securityAnswer").asText()).isEqualTo("Herkules");
        Assertions.assertThat(status().get("securityAnswer").asText()).isEqualTo("Herkules");

        // both are required, so they cannot be removed while a key is set
        for (Map<String, String> body : List.of(
                Map.of("question", "", "answer", "x"),
                Map.of("question", "Frage?", "answer", " "),
                Map.of("question", "q".repeat(201), "answer", "x"),
                Map.of("question", "Frage?", "answer", "a".repeat(101)))) {
            Assertions.assertThat(exchange(HttpMethod.PUT, "settings/vf-api-key/security-question", UserRole.ROLE_ADMIN, body).getStatusCode())
                    .as(body.toString()).isEqualTo(HttpStatus.BAD_REQUEST);
        }
        Assertions.assertThat(status().get("securityQuestion").asText()).isEqualTo("Wie heißt die Winde?");
    }

    @Test
    void testAFailedTestSignInStoresNothing() throws Exception {
        when(vfConnector.verify(any(), any())).thenThrow(new BadCredentialsException("nope"));

        Assertions.assertThat(save(UserRole.ROLE_ADMIN, request(API_KEY)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(status().get("source").asText()).isEqualTo("NONE");
        Assertions.assertThat(vfLogin()).isFalse();
    }

    @Test
    void testTheVereinsfliegerAccountMustBeTheOneOfTheAdministrator() throws Exception {
        // otherwise the administrator could not sign in again with the new key
        vereinsfliegerAccepts("somebody@else.de");

        Assertions.assertThat(save(UserRole.ROLE_ADMIN, request(API_KEY)).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(status().get("source").asText()).isEqualTo("NONE");
    }

    @Test
    void testVereinsfliegerNotReachableIsBadGateway() throws Exception {
        when(vfConnector.verify(any(), any())).thenThrow(new RuntimeException("Fallback: API is currently unavailable"));

        Assertions.assertThat(save(UserRole.ROLE_ADMIN, request(API_KEY)).getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        Assertions.assertThat(status().get("source").asText()).isEqualTo("NONE");
    }

    @Test
    void testValidatesTheRequest() {
        for (Map<String, String> body : List.of(
                Map.of("apiKey", "", "username", ADMIN, "password", "x"),
                Map.of("apiKey", "with space", "username", ADMIN, "password", "x"),
                Map.of("apiKey", "k".repeat(101), "username", ADMIN, "password", "x"),
                Map.of("apiKey", API_KEY, "username", "", "password", "x"),
                Map.of("apiKey", API_KEY, "username", ADMIN, "password", ""))) {
            Assertions.assertThat(save(UserRole.ROLE_ADMIN, body).getStatusCode()).as(body.toString()).isEqualTo(HttpStatus.BAD_REQUEST);
        }
        verify(vfConnector, never()).verify(any(), any());
    }

    @Test
    void testRemovingTheKeySwitchesBackToTheLocalSignIn() throws Exception {
        store.store(API_KEY);

        ResponseEntity<String> removed = exchange(HttpMethod.DELETE, "settings/vf-api-key", UserRole.ROLE_ADMIN, null);

        Assertions.assertThat(removed.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(objectMapper.readTree(removed.getBody()).get("source").asText()).isEqualTo("NONE");
        Assertions.assertThat(vfLogin()).isFalse();
    }

    @Test
    void testOnlyAdministratorsManageTheKey() throws Exception {
        for (UserRole role : new UserRole[] { UserRole.ROLE_USER, null }) {
            HttpStatus expected = role == null ? HttpStatus.UNAUTHORIZED : HttpStatus.FORBIDDEN;
            Assertions.assertThat(exchange(HttpMethod.GET, "settings/vf-api-key", role, null).getStatusCode()).isEqualTo(expected);
            Assertions.assertThat(save(role, request(API_KEY)).getStatusCode()).isEqualTo(expected);
            Assertions.assertThat(exchange(HttpMethod.DELETE, "settings/vf-api-key", role, null).getStatusCode()).isEqualTo(expected);
            Assertions.assertThat(exchange(HttpMethod.PUT, "settings/vf-api-key/security-question", role,
                    Map.of("question", "Frage?", "answer", "x")).getStatusCode()).isEqualTo(expected);
        }
        Assertions.assertThat(status().get("securityAnswer").asText()).isEqualTo("Blau");
        verify(vfConnector, never()).verify(any(), any());
    }

    @Test
    void testTheKeyCannotBeWrittenThroughTheCommonSettings() throws Exception {
        store.store(API_KEY);
        String before = storedValue();
        String id = jdbcTemplate.queryForObject("SELECT id FROM common_settings WHERE setting_key = ?", String.class, SettingConstants.VF_API_KEY);

        // by its key
        ResponseEntity<String> byKey = exchange(HttpMethod.POST, "settings/common-settings", UserRole.ROLE_ADMIN,
                List.of(Map.of("settingKey", SettingConstants.VF_API_KEY, "settingValue", "plain")));
        Assertions.assertThat(byKey.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        // by its id under another key
        ResponseEntity<String> byId = exchange(HttpMethod.POST, "settings/common-settings", UserRole.ROLE_ADMIN,
                List.of(Map.of("id", id, "version", 0, "settingKey", "alarm_password", "settingValue", "plain")));
        Assertions.assertThat(byId.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        Assertions.assertThat(storedValue()).isEqualTo(before);
    }
}
