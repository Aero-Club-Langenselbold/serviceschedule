package de.ct.manager.schedule.event;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;

import de.ct.manager.schedule.user.UserRole;
import tools.jackson.databind.JsonNode;

/** Motions of an event: who brought them in, link and file, who reads them, and the polls that decide on them. */
class EventMotionIntegrationTest extends AbstractEventIntegrationTest {

    private static final byte[] PDF = "%PDF-1.4 Antrag".getBytes(StandardCharsets.US_ASCII);

    private static Map<String, Object> motion(Object... changes) {
        Map<String, Object> motion = new HashMap<>(Map.of("title", " Neue Winde ", "description", "Begründung", "url", "www.example.com/antrag",
                "movers", List.of(Map.of("participantId", "Ute"), Map.of("name", " Vorstand "))));
        for (int i = 0; i < changes.length; i += 2) {
            motion.put((String) changes[i], changes[i + 1]);
        }
        return motion;
    }

    private static JsonNode last(JsonNode list, String field) {
        return list.get(field).get(list.get(field).size() - 1);
    }

    private ResponseEntity<String> upload(String event, String motion, byte[] content, String contentType, String name) {
        HttpHeaders headers = createHeadersWithToken(UserRole.ROLE_ADMIN);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        HttpHeaders part = new HttpHeaders();
        part.setContentType(MediaType.parseMediaType(contentType));
        LinkedMultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", new HttpEntity<>(new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return name;
            }
        }, part));
        return restTemplate.exchange(createURLWithPort("events/" + event + "/motions/" + motion + "/file"), HttpMethod.PUT, new HttpEntity<>(form, headers), String.class);
    }

    private ResponseEntity<byte[]> download(String event, String motion, UserRole role) {
        return restTemplate.exchange(createURLWithPort("events/" + event + "/motions/" + motion + "/file"), HttpMethod.GET, new HttpEntity<>(createHeadersWithToken(role)),
                byte[].class);
    }

    private JsonNode poll(String event, Object motionId) {
        Map<String, Object> poll = new HashMap<>(Map.of("question", "Kaufen wir die Winde?", "type", "PUBLIC", "answerType", "YES_NO"));
        poll.put("motionId", motionId);
        return last(admin(HttpMethod.POST, "events/" + event + "/polls", poll), "polls");
    }

    @Test
    void testAMotionWithMoversLinkAndFile() throws IOException {
        member("Ute", USER);
        String id = running("LIST");
        JsonNode motion = last(admin(HttpMethod.POST, "events/" + id + "/motions", motion()), "motions");
        String path = "events/" + id + "/motions/" + motion.get("id").asString();
        Assertions.assertThat(motion.get("title").asString()).isEqualTo("Neue Winde");
        Assertions.assertThat(motion.get("url").asString()).isEqualTo("https://www.example.com/antrag");
        Assertions.assertThat(motion.get("movers").toString()).isEqualTo("[{\"participantId\":\"Ute\",\"name\":\"Ute, Eva\"},{\"participantId\":null,\"name\":\"Vorstand\"}]");
        Assertions.assertThat(motion.get("file").isNull()).isTrue();

        JsonNode uploaded = last(ok(upload(id, motion.get("id").asString(), PDF, "application/pdf", "C:\\Antrag Winde.pdf")), "motions").get("file");
        Assertions.assertThat(uploaded.toString()).isEqualTo("{\"name\":\"Antrag Winde.pdf\",\"contentType\":\"application/pdf\",\"size\":" + PDF.length + "}");

        // only for participants, like the polls
        expect(HttpStatus.FORBIDDEN, HttpMethod.GET, "events/" + id + "/polls", UserRole.ROLE_USER, null);
        Assertions.assertThat(download(id, motion.get("id").asString(), UserRole.ROLE_USER).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        user(HttpMethod.POST, "events/" + id + "/join", null);
        Assertions.assertThat(user(HttpMethod.GET, "events/" + id + "/polls", null).get("motions").get(0).get("title").asString()).isEqualTo("Neue Winde");
        ResponseEntity<byte[]> file = download(id, motion.get("id").asString(), UserRole.ROLE_USER);
        Assertions.assertThat(file.getBody()).isEqualTo(PDF);
        Assertions.assertThat(file.getHeaders().getContentDisposition().getType()).isEqualTo("attachment");
        Assertions.assertThat(file.getHeaders().getContentDisposition().getFilename()).isEqualTo("Antrag Winde.pdf");
        Assertions.assertThat(file.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        // the data export of the club holds the file
        ResponseEntity<byte[]> export = restTemplate.exchange(createURLWithPort("tenant/current/export"), HttpMethod.GET, new HttpEntity<>(createHeadersWithToken(UserRole.ROLE_ADMIN)),
                byte[].class);
        Map<String, byte[]> exported = unzip(export.getBody());
        String exportedFile = "files/events/" + motion.get("id").asString() + ".pdf";
        Assertions.assertThat(exported.get(exportedFile)).isEqualTo(PDF);
        Assertions.assertThat(objectMapper.readTree(exported.get("data/club_event_motion.json")).get(0).get("file").asString()).isEqualTo(exportedFile);
        // members only manage nothing
        expect(HttpStatus.FORBIDDEN, HttpMethod.PUT, path, UserRole.ROLE_USER, motion("version", 1));
        expect(HttpStatus.FORBIDDEN, HttpMethod.DELETE, path + "/file", UserRole.ROLE_USER, null);

        JsonNode changed = last(admin(HttpMethod.PUT, path, motion("version", motion.get("version").asInt() + 1, "url", " ", "movers", List.of())), "motions");
        Assertions.assertThat(changed.get("url").isNull()).isTrue();
        Assertions.assertThat(changed.get("movers")).isEmpty();
        // the version of before
        expect(HttpStatus.CONFLICT, HttpMethod.PUT, path, UserRole.ROLE_ADMIN, motion("version", 0));

        Assertions.assertThat(last(admin(HttpMethod.DELETE, path + "/file", null), "motions").get("file").isNull()).isTrue();
        Assertions.assertThat(download(id, motion.get("id").asString(), UserRole.ROLE_ADMIN).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM club_event_motion_file", Integer.class)).isZero();
    }

    @Test
    void testInvalidMotionsAndFilesAreRefused() {
        member("Ute", USER);
        String id = event("CODE");
        List<Map<String, Object>> invalid = new ArrayList<>(List.of(motion("title", " "), motion("title", "x".repeat(301)), motion("url", "keine Adresse"),
                motion("movers", List.of(Map.of("name", " "))), motion("movers", List.of(Map.of("participantId", "unknown"))),
                motion("movers", List.of(Map.of("participantId", "Ute"), Map.of("participantId", "Ute")))));
        Map<String, Object> noMovers = motion();
        noMovers.remove("movers");
        invalid.add(noMovers);
        for (Map<String, Object> motion : invalid) {
            expect(HttpStatus.BAD_REQUEST, HttpMethod.POST, "events/" + id + "/motions", UserRole.ROLE_ADMIN, motion);
        }
        Assertions.assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM club_event_motion", Integer.class)).isZero();

        String motion = last(admin(HttpMethod.POST, "events/" + id + "/motions", motion()), "motions").get("id").asString();
        Assertions.assertThat(upload(id, motion, "<script>".getBytes(StandardCharsets.UTF_8), "text/html", "a.html").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(upload(id, motion, new byte[0], "application/pdf", "a.pdf").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(upload(id, "unknown", PDF, "application/pdf", "a.pdf").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    private String create(String event) {
        return last(admin(HttpMethod.POST, "events/" + event + "/motions", motion()), "motions").get("id").asString();
    }

    @Test
    void testAPollDecidesOnAMotionThatStaysAsItWas() throws IOException {
        member("Ute", USER);
        String id = running("LIST");
        String motion = create(id);
        String foreign = create(event("CODE"));
        for (String unknown : List.of("unknown", foreign)) {
            expect(HttpStatus.BAD_REQUEST, HttpMethod.POST, "events/" + id + "/polls", UserRole.ROLE_ADMIN,
                    Map.of("question", "x", "type", "PUBLIC", "answerType", "YES_NO", "motionId", unknown));
        }

        // a draft that refers to a deleted motion loses the reference
        String spare = create(id);
        JsonNode draft = poll(id, spare);
        Assertions.assertThat(draft.get("motionId").asString()).isEqualTo(spare);
        JsonNode list = admin(HttpMethod.DELETE, "events/" + id + "/motions/" + spare, null);
        Assertions.assertThat(list.get("motions")).hasSize(1);
        Assertions.assertThat(list.get("polls").get(0).get("motionId").isNull()).isTrue();
        admin(HttpMethod.DELETE, "events/" + id + "/polls/" + draft.get("id").asString(), null);

        // once a poll on it was opened, the motion stays as it was voted on
        JsonNode poll = poll(id, motion);
        String path = "events/" + id + "/motions/" + motion;
        Assertions.assertThat(admin(HttpMethod.GET, "events/" + id + "/polls", null).get("motions").get(0).get("locked").asBoolean()).isFalse();
        JsonNode opened = admin(HttpMethod.POST, "events/" + id + "/polls/" + poll.get("id").asString() + "/open", null);
        Assertions.assertThat(opened.get("motions").get(0).get("locked").asBoolean()).isTrue();
        expect(HttpStatus.CONFLICT, HttpMethod.PUT, path, UserRole.ROLE_ADMIN, motion("version", 0));
        expect(HttpStatus.CONFLICT, HttpMethod.DELETE, path, UserRole.ROLE_ADMIN, null);
        expect(HttpStatus.CONFLICT, HttpMethod.DELETE, path + "/file", UserRole.ROLE_ADMIN, null);
        Assertions.assertThat(upload(id, motion, PDF, "application/pdf", "a.pdf").getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        user(HttpMethod.POST, "events/" + id + "/join", null);
        Assertions.assertThat(user(HttpMethod.GET, "events/" + id + "/polls", null).get("polls").get(0).get("motionId").asString()).isEqualTo(motion);

        String minutes = minutes(id);
        Assertions.assertThat(minutes).contains("Anträge", "Antrag 1: Neue Winde", "Eingebracht von Ute, Eva; Vorstand", "Link https://www.example.com/antrag", "Begründung");
        // at the poll as well
        Assertions.assertThat(minutes.indexOf("Antrag 1: Neue Winde", minutes.indexOf("Kaufen wir die Winde?"))).isPositive();

        // nothing more once the event has ended
        admin(HttpMethod.POST, "events/" + id + "/end", null);
        expect(HttpStatus.CONFLICT, HttpMethod.POST, "events/" + id + "/motions", UserRole.ROLE_ADMIN, motion());
    }

    @Test
    void testTheNameOfADeletedMemberIsKept() {
        member("Ute", USER);
        String id = event("CODE");
        create(id);
        jdbcTemplate.update("DELETE FROM participant WHERE id = 'Ute'");
        JsonNode mover = admin(HttpMethod.GET, "events/" + id + "/polls", null).get("motions").get(0).get("movers").get(0);
        Assertions.assertThat(mover.toString()).isEqualTo("{\"participantId\":null,\"name\":\"Ute, Eva\"}");
    }

    private static Map<String, byte[]> unzip(byte[] content) throws IOException {
        Map<String, byte[]> files = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(content))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                files.put(entry.getName(), zip.readAllBytes());
            }
        }
        return files;
    }

    private String minutes(String event) throws IOException {
        ResponseEntity<byte[]> response = restTemplate.exchange(createURLWithPort("events/" + event + "/protocol?lang=de"), HttpMethod.GET,
                new HttpEntity<>(createHeadersWithToken(UserRole.ROLE_ADMIN)), byte[].class);
        StringBuilder text = new StringBuilder();
        try (PdfDocument pdf = new PdfDocument(new PdfReader(new ByteArrayInputStream(response.getBody())))) {
            for (int page = 1; page <= pdf.getNumberOfPages(); page++) {
                text.append(PdfTextExtractor.getTextFromPage(pdf.getPage(page))).append(' ');
            }
        }
        return text.toString().replaceAll("\\s+", " ");
    }
}
