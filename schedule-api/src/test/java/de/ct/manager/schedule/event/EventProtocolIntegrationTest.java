package de.ct.manager.schedule.event;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import javax.imageio.ImageIO;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.itextpdf.kernel.pdf.PdfDictionary;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;

import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.tenant.Tenants.PictureKind;
import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.user.UserRole;
import tools.jackson.databind.JsonNode;

/** The minutes of an event: what is in them and, more important, what is not. */
class EventProtocolIntegrationTest extends AbstractEventIntegrationTest {

    @Autowired
    private Tenants tenants;

    private ResponseEntity<byte[]> download(String event, String language) {
        return restTemplate.exchange(createURLWithPort("events/" + event + "/protocol?lang=" + language), HttpMethod.GET, new HttpEntity<>(createHeadersWithToken(UserRole.ROLE_ADMIN)), byte[].class);
    }

    /** The whole text in one line, as the lines of the pages depend on their width. */
    private String text(String event, String language) throws IOException {
        ResponseEntity<byte[]> response = download(event, language);
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        StringBuilder text = new StringBuilder();
        try (PdfDocument pdf = new PdfDocument(new PdfReader(new ByteArrayInputStream(response.getBody())))) {
            for (int page = 1; page <= pdf.getNumberOfPages(); page++) {
                text.append(PdfTextExtractor.getTextFromPage(pdf.getPage(page))).append(' ');
            }
        }
        return text.toString().replaceAll("\\s+", " ");
    }

    private JsonNode poll(String event, String question, String type, Object... changes) {
        Map<String, Object> poll = new HashMap<>(Map.of("question", question, "type", type, "answerType", "YES_NO"));
        for (int i = 0; i < changes.length; i += 2) {
            poll.put((String) changes[i], changes[i + 1]);
        }
        return last(admin(HttpMethod.POST, "events/" + event + "/polls", poll));
    }

    private static JsonNode last(JsonNode list) {
        return list.get("polls").get(list.get("polls").size() - 1);
    }

    private void step(String event, JsonNode poll, String step) {
        admin(HttpMethod.POST, path(event, poll) + "/" + step, null);
    }

    private static String path(String event, JsonNode poll) {
        return "events/" + event + "/polls/" + poll.get("id").asString();
    }

    private static String option(JsonNode poll, int index) {
        return poll.get("options").get(index).get("id").asString();
    }

    private void vote(String event, JsonNode poll, int option, boolean youth) {
        user(HttpMethod.PUT, path(event, poll) + "/vote", Map.of("optionIds", List.of(option(poll, option)), "youth", youth));
    }

    private void external(String event, JsonNode poll, int ballots, int... votes) {
        List<Map<String, Object>> counts = new ArrayList<>();
        for (int i = 0; i < votes.length; i++) {
            counts.add(Map.of("optionId", option(poll, i), "votes", votes[i]));
        }
        admin(HttpMethod.PUT, path(event, poll) + "/external-votes", Map.of("ballots", ballots, "counts", counts));
    }

    private void enter(String event, String participant) {
        admin(HttpMethod.POST, "events/" + event + "/attendees", Map.of("participantId", participant));
    }

    private String attendee(String participant) {
        return jdbcTemplate.queryForObject("SELECT id FROM club_event_attendee WHERE participant_id = ?", String.class, participant);
    }

