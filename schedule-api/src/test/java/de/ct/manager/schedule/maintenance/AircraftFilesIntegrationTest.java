package de.ct.manager.schedule.maintenance;

import java.nio.charset.StandardCharsets;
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
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;
import org.springframework.util.LinkedMultiValueMap;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/** The photo and the manual of an aircraft: who changes them, what is accepted and where they show. */
@SuppressWarnings("null")
@SqlMergeMode(SqlMergeMode.MergeMode.MERGE)
@Sql(statements = { "DELETE FROM maintenance_aircraft_file_content", "DELETE FROM maintenance_aircraft_file", "DELETE FROM maintenance_aircraft",
    "DELETE FROM tenant_membership_permission" }, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class AircraftFilesIntegrationTest extends AbstractIntegrationTest {

    private static final UserRole ADMIN = UserRole.ROLE_ADMIN;
    private static final UserRole USER = UserRole.ROLE_USER;

    private static final byte[] JPEG = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4, (byte) 0xFF, (byte) 0xD9 };
    private static final byte[] PDF = "%PDF-1.4\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    private ResponseEntity<String> upload(String path, UserRole role, byte[] data, MediaType type, String filename) {
        HttpHeaders headers = createHeadersWithToken(role);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        HttpHeaders part = new HttpHeaders();
        part.setContentType(type);
        LinkedMultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", new HttpEntity<>(new ByteArrayResource(data) {
            @Override
            public String getFilename() {
                return filename;
            }
        }, part));
        return restTemplate.exchange(createURLWithPort(path), HttpMethod.PUT, new HttpEntity<>(form, headers), String.class);
    }

    private ResponseEntity<byte[]> download(String path, UserRole role) {
        return restTemplate.exchange(createURLWithPort(path), HttpMethod.GET, new HttpEntity<>(createHeadersWithToken(role)), byte[].class);
    }

    private JsonNode json(ResponseEntity<String> response) throws Exception {
        return objectMapper.readTree(response.getBody());
    }

    private String createAircraft() throws Exception {
        ResponseEntity<String> response = call(HttpMethod.POST, "maintenance/aircraft", ADMIN, Map.of("category", "AIRCRAFT", "type", "ASK 21", "registration", "D-1234"));
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return json(response).get("id").asString();
    }

    @Test
    void testThePhotoShowsInTheListsAndIsReplacedByANewOne() throws Exception {
        String id = createAircraft();
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/aircraft/" + id, USER, null)).get("photoId").isNull()).isTrue();
        Assertions.assertThat(download("maintenance/aircraft/" + id + "/photo", USER).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        ResponseEntity<String> uploaded = upload("maintenance/aircraft/" + id + "/photo", ADMIN, JPEG, MediaType.IMAGE_JPEG, "ask21.jpg");
        Assertions.assertThat(uploaded.getStatusCode()).isEqualTo(HttpStatus.OK);
        String photoId = json(uploaded).get("photoId").asString();
        Assertions.assertThat(photoId).isNotBlank();
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/aircraft", USER, null)).get(0).get("photoId").asString()).isEqualTo(photoId);
        Assertions.assertThat(json(call(HttpMethod.GET, "operations/overview", USER, null)).at("/aircraft/0/photoId").asString()).isEqualTo(photoId);

        ResponseEntity<byte[]> photo = download("maintenance/aircraft/" + id + "/photo", USER);
        Assertions.assertThat(photo.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(photo.getBody()).isEqualTo(JPEG);
        Assertions.assertThat(photo.getHeaders().getContentType()).isEqualTo(MediaType.IMAGE_JPEG);
        Assertions.assertThat(photo.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");

        // a new photo gets a new id, so the browser does not keep showing the old one
        String replaced = json(upload("maintenance/aircraft/" + id + "/photo", ADMIN, JPEG, MediaType.IMAGE_JPEG, "other.jpg")).get("photoId").asString();
        Assertions.assertThat(replaced).isNotEqualTo(photoId);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM maintenance_aircraft_file_content", Integer.class)).isOne();

        ResponseEntity<String> deleted = call(HttpMethod.DELETE, "maintenance/aircraft/" + id + "/photo", ADMIN, null);
        Assertions.assertThat(deleted.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(json(deleted).get("photoId").isNull()).isTrue();
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM maintenance_aircraft_file", Integer.class)).isZero();
    }

    @Test
    void testOnlyImagesArePhotosAndOnlyAircraftAdministratorsChangeThem() throws Exception {
        String id = createAircraft();
        Assertions.assertThat(upload("maintenance/aircraft/" + id + "/photo", USER, JPEG, MediaType.IMAGE_JPEG, "a.jpg").getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(call(HttpMethod.DELETE, "maintenance/aircraft/" + id + "/photo", USER, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(upload("maintenance/aircraft/" + id + "/photo", ADMIN, PDF, MediaType.APPLICATION_PDF, "a.pdf").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(upload("maintenance/aircraft/unknown/photo", ADMIN, JPEG, MediaType.IMAGE_JPEG, "a.jpg").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @Sql(statements = "INSERT INTO tenant_membership_permission (membership_id, permission) VALUES ('1234', 'PERMISSION_OPERATIONS_MANAGE')")
    void testOperationsAdministratorsChangeThemToo() throws Exception {
        String id = createAircraft();
        Assertions.assertThat(upload("maintenance/aircraft/" + id + "/photo", USER, JPEG, MediaType.IMAGE_JPEG, "a.jpg").getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(upload("maintenance/aircraft/" + id + "/manual", USER, PDF, MediaType.APPLICATION_PDF, "afm.pdf").getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void testTheManualIsAnUploadedPdfOrALink() throws Exception {
        String id = createAircraft();
        String path = "maintenance/aircraft/" + id + "/manual";
        Assertions.assertThat(json(call(HttpMethod.GET, "maintenance/aircraft/" + id, USER, null)).get("manual").isNull()).isTrue();

        ResponseEntity<String> uploaded = upload(path, ADMIN, PDF, MediaType.APPLICATION_PDF, "Flughandbuch ASK 21.pdf");
        Assertions.assertThat(uploaded.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(json(uploaded).at("/manual/fileName").asString()).isEqualTo("Flughandbuch ASK 21.pdf");
        Assertions.assertThat(json(uploaded).at("/manual/sizeBytes").asLong()).isEqualTo(PDF.length);
        Assertions.assertThat(json(uploaded).at("/manual/url").isNull()).isTrue();
        Assertions.assertThat(json(call(HttpMethod.GET, "operations/overview", USER, null)).at("/aircraft/0/manual/fileName").asString()).isEqualTo("Flughandbuch ASK 21.pdf");

        ResponseEntity<byte[]> manual = download(path, USER);
        Assertions.assertThat(manual.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(manual.getBody()).isEqualTo(PDF);
        Assertions.assertThat(manual.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PDF);
        Assertions.assertThat(manual.getHeaders().getContentDisposition().isAttachment()).isTrue();

        // a link replaces the file
        ResponseEntity<String> linked = call(HttpMethod.PUT, path + "/link", ADMIN, Map.of("url", "www.example.com/ask21.pdf"));
        Assertions.assertThat(linked.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(json(linked).at("/manual/url").asString()).isEqualTo("https://www.example.com/ask21.pdf");
        Assertions.assertThat(json(linked).at("/manual/fileName").isNull()).isTrue();
        Assertions.assertThat(download(path, USER).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM maintenance_aircraft_file_content", Integer.class)).isZero();

        // and a file the link
        Assertions.assertThat(json(upload(path, ADMIN, PDF, MediaType.APPLICATION_PDF, "afm.pdf")).at("/manual/url").isNull()).isTrue();

        ResponseEntity<String> deleted = call(HttpMethod.DELETE, path, ADMIN, null);
        Assertions.assertThat(json(deleted).get("manual").isNull()).isTrue();
        call(HttpMethod.PUT, path + "/link", ADMIN, Map.of("url", "https://example.com/a.pdf"));
        Assertions.assertThat(json(call(HttpMethod.DELETE, path, ADMIN, null)).get("manual").isNull()).isTrue();
    }

    @Test
    void testOnlyPdfsAndWebAddressesAreManuals() throws Exception {
        String id = createAircraft();
        String path = "maintenance/aircraft/" + id + "/manual";
        Assertions.assertThat(upload(path, ADMIN, JPEG, MediaType.IMAGE_JPEG, "a.jpg").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        // the content has to be a PDF, not only the type the browser names
        Assertions.assertThat(upload(path, ADMIN, JPEG, MediaType.APPLICATION_PDF, "a.pdf").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.PUT, path + "/link", ADMIN, Map.of("url", "javascript:alert(1)")).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(call(HttpMethod.PUT, path + "/link", ADMIN, Map.of("url", " ")).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(upload(path, USER, PDF, MediaType.APPLICATION_PDF, "a.pdf").getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(call(HttpMethod.PUT, path + "/link", USER, Map.of("url", "https://example.com")).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(call(HttpMethod.DELETE, path, USER, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM maintenance_aircraft_file", Integer.class)).isZero();
    }

    @Test
    void testAManualMayHaveUpTo50Megabytes() throws Exception {
        String id = createAircraft();
        byte[] large = new byte[AircraftFileService.MAX_MANUAL_BYTES];
        System.arraycopy(PDF, 0, large, 0, PDF.length);
        Assertions.assertThat(upload("maintenance/aircraft/" + id + "/manual", ADMIN, large, MediaType.APPLICATION_PDF, "afm.pdf").getStatusCode()).isEqualTo(HttpStatus.OK);
        byte[] tooLarge = new byte[AircraftFileService.MAX_MANUAL_BYTES + 1];
        System.arraycopy(PDF, 0, tooLarge, 0, PDF.length);
        Assertions.assertThat(upload("maintenance/aircraft/" + id + "/manual", ADMIN, tooLarge, MediaType.APPLICATION_PDF, "afm.pdf").getStatusCode())
                .isEqualTo(HttpStatus.CONTENT_TOO_LARGE);
        // photos stay at 10 MB
        byte[] photo = new byte[10 * 1024 * 1024 + 1];
        System.arraycopy(JPEG, 0, photo, 0, JPEG.length);
        Assertions.assertThat(upload("maintenance/aircraft/" + id + "/photo", ADMIN, photo, MediaType.IMAGE_JPEG, "a.jpg").getStatusCode()).isEqualTo(HttpStatus.CONTENT_TOO_LARGE);
    }

    @Test
    void testDeletingTheAircraftDeletesItsFiles() throws Exception {
        String id = createAircraft();
        upload("maintenance/aircraft/" + id + "/photo", ADMIN, JPEG, MediaType.IMAGE_JPEG, "a.jpg");
        upload("maintenance/aircraft/" + id + "/manual", ADMIN, PDF, MediaType.APPLICATION_PDF, "afm.pdf");
        Assertions.assertThat(call(HttpMethod.DELETE, "maintenance/aircraft/" + id, ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM maintenance_aircraft_file", Integer.class)).isZero();
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM maintenance_aircraft_file_content", Integer.class)).isZero();
    }
}
