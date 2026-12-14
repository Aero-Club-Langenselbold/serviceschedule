package de.ct.manager.schedule.tenant;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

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

import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import tools.jackson.databind.JsonNode;

/** What administrators get when they export their club, and above all what they do not get. */
@SuppressWarnings("null")
class ClubExportIntegrationTest extends AbstractIntegrationTest {

    private static final String OTHER = "other-club";
    /** Part of every value that must not get out. */
    private static final String SECRET = "t0p-s3cret";
    private static final String FOREIGN = "f0reign";

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private JwtUtils jwtUtils;

    @BeforeEach
    void data() {
        jdbcTemplate.update("INSERT INTO tenant (id, slug, name, short_name) VALUES (?, 'other', 'Other club', 'Other')", OTHER);
        for (String club : List.of(TestTenant.ID, OTHER)) {
            String own = club.equals(OTHER) ? FOREIGN : "own";
            jdbcTemplate.update("INSERT INTO participant (id, version, tenant_id, firstname, lastname, email, date_of_birth, registration_key) VALUES (?, 0, ?, 'Änne', ?, ?, DATE '1980-02-29', ?)",
                    own + "-p", club, own, own + "@example.org", SECRET);
            jdbcTemplate.update("INSERT INTO common_settings (id, version, tenant_id, setting_key, setting_value) VALUES (?, 0, ?, 'min_participation_count', ?)", own + "-s", club, own);
            for (String key : List.of("vf_api_key", "security_feature_question", "security_feature_answer", "alarm_password", "something_new")) {
                jdbcTemplate.update("INSERT INTO common_settings (id, version, tenant_id, setting_key, setting_value) VALUES (?, 0, ?, ?, ?)", own + key, club, key, SECRET);
            }
            jdbcTemplate.update("INSERT INTO winch_day (id, version, tenant_id, day_date, remark_updated_at) VALUES (?, 0, ?, DATE '2026-05-03', TIMESTAMP WITH TIME ZONE '2026-05-03 10:00:00+02:00')", own + "-d", club);
            jdbcTemplate.update("INSERT INTO winch_rope (id, version, tenant_id, name, position, active, launch_offset, retirement_key) VALUES (?, 0, ?, 'Export rope', 9, TRUE, 0, '')", own + "-r", club);
            jdbcTemplate.update("INSERT INTO winch_photo (id, version, tenant_id, day_id, rope_id, uploaded_at, filename, content_type, size_bytes) VALUES (?, 0, ?, ?, ?, now(), '../../evil.jpg', 'image/jpeg', 3)",
                    own + "-photo", club, own + "-d", own + "-r");
            jdbcTemplate.update("INSERT INTO winch_photo_content (id, version, tenant_id, photo_id, data) VALUES (?, 0, ?, ?, ?)", own + "-c", club, own + "-photo", own.getBytes(StandardCharsets.UTF_8));
            jdbcTemplate.update("INSERT INTO alarm (id, version, tenant_id, alarm_timestamp, rfid_id, raw_data, status, armed, disarmed, sabotage, fault, alarm, zone1, zone2, zone3, zone4, zone5, zone6, zone7, zone8) "
                    + "VALUES (?, 0, ?, TIMESTAMP '2026-05-03 10:00:00', 'SECRET12345', ?, 1, TRUE, FALSE, FALSE, FALSE, FALSE, FALSE, FALSE, FALSE, FALSE, FALSE, FALSE, FALSE, FALSE)", own + "-a", club, SECRET);
        }
        jdbcTemplate.update("UPDATE tenant_membership SET kiosk_pin = ?, password = ?", SECRET, SECRET);
        jdbcTemplate.update("UPDATE auth_user SET totp_secret = ?", SECRET);
        jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password) VALUES ('gone', 0, 'gone@elsewhere.org', ?), ('foreign', 0, ?, ?)", SECRET, FOREIGN + "@account.org", SECRET);
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, user_id, display_name, deleted_at) VALUES ('gone', 0, 'gone', 'Former member', now())");
        jdbcTemplate.update("INSERT INTO tenant_membership (id, version, user_id, tenant_id) VALUES ('foreign', 0, 'foreign', ?)", OTHER);
        jdbcTemplate.update("UPDATE tenant_branding SET logo = ?, logo_content_type = 'image/svg+xml' WHERE tenant_id = ?", "<svg/>".getBytes(StandardCharsets.UTF_8), TestTenant.ID);
        jdbcTemplate.update("INSERT INTO platform_audit_log (id, created_at, action, actor_name, actor_user_id, tenant_id) VALUES ('own-log', now(), 'CLUB_ENTERED', 'super@example.org', NULL, ?), "
                + "('foreign-log', now(), 'CLUB_ENTERED', ?, NULL, ?), ('platform-log', now(), 'SUPER_ADMIN_GRANTED', ?, NULL, NULL)", TestTenant.ID, FOREIGN, OTHER, FOREIGN);
    }

    @AfterEach
    void cleanUp() {
        for (String table : List.of("winch_photo_content", "winch_photo", "winch_day", "alarm", "participant", "common_settings", "platform_audit_log")) {
            jdbcTemplate.update("DELETE FROM " + table);
        }
        jdbcTemplate.update("DELETE FROM winch_rope WHERE name = 'Export rope'");
        jdbcTemplate.update("DELETE FROM tenant_membership WHERE id IN ('gone', 'foreign')");
        jdbcTemplate.update("DELETE FROM auth_user WHERE id IN ('gone', 'foreign')");
        jdbcTemplate.update("UPDATE tenant_branding SET logo = NULL, logo_content_type = NULL");
        jdbcTemplate.update("DELETE FROM tenant WHERE id = ?", OTHER);
    }

    private <T> ResponseEntity<T> export(HttpHeaders headers, Class<T> type) {
        return restTemplate.exchange(createURLWithPort("tenant/current/export"), HttpMethod.GET, new HttpEntity<>(headers), type);
    }

    static Map<String, byte[]> unzip(byte[] content) throws IOException {
        Map<String, byte[]> files = new TreeMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(content))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                files.put(entry.getName(), zip.readAllBytes());
            }
        }
        return files;
    }

    private JsonNode data(Map<String, byte[]> files, String table) {
        Assertions.assertThat(files).containsKey("data/" + table + ".json");
        return objectMapper.readTree(files.get("data/" + table + ".json"));
    }

    private static long temporaryFiles() throws IOException {
        try (var files = Files.list(Path.of(System.getProperty("java.io.tmpdir")))) {
            return files.filter(file -> file.getFileName().toString().startsWith("club-export-")).count();
        }
    }

    @Test
    void testOnlyAdministratorsOfTheClub() {
        Assertions.assertThat(export(createHeadersWithToken(UserRole.ROLE_USER), String.class).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(export(new HttpHeaders(), String.class).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        // an administrator on the shared tablet is an ordinary member
        HttpHeaders kiosk = new HttpHeaders();
        kiosk.setBearerAuth(jwtUtils.generateKioskToken(new UserDetailsImpl("5678", "admin@test.de", "", List.of())));
        Assertions.assertThat(export(kiosk, String.class).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void testTheDataOfTheClub() throws IOException {
        long before = temporaryFiles();
        ResponseEntity<byte[]> response = export(createHeadersWithToken(UserRole.ROLE_ADMIN), byte[].class);

        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(response.getHeaders().getContentType()).hasToString("application/zip");
        Assertions.assertThat(response.getHeaders().getContentDisposition().getFilename()).matches("[a-z0-9-]+-\\d{4}-\\d{2}-\\d{2}\\.zip");
        Assertions.assertThat(temporaryFiles()).isEqualTo(before);

        Map<String, byte[]> files = unzip(response.getBody());
        JsonNode member = data(files, "participant").get(0);
        Assertions.assertThat(member.get("firstname").asString()).isEqualTo("Änne");
        Assertions.assertThat(member.get("date_of_birth").asString()).isEqualTo("1980-02-29");
        Assertions.assertThat(data(files, "winch_day").get(0).get("remark_updated_at").asString()).isEqualTo("2026-05-03T08:00:00Z");
        Assertions.assertThat(data(files, "common_settings").findValuesAsString("setting_key")).containsExactly("min_participation_count");

        // the photo is a file of its own, its name never comes from the upload
        Assertions.assertThat(data(files, "winch_photo").get(0).get("file").asString()).isEqualTo("files/winch/own-photo.jpg");
        Assertions.assertThat(files.get("files/winch/own-photo.jpg")).asString().isEqualTo("own");
        Assertions.assertThat(data(files, "tenant_branding").get(0).get("logo_file").asString()).isEqualTo("files/logo.svg");
        Assertions.assertThat(files.get("files/logo.svg")).asString().isEqualTo("<svg/>");
        Assertions.assertThat(files.keySet().stream().filter(name -> name.startsWith("files/"))).hasSize(2);

        // accounts: only the address, and none once somebody left
        JsonNode memberships = data(files, "tenant_membership");
        Assertions.assertThat(memberships.valueStream().map(row -> row.get("id").asString() + " " + row.get("username").asString("-") + " " + row.get("display_name").asString("-")))
                .containsExactly("1234 test@test.com -", "5678 admin@test.de -", "gone - Former member");

        JsonNode info = objectMapper.readTree(files.get("info.json"));
        Assertions.assertThat(info.get("rows").get("participant").asInt()).isEqualTo(1);
        Assertions.assertThat(info.get("rows").get("maintenance_task").asInt()).isZero();
        Assertions.assertThat(files.get("README.txt")).asString(StandardCharsets.UTF_8).contains("enthält").contains("personal data");
    }

    @Test
    void testNeitherSecretsNorOtherClubs() throws IOException {
        Map<String, byte[]> files = unzip(export(createHeadersWithToken(UserRole.ROLE_ADMIN), byte[].class).getBody());
        files.forEach((name, content) -> Assertions.assertThat(new String(content, StandardCharsets.UTF_8)).as(name).doesNotContain(SECRET, FOREIGN, OTHER, "SECRET12345", "elsewhere.org", "$2a$"));
        Assertions.assertThat(files.keySet()).noneMatch(name -> name.contains(FOREIGN));
        Assertions.assertThat(files).doesNotContainKeys("data/tenant_invitation.json", "data/request.json", "data/user_notification.json", "data/winch_photo_content.json", "data/auth_user.json");
        Assertions.assertThat(data(files, "alarm").get(0).get("rfid_id").asString()).isEqualTo("XXXXXX12345");
        Assertions.assertThat(data(files, "platform_audit_log").findValuesAsString("id")).containsExactly("own-log");
    }
}
