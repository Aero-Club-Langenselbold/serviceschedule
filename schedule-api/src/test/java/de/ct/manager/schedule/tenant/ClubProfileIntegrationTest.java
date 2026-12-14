package de.ct.manager.schedule.tenant;

import java.util.Map;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/** The administrators maintain how their club presents itself, and the pages before the sign in show it. */
@SuppressWarnings("null")
class ClubProfileIntegrationTest extends AbstractIntegrationTest {

    private static final String OTHER = "other-club";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Map<String, Object> originalClub;
    private String slug;

    @BeforeEach
    void anotherClub() {
        originalClub = jdbcTemplate.queryForMap("SELECT name, short_name, slug FROM tenant WHERE id = ?", TestTenant.ID);
        slug = (String) originalClub.get("SLUG");
        jdbcTemplate.update("INSERT INTO tenant (id, slug, name, short_name) VALUES (?, 'other', 'Other club', 'Other')", OTHER);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM common_settings");
        jdbcTemplate.update("DELETE FROM tenant WHERE id = ?", OTHER);
        jdbcTemplate.update("UPDATE tenant SET name = ?, short_name = ? WHERE id = ?", originalClub.get("NAME"), originalClub.get("SHORT_NAME"), TestTenant.ID);
        jdbcTemplate.update("UPDATE tenant_branding SET primary_color = 'teal', logo = NULL, logo_content_type = NULL, favicon = NULL, favicon_content_type = NULL WHERE tenant_id = ?", TestTenant.ID);
    }

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    private ResponseEntity<String> save(UserRole role, String name, String shortName, String color) {
        return call(HttpMethod.PUT, "tenant/current", role, Map.of("name", name, "shortName", shortName, "primaryColor", color));
    }

    private ResponseEntity<String> upload(UserRole role, String picture, byte[] content, String contentType) {
        HttpHeaders part = new HttpHeaders();
        part.setContentType(MediaType.parseMediaType(contentType));
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new HttpEntity<>(new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return "picture";
            }
        }, part));
        HttpHeaders headers = createHeadersWithToken(role);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        return restTemplate.exchange(createURLWithPort("tenant/current/" + picture), HttpMethod.PUT, new HttpEntity<>(body, headers), String.class);
    }

    private JsonNode json(ResponseEntity<String> response) {
        Assertions.assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(HttpStatus.OK);
        return objectMapper.readTree(response.getBody());
    }

    private static void expect(HttpStatus status, ResponseEntity<String> response) {
        Assertions.assertThat(response.getStatusCode()).as(response.getBody()).isEqualTo(status);
    }

    @Test
    void testAdministratorsChangeNamesAndColour() {
        int version = json(call(HttpMethod.GET, "tenant/current", UserRole.ROLE_ADMIN, null)).get("brandingVersion").asInt();
        JsonNode saved = json(save(UserRole.ROLE_ADMIN, " Neuer Name ", "Neu", "sky"));
        Assertions.assertThat(saved.get("name").asString()).isEqualTo("Neuer Name");
        Assertions.assertThat(saved.get("primaryColor").asString()).isEqualTo("sky");
        Assertions.assertThat(saved.get("brandingVersion").asInt()).isGreaterThan(version);
        Assertions.assertThat(json(call(HttpMethod.GET, "public/tenants/" + slug + "/branding", UserRole.ROLE_USER, null)).get("shortName").asString()).isEqualTo("Neu");

        expect(HttpStatus.BAD_REQUEST, save(UserRole.ROLE_ADMIN, "Neuer Name", "Neu", "black"));
        expect(HttpStatus.BAD_REQUEST, save(UserRole.ROLE_ADMIN, " ", "Neu", "sky"));
        // it would look like the other club in the choice at the sign in
        expect(HttpStatus.CONFLICT, save(UserRole.ROLE_ADMIN, "other CLUB", "Neu", "sky"));
        expect(HttpStatus.FORBIDDEN, save(UserRole.ROLE_USER, "Neuer Name", "Neu", "sky"));
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT name FROM tenant WHERE id = ?", String.class, OTHER)).isEqualTo("Other club");
    }

    @Test
    void testLogoAndFavicon() {
        byte[] content = { 1, 2, 3 };
        Assertions.assertThat(json(upload(UserRole.ROLE_ADMIN, "logo", content, "image/png")).get("logo").asBoolean()).isTrue();
        Assertions.assertThat(json(upload(UserRole.ROLE_ADMIN, "favicon", content, "image/x-icon")).get("favicon").asBoolean()).isTrue();
        Assertions.assertThat(restTemplate.getForEntity(createURLWithPort("public/tenants/" + slug + "/branding/logo"), byte[].class).getBody()).containsExactly(content);

        for (String picture : new String[] { "logo", "favicon" }) {
            expect(HttpStatus.BAD_REQUEST, upload(UserRole.ROLE_ADMIN, picture, content, "text/html"));
            expect(HttpStatus.BAD_REQUEST, upload(UserRole.ROLE_ADMIN, picture, new byte[0], "image/png"));
            expect(HttpStatus.CONTENT_TOO_LARGE, upload(UserRole.ROLE_ADMIN, picture, new byte[ClubProfile.MAX_LOGO_BYTES + 1], "image/png"));
            expect(HttpStatus.FORBIDDEN, upload(UserRole.ROLE_USER, picture, content, "image/png"));
            expect(HttpStatus.FORBIDDEN, call(HttpMethod.DELETE, "tenant/current/" + picture, UserRole.ROLE_USER, null));
            Assertions.assertThat(json(call(HttpMethod.DELETE, "tenant/current/" + picture, UserRole.ROLE_ADMIN, null)).get(picture).asBoolean()).isFalse();
        }
        expect(HttpStatus.NOT_FOUND, call(HttpMethod.GET, "public/tenants/" + slug + "/branding/logo", UserRole.ROLE_ADMIN, null));
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM tenant_branding WHERE tenant_id = ?", Integer.class, OTHER)).isZero();
    }

    @Test
    void testThePasswordOfTheAlarmSystemIsListedWithItsModuleOnly() {
        Assertions.assertThat(json(call(HttpMethod.GET, "settings/common-settings", UserRole.ROLE_ADMIN, null)).findValuesAsString("settingKey")).contains("alarm_password");
        jdbcTemplate.update("DELETE FROM tenant_module WHERE tenant_id = ? AND module = 'ALARM'", TestTenant.ID);
        try {
            Assertions.assertThat(json(call(HttpMethod.GET, "settings/common-settings", UserRole.ROLE_ADMIN, null)).findValuesAsString("settingKey")).doesNotContain("alarm_password");
        } finally {
            jdbcTemplate.update("INSERT INTO tenant_module (tenant_id, module) VALUES (?, 'ALARM')", TestTenant.ID);
        }
    }
}