    @Test
    void testEverythingThatBelongsIntoTheMinutes() throws IOException {
        settings("youthAge", 18);
        member("Łukasiewicz", USER);
        member("Öztürk", "oe@test.com");
        member("Befangen", "be@test.com");
        member("Jugend", "ju@test.com", clock.today().minusYears(15), clock.today().minusYears(2));
        String id = running("LIST");
        int version = admin(HttpMethod.GET, "events/" + id, null).get("management").get("version").asInt();
        Map<String, Object> event = new HashMap<>(Map.of("version", version, "name", "Hauptversammlung", "startsAt", clock.today() + "T19:00", "joinMode", "LIST", "location", "Vereinsheim",
                "description", "1. Begrüßung\n2. Wahlen", "quorumType", "PERCENT", "quorumValue", 50, "chairperson", "Anna Leitung"));
        event.putAll(Map.of("minuteTaker", "Ben Schrift", "convocation", "E-Mail vom 1. März", "dulyConvened", true, "agendaAnnounced", false, "proceedings", "Der Kassenbericht liegt vor. <b>&amp; {0}"));
        admin(HttpMethod.PUT, "events/" + id, event);
        user(HttpMethod.POST, "events/" + id + "/join", null);
        enter(id, "Öztürk");
        enter(id, "Befangen");
        admin(HttpMethod.PUT, "events/" + id + "/youth-representative", Map.of("participantId", "Łukasiewicz"));

        JsonNode named = poll(id, "Entlastung des Vorstands?", "PUBLIC");
        admin(HttpMethod.PUT, path(id, named) + "/exclusions", Map.of("attendeeIds", List.of(attendee("Befangen"))));
        step(id, named, "open");
        vote(id, named, 0, false);
        vote(id, named, 1, true);
        step(id, named, "close");
        external(id, named, 1, 0, 1, 0);
        external(id, named, 1, 0, 0, 1);
        JsonNode secret = poll(id, "Wer wird Kassenwart?", "ANONYMOUS", "answerType", "CUSTOM", "answers", List.of("Kandidatin Anna", "Kandidat Bernd"), "abstention", true, "maxChoices", 2);
        step(id, secret, "open");
        vote(id, secret, 0, false);
        step(id, secret, "close");
        external(id, secret, 2, 1, 1, 0);
        poll(id, "Geheimer Entwurf?", "PUBLIC");
        admin(HttpMethod.POST, "events/" + id + "/end", null);

        // what changes in the member list afterwards no longer changes the minutes
        member("Späteinsteiger", "sp@test.com");

        String text = text(id, "de");
        Assertions.assertThat(text).contains("Aero-Club Langenselbold", "Protokoll: Hauptversammlung", "Ort Vereinsheim", "Anna Leitung", "Ben Schrift", "E-Mail vom 1. März",
                "Satzungsgemäß einberufen ja", "Tagesordnung angekündigt nein", "1. Begrüßung 2. Wahlen",
                "Nötig sind 2 von 4 Stimmen des Vereins",
                "Teilnehmer: 3, davon mit eigener Stimme: 3", "Die gemeinsame Stimme der Jugend gibt ab: Łukasiewicz, Eva", "Öztürk, Eva (eingetragen)",
                "Entlastung des Vorstands?", "öffentlich, namentlich", "Anwesende Stimmen beim Öffnen 4, nötig 2", "Nicht stimmberechtigt (§ 34 BGB) Befangen, Eva",
                "Stimmberechtigt 3 Abgegebene Stimmen 3, davon 1 außerhalb der Anwendung", "Ergebnis berichtigt", "Ja 1 0 50,0 % Nein 1 0 50,0 % Enthaltung 1 1 –",
                "Ja: Łukasiewicz, Eva Nein: Łukasiewicz, Eva (für die Jugend)",
                "Wer wird Kassenwart?", "anonym, bis zu 2 Antworten je Stimme", "Kandidatin Anna 2 66,7 % Kandidat Bernd 1 33,3 % Enthaltung 0 –", "Zusammen können es mehr als 100 % sein",
                "Feststellung der Versammlungsleitung", "Der Kassenbericht liegt vor. <b>&amp; {0}", "Unterschriften", "Anna Leitung, Versammlungsleitung", "Ben Schrift, Schriftführung");
        // at the bottom of the page: the text is read from top to bottom
        Assertions.assertThat(text).startsWith("Aero-Club Langenselbold").endsWith("Seite 3 von 3 ");
        Assertions.assertThat(text).doesNotContainIgnoringCase("vorläufig").doesNotContain("Entwurf", "@test", "Späteinsteiger");
        String anonymous = text.substring(text.indexOf("Wer wird Kassenwart?"), text.indexOf("Sonstiger Verlauf"));
        Assertions.assertThat(anonymous).as("nothing of the persons or the share of the votes by hand").doesNotContain("Eva", "außerhalb", "Namentliche");

        String english = text(id, "en");
        Assertions.assertThat(english).contains("Minutes: Hauptversammlung", "2 of the 4 votes of the club have to be present", "Yes 1 0 50.0%", "Łukasiewicz, Eva (for the youth)", "Signatures", "Page 1 of ");
        Assertions.assertThat(english).doesNotContain("Stimmen", "Uhr", "Versammlungsleitung");
        Assertions.assertThat(download(id, "de").getHeaders().getContentDisposition().getFilename()).isEqualTo("Protokoll-" + clock.today() + ".pdf");
    }

    @Test
    void testPreliminaryMinutesTellNothingAboutOpenPolls() throws IOException {
        member("Ute", USER);
        member("Hand", "ha@test.com");
        String id = running("LIST");
        user(HttpMethod.POST, "events/" + id + "/join", null);
        JsonNode open = poll(id, "Noch offen?", "PUBLIC");
        step(id, open, "open");
        vote(id, open, 0, false);

        String text = text(id, "de");
        Assertions.assertThat(text).contains("Vorläufiges Protokoll", "VORLÄUFIG", "noch nicht beendet", "Noch offen?", "Einen Zwischenstand gibt es nicht");
        Assertions.assertThat(text).doesNotContain("Abgegebene", "Ja", "weitere Unterschrift", "Namentliche", "Feststellung");

        step(id, open, "close");
        enter(id, "Hand");
        JsonNode pending = poll(id, "Ohne Ergebnis?", "PUBLIC");
        step(id, pending, "open");
        vote(id, pending, 0, false);
        step(id, pending, "close");
        text = text(id, "de");
        Assertions.assertThat(text.substring(text.indexOf("Ohne Ergebnis?"))).contains("Die Stimmen aus dem Raum fehlen").doesNotContain("Ja", "Abgegebene", "Ute");
        Assertions.assertThat(download(id, "en").getHeaders().getContentDisposition().getFilename()).isEqualTo("Minutes-preliminary-" + clock.today() + ".pdf");
    }

