package de.ct.manager.schedule.plan;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;

import tools.jackson.core.type.TypeReference;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;

import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

@SuppressWarnings("null") // null warnings in assertions are false-positives
@SqlMergeMode(SqlMergeMode.MergeMode.MERGE) // keeps the users of the base class
class PlanDayCommentIntegrationTest extends AbstractIntegrationTest {

    /** Plan "World Domination tour" (2020-01-01 – 2020-07-01) with entries on 1, 2 and 3 January 2020. */
    private static final String PLAN = "6000";

    @Autowired
    private PlanDayCommentRepository repository;

    @Autowired
    private PlanRepository planRepository;

    private ResponseEntity<List<PlanDayCommentService.DayComment>> put(UserRole role, String date, String comment) {
        HttpHeaders headers = createHeadersWithToken(role);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return parse(restTemplate.exchange(createURLWithPort("plan/" + PLAN + "/day-comments/" + date), HttpMethod.PUT,
            new HttpEntity<>(Map.of("comment", comment), headers), String.class));
    }

    private ResponseEntity<List<PlanDayCommentService.DayComment>> list(UserRole role, String plan) {
        return parse(restTemplate.exchange(createURLWithPort("plan/" + plan + "/day-comments"), HttpMethod.GET,
            new HttpEntity<>(null, createHeadersWithToken(role)), String.class));
    }

    /** Error answers carry {@code { error }}: only successful ones are read as list. */
    private ResponseEntity<List<PlanDayCommentService.DayComment>> parse(ResponseEntity<String> response) {
        if (!response.getStatusCode().is2xxSuccessful()) {
            return ResponseEntity.status(response.getStatusCode()).build();
        }
        return ResponseEntity.ok(objectMapper.readValue(response.getBody(), new TypeReference<List<PlanDayCommentService.DayComment>>() {}));
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-plans.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-test-plans.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testScheduleAdministratorsSetChangeAndRemoveComments() {
        ResponseEntity<List<PlanDayCommentService.DayComment>> created = put(UserRole.ROLE_ADMIN, "2020-01-02", "  Vereinsfest – Flugbetrieb ab 14 Uhr ");
        Assertions.assertThat(created.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(created.getBody()).containsExactly(
            new PlanDayCommentService.DayComment(LocalDate.of(2020, 1, 2), "Vereinsfest – Flugbetrieb ab 14 Uhr"));

        put(UserRole.ROLE_ADMIN, "2020-01-01", "Neujahr");
        ResponseEntity<List<PlanDayCommentService.DayComment>> changed = put(UserRole.ROLE_ADMIN, "2020-01-02", "Vereinsfest");
        // ordered by date, one comment per day
        Assertions.assertThat(changed.getBody()).containsExactly(
            new PlanDayCommentService.DayComment(LocalDate.of(2020, 1, 1), "Neujahr"),
            new PlanDayCommentService.DayComment(LocalDate.of(2020, 1, 2), "Vereinsfest"));

        // members read them
        ResponseEntity<List<PlanDayCommentService.DayComment>> read = list(UserRole.ROLE_USER, PLAN);
        Assertions.assertThat(read.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(read.getBody()).hasSize(2);

        // blank removes
        ResponseEntity<List<PlanDayCommentService.DayComment>> removed = put(UserRole.ROLE_ADMIN, "2020-01-01", "   ");
        Assertions.assertThat(removed.getBody()).containsExactly(new PlanDayCommentService.DayComment(LocalDate.of(2020, 1, 2), "Vereinsfest"));
        Assertions.assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-plans.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-test-plans.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testInvalidRequestsAreRefused() {
        Assertions.assertThat(put(UserRole.ROLE_USER, "2020-01-02", "Nope").getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(put(UserRole.ROLE_ADMIN, "2020-01-02", "x".repeat(PlanDayComment.MAX_LENGTH + 1)).getStatusCode())
            .isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(put(UserRole.ROLE_ADMIN, "2019-12-31", "before the plan").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(put(UserRole.ROLE_ADMIN, "2020-07-02", "after the plan").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(put(UserRole.ROLE_ADMIN, "not-a-date", "x").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Assertions.assertThat(list(UserRole.ROLE_ADMIN, "unknown").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(repository.count()).isZero();

        // the last day of the plan is still in it
        Assertions.assertThat(put(UserRole.ROLE_ADMIN, "2020-07-01", "last day").getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(put(UserRole.ROLE_ADMIN, "2020-07-01", "x".repeat(PlanDayComment.MAX_LENGTH)).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-plans.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-test-plans.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testThePdfShowsTheCommentBelowTheDate() throws IOException {
        put(UserRole.ROLE_ADMIN, "2020-01-02", "Vereinsfest am Platz");

        ResponseEntity<byte[]> response = restTemplate.exchange(createURLWithPort("plan/download/pdf/" + PLAN), HttpMethod.GET,
            new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_USER)), byte[].class);

        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        try (PdfDocument pdf = new PdfDocument(new PdfReader(new ByteArrayInputStream(response.getBody())))) {
            String text = PdfTextExtractor.getTextFromPage(pdf.getPage(1));
            Assertions.assertThat(text).contains("02.01.2020").contains("Vereinsfest am Platz");
            // the comment is in the row of its day, before the next day
            Assertions.assertThat(text.indexOf("Vereinsfest am Platz")).isBetween(text.indexOf("02.01.2020"), text.indexOf("03.01.2020"));
        }
    }

    @Test
    @Sql(scripts = "classpath:scripts/test-plans.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-test-plans.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    void testCommentsGoWithThePlan() {
        put(UserRole.ROLE_ADMIN, "2020-01-02", "Vereinsfest");
        Assertions.assertThat(repository.count()).isEqualTo(1);

        ResponseEntity<Void> deleted = restTemplate.exchange(createURLWithPort("plan/delete/" + PLAN), HttpMethod.DELETE,
            new HttpEntity<>(null, createHeadersWithToken(UserRole.ROLE_ADMIN)), Void.class);

        Assertions.assertThat(deleted.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(planRepository.existsById(PLAN)).isFalse();
        Assertions.assertThat(repository.count()).isZero();
    }
}
