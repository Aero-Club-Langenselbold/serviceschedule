package de.ct.manager.schedule.maintenance;

import java.util.List;
import java.util.Map;

import org.assertj.core.api.Assertions;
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
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;
import org.springframework.util.LinkedMultiValueMap;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/** Photos of a defect: every member adds them, the uploader and maintenance administrators delete them, sign-off locks them. */
@SuppressWarnings("null")
@SqlMergeMode(SqlMergeMode.MergeMode.MERGE)
@Sql(statements = { "DELETE FROM user_achievement", "DELETE FROM maintenance_defect_photo_content", "DELETE FROM maintenance_defect_photo",
    "DELETE FROM maintenance_logbook_defect", "DELETE FROM maintenance_logbook_performer", "DELETE FROM maintenance_logbook_entry",
    "DELETE FROM user_notification", "DELETE FROM maintenance_defect_event", "DELETE FROM maintenance_defect_assignee", "DELETE FROM maintenance_defect",
    "DELETE FROM maintenance_aircraft" }, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class DefectPhotosIntegrationTest extends AbstractIntegrationTest {

    private static final UserRole ADMIN = UserRole.ROLE_ADMIN;
    private static final UserRole USER = UserRole.ROLE_USER;
    private static final byte[] JPEG = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4, (byte) 0xFF, (byte) 0xD9 };

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JwtUtils jwtUtils;

    private ResponseEntity<String> call(HttpMethod method, String path, HttpHeaders headers, Object body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, headers), String.class);
    }

    private ResponseEntity<String> upload(String defectId, HttpHeaders auth, byte[] data, MediaType type) {
        HttpHeaders headers = new HttpHeaders();
        headers.addAll(auth);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        HttpHeaders part = new HttpHeaders();
        part.setContentType(type);
        LinkedMultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", new HttpEntity<>(new ByteArrayResource(data) {
            @Override
            public String getFilename() {
                return "haube.jpg";
            }
        }, part));
        return restTemplate.exchange(createURLWithPort("maintenance/defects/" + defectId + "/photos"), HttpMethod.POST, new HttpEntity<>(form, headers), String.class);
    }

    private HttpHeaders otherUser() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(jwtUtils.generateJwtToken(new TestingAuthenticationToken(new UserDetailsImpl("9999", "other@test.com", "x", List.of()), null)));
        return headers;
    }

    private JsonNode json(ResponseEntity<String> response) throws Exception {
        return objectMapper.readTree(response.getBody());
    }

    private String defect() throws Exception {
        String aircraft = json(call(HttpMethod.POST, "maintenance/aircraft", createHeadersWithToken(ADMIN),
                Map.of("category", "AIRCRAFT", "type", "ASK 21", "registration", "D-1234"))).get("id").asString();
        ResponseEntity<String> response = call(HttpMethod.POST, "maintenance/aircraft/" + aircraft + "/defects", createHeadersWithToken(USER),
                Map.of("title", "Haube klemmt", "priority", "NORMAL"));
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return json(response).at("/defect/id").asString();
    }

    @Test
    void testEveryMemberAddsPhotosThatShowInTheDetailAndTheLog() throws Exception {
        String defect = defect();
        ResponseEntity<String> added = upload(defect, createHeadersWithToken(USER), JPEG, MediaType.IMAGE_JPEG);
        Assertions.assertThat(added.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode photo = json(added).at("/photos/0");
        Assertions.assertThat(photo.get("filename").asString()).isEqualTo("haube.jpg");
        Assertions.assertThat(photo.get("deletable").asBoolean()).isTrue();
        Assertions.assertThat(json(added).get("events").findValuesAsString("action")).contains("PHOTO_ADDED");

        upload(defect, createHeadersWithToken(ADMIN), JPEG, MediaType.IMAGE_JPEG);
        JsonNode detail = json(call(HttpMethod.GET, "maintenance/defects/" + defect, createHeadersWithToken(USER), null));
        Assertions.assertThat(detail.get("photos")).hasSize(2);
        // the photo of the administrator is not the member's to delete
        Assertions.assertThat(detail.at("/photos/1/deletable").asBoolean()).isFalse();

        ResponseEntity<byte[]> image = restTemplate.exchange(createURLWithPort("maintenance/defects/photos/" + photo.get("id").asString()), HttpMethod.GET,
                new HttpEntity<>(createHeadersWithToken(USER)), byte[].class);
        Assertions.assertThat(image.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(image.getBody()).isEqualTo(JPEG);
        Assertions.assertThat(image.getHeaders().getContentType()).isEqualTo(MediaType.IMAGE_JPEG);
    }

    @Test
    void testOnlyImagesUpTo10Megabytes() throws Exception {
        String defect = defect();
        Assertions.assertThat(upload(defect, createHeadersWithToken(USER), "%PDF-1.4".getBytes(), MediaType.APPLICATION_PDF).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        byte[] large = new byte[10 * 1024 * 1024 + 1];
        Assertions.assertThat(upload(defect, createHeadersWithToken(USER), large, MediaType.IMAGE_JPEG).getStatusCode()).isEqualTo(HttpStatus.CONTENT_TOO_LARGE);
        Assertions.assertThat(upload("unknown", createHeadersWithToken(USER), JPEG, MediaType.IMAGE_JPEG).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @Sql(statements = { "INSERT INTO auth_user (id, version, username, password) VALUES ('9999', 0, 'other@test.com', 'x')",
        "INSERT INTO tenant_membership (id, version, user_id) VALUES ('9999', 0, '9999')" })
    @Sql(statements = { "DELETE FROM user_achievement", "DELETE FROM maintenance_defect_photo_content", "DELETE FROM maintenance_defect_photo",
        "DELETE FROM maintenance_defect_event", "DELETE FROM tenant_membership WHERE id = '9999'", "DELETE FROM auth_user WHERE id = '9999'" },
            executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testTheUploaderAndMaintenanceAdministratorsDeletePhotos() throws Exception {
        String defect = defect();
        String photo = json(upload(defect, createHeadersWithToken(USER), JPEG, MediaType.IMAGE_JPEG)).at("/photos/0/id").asString();
        Assertions.assertThat(call(HttpMethod.DELETE, "maintenance/defects/photos/" + photo, otherUser(), null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        ResponseEntity<String> deleted = call(HttpMethod.DELETE, "maintenance/defects/photos/" + photo, createHeadersWithToken(USER), null);
        Assertions.assertThat(deleted.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(json(deleted).get("photos")).isEmpty();
        Assertions.assertThat(json(deleted).get("events").findValuesAsString("action")).contains("PHOTO_REMOVED");

        String second = json(upload(defect, otherUser(), JPEG, MediaType.IMAGE_JPEG)).at("/photos/0/id").asString();
        Assertions.assertThat(call(HttpMethod.DELETE, "maintenance/defects/photos/" + second, createHeadersWithToken(ADMIN), null).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM maintenance_defect_photo_content", Integer.class)).isZero();
    }

    @Test
    void testASignedOffDefectKeepsItsPhotos() throws Exception {
        String defect = defect();
        String photo = json(upload(defect, createHeadersWithToken(USER), JPEG, MediaType.IMAGE_JPEG)).at("/photos/0/id").asString();
        call(HttpMethod.PUT, "maintenance/defects/" + defect + "/status", createHeadersWithToken(USER), Map.of("status", "DONE"));
        JsonNode signed = json(call(HttpMethod.POST, "maintenance/defects/" + defect + "/sign", createHeadersWithToken(ADMIN), null));
        Assertions.assertThat(signed.at("/photos/0/deletable").asBoolean()).isFalse();
        Assertions.assertThat(upload(defect, createHeadersWithToken(USER), JPEG, MediaType.IMAGE_JPEG).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        Assertions.assertThat(call(HttpMethod.DELETE, "maintenance/defects/photos/" + photo, createHeadersWithToken(ADMIN), null).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void testDeletingTheDefectDeletesItsPhotos() throws Exception {
        String defect = defect();
        upload(defect, createHeadersWithToken(USER), JPEG, MediaType.IMAGE_JPEG);
        Assertions.assertThat(call(HttpMethod.DELETE, "maintenance/defects/" + defect, createHeadersWithToken(ADMIN), null).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM maintenance_defect_photo", Integer.class)).isZero();
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM maintenance_defect_photo_content", Integer.class)).isZero();
    }
}