    /** An event without anything, and one with everything the database takes: many pages, characters the font lacks. */
    @Test
    void testAlmostNothingAndVeryMuch() throws IOException {
        Assertions.assertThat(text(event("CODE"), "de")).contains("noch nicht begonnen", "Niemand ist eingetragen", "Es gab keine Abstimmung");

        String id = running("LIST");
        for (int i = 0; i < 150; i++) {
            jdbcTemplate.update("INSERT INTO club_event_attendee (id, version, tenant_id, event_id, name, voting_reason, joined_at, self_joined) VALUES (?, 0, ?, ?, ?, 'ELIGIBLE', CURRENT_TIMESTAMP, true)",
                    "voter" + i, TestTenant.ID, id, String.format("Eva Voter%03d", i));
        }
        JsonNode poll = poll(id, "W".repeat(500), "PUBLIC", "description", "Wort 😀 漢字\n".repeat(150));
        step(id, poll, "open");
        step(id, poll, "close");
        jdbcTemplate.update("UPDATE club_event SET proceedings = ?, name = ?", "Zeile\n\n".repeat(1400), "N".repeat(150));
        String text = text(id, "de");
        Assertions.assertThat(text).contains("Eva Voter000", "Eva Voter149", "In der Anwendung hat niemand abgestimmt", "0,0 %").containsPattern("Seite \\d\\d von \\d\\d");
    }

    /** The head of the minutes is the one of every PDF of the club, with its uploaded logo. */
    @Test
    void testTheLogoOfTheClubIsAtTheTop() throws IOException {
        String id = event("CODE");
        Assertions.assertThat(pictures(id)).isZero();
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(300, 60, BufferedImage.TYPE_INT_RGB), "png", png);
        tenants.savePicture(TestTenant.ID, PictureKind.LOGO, png.toByteArray(), "image/png");
        try {
            Assertions.assertThat(pictures(id)).isEqualTo(1);
            Assertions.assertThat(text(id, "de")).contains("Aero-Club Langenselbold");
        } finally {
            tenants.savePicture(TestTenant.ID, PictureKind.LOGO, null, null);
        }
    }

    private int pictures(String event) throws IOException {
        try (PdfDocument pdf = new PdfDocument(new PdfReader(new ByteArrayInputStream(download(event, "de").getBody())))) {
            PdfDictionary objects = pdf.getFirstPage().getResources().getResource(PdfName.XObject);
            return objects == null ? 0 : objects.size();
        }
    }

    @Test
    void testWhoGetsTheMinutes() {
        member("Ute", USER);
        String id = running("LIST");
        user(HttpMethod.POST, "events/" + id + "/join", null);
        for (String step : List.of("protocol/saved", "protocol/waive")) {
            expect(HttpStatus.FORBIDDEN, HttpMethod.POST, "events/" + id + "/" + step, UserRole.ROLE_USER, null);
            expect(HttpStatus.CONFLICT, HttpMethod.POST, "events/" + id + "/" + step, UserRole.ROLE_ADMIN, null);
        }
        expect(HttpStatus.FORBIDDEN, HttpMethod.GET, "events/" + id + "/protocol", UserRole.ROLE_USER, null);
        expect(HttpStatus.BAD_REQUEST, HttpMethod.GET, "events/" + id + "/protocol?lang=fr", UserRole.ROLE_ADMIN, null);
        expect(HttpStatus.NOT_FOUND, HttpMethod.GET, "events/unknown/protocol", UserRole.ROLE_ADMIN, null);
    }

    @Test
    void testBothLanguagesHaveTheSameTexts() throws IOException {
        List<Properties> languages = new ArrayList<>();
        for (String language : List.of("de", "en")) {
            Properties texts = new Properties();
            texts.load(new java.io.InputStreamReader(new ClassPathResource("protocol/messages_" + language + ".properties").getInputStream(), StandardCharsets.UTF_8));
            languages.add(texts);
        }
        Assertions.assertThat(languages.get(0).stringPropertyNames()).isEqualTo(languages.get(1).stringPropertyNames()).isNotEmpty();
        for (String key : languages.get(0).stringPropertyNames()) {
            for (Properties texts : languages) {
                Assertions.assertThat(texts.getProperty(key).replace("''", "")).as(key).isNotBlank().doesNotContain("'");
            }
            for (int i = 0; i < 2; i++) {
                String value = "{" + i + "}";
                Assertions.assertThat(languages.get(1).getProperty(key).contains(value)).as(key).isEqualTo(languages.get(0).getProperty(key).contains(value));
            }
        }
    }
}
