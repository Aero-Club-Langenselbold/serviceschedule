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
import org.springframework.util.LinkedMultiValueMap;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/** The photo of an inventory item and its small version: who changes them, what is accepted and where they show. */
@SuppressWarnings("null")
@Sql(statements = { "DELETE FROM maintenance_inventory_photo_content", "DELETE FROM maintenance_inventory_photo", "DELETE FROM maintenance_inventory_history",
    "DELETE FROM maintenance_inventory_item_aircraft_type", "DELETE FROM maintenance_inventory_item" }, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class InventoryPhotosIntegrationTest extends AbstractIntegrationTest {

    private static final UserRole ADMIN = UserRole.ROLE_ADMIN;
    private static final UserRole USER = UserRole.ROLE_USER;

    private static final byte[] JPEG = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4, (byte) 0xFF, (byte) 0xD9 };
    private static final byte[] SMALL = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 9, (byte) 0xFF, (byte) 0xD9 };
    private static final byte[] PDF = "%PDF-1.4\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        return restTemplate.exchange(createURLWithPort("maintenance/inventory" + path), method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    private static HttpEntity<ByteArrayResource> part(byte[] data, MediaType type, String filename) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(type);
        return new HttpEntity<>(new ByteArrayResource(data) {
            @Override
            public String getFilename() {
                return filename;
            }
        }, headers);
    }

    private ResponseEntity<String> upload(String itemId, UserRole role, byte[] data, MediaType type, byte[] thumbnail) {
        HttpHeaders headers = createHeadersWithToken(role);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        LinkedMultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", part(data, type, "oel.jpg"));
        if (thumbnail != null) {
            form.add("thumbnail", part(thumbnail, MediaType.IMAGE_JPEG, "oel-klein.jpg"));
        }
        return restTemplate.exchange(createURLWithPort("maintenance/inventory/" + itemId + "/photo"), HttpMethod.PUT, new HttpEntity<>(form, headers), String.class);
    }

    private ResponseEntity<byte[]> download(String path) {
        return restTemplate.exchange(createURLWithPort("maintenance/inventory/" + path), HttpMethod.GET, new HttpEntity<>(createHeadersWithToken(USER)), byte[].class);
    }

    private JsonNode json(ResponseEntity<String> response) throws Exception {
        return objectMapper.readTree(response.getBody());
    }

    private String createItem() throws Exception {
        ResponseEntity<String> created = call(HttpMethod.POST, "", ADMIN, Map.of("name", "Motoröl", "kind", "CONSUMABLE", "counting", "COUNT", "quantity", 3));
        Assertions.assertThat(created.getStatusCode()).as(created.getBody()).isEqualTo(HttpStatus.CREATED);
        return json(created).get("id").asString();
    }

    private int count(String table) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    @Test
    void testThePhotoAndItsSmallVersionShowInTheListAndAreReplacedByNewOnes() throws Exception {
        String id = createItem();
        Assertions.assertThat(json(call(HttpMethod.GET, "", USER, null)).get(0).get("photoId").isNull()).isTrue();
        Assertions.assertThat(download(id + "/photo").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(download(id + "/photo/thumbnail").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        ResponseEntity<String> uploaded = upload(id, ADMIN, JPEG, MediaType.IMAGE_JPEG, SMALL);
        Assertions.assertThat(uploaded.getStatusCode()).as(uploaded.getBody()).isEqualTo(HttpStatus.OK);
        String photoId = json(uploaded).get("photoId").asString();
        Assertions.assertThat(photoId).isNotBlank();
        Assertions.assertThat(json(call(HttpMethod.GET, "", USER, null)).get(0).get("photoId").asString()).isEqualTo(photoId);

        ResponseEntity<byte[]> photo = download(id + "/photo");
        Assertions.assertThat(photo.getBody()).isEqualTo(JPEG);
        Assertions.assertThat(photo.getHeaders().getContentType()).isEqualTo(MediaType.IMAGE_JPEG);
        Assertions.assertThat(photo.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        Assertions.assertThat(download(id + "/photo/thumbnail").getBody()).isEqualTo(SMALL);

        // without a small version the selection lists show the photo itself
        String replaced = json(upload(id, ADMIN, JPEG, MediaType.IMAGE_JPEG, null)).get("photoId").asString();
        Assertions.assertThat(replaced).isNotEqualTo(photoId);
        Assertions.assertThat(download(id + "/photo/thumbnail").getBody()).isEqualTo(JPEG);
        Assertions.assertThat(count("maintenance_inventory_photo_content")).isOne();

        ResponseEntity<String> deleted = call(HttpMethod.DELETE, "/" + id + "/photo", ADMIN, null);
        Assertions.assertThat(deleted.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(json(deleted).get("photoId").isNull()).isTrue();
        Assertions.assertThat(count("maintenance_inventory_photo")).isZero();
    }

    @Test
    void testOnlyImagesArePhotosAndOnlyMaintenanceAdministratorsChangeThem() throws Exception {
        String id = createItem();
        Assertions.assertThat(upload(id, USER, JPEG, MediaType.IMAGE_JPEG, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(call(HttpMethod.DELETE, "/" + id + "/photo", USER, null).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(upload(id, ADMIN, PDF, MediaType.APPLICATION_PDF, null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(upload("unknown", ADMIN, JPEG, MediaType.IMAGE_JPEG, null).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(count("maintenance_inventory_photo")).isZero();
    }

    @Test
    void testACopyGetsThePhotoAndDeletingTheItemTakesIt() throws Exception {
        String id = createItem();
        upload(id, ADMIN, JPEG, MediaType.IMAGE_JPEG, SMALL);
        ResponseEntity<String> copy = call(HttpMethod.POST, "/" + id + "/duplicate", ADMIN, Map.of("name", "Motoröl (Kopie)"));
        Assertions.assertThat(copy.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String copyId = json(copy).get("id").asString();
        Assertions.assertThat(json(copy).get("photoId").asString()).isNotBlank();
        Assertions.assertThat(download(copyId + "/photo/thumbnail").getBody()).isEqualTo(SMALL);

        Assertions.assertThat(call(HttpMethod.DELETE, "/" + id, ADMIN, null).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        Assertions.assertThat(count("maintenance_inventory_photo")).isOne();
        Assertions.assertThat(download(copyId + "/photo").getBody()).isEqualTo(JPEG);
    }
}
