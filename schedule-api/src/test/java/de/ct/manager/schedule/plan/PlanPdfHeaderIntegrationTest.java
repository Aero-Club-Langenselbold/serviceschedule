package de.ct.manager.schedule.plan;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import javax.imageio.ImageIO;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;

import com.itextpdf.kernel.pdf.PdfDictionary;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfName;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import com.sun.net.httpserver.HttpServer;

import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.tenant.Tenants.PictureKind;
import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/** Plan 6000 ("World Domination tour") as PDF with the name and the logo of the club. */
@SuppressWarnings("null")
@SqlMergeMode(SqlMergeMode.MergeMode.MERGE)
class PlanPdfHeaderIntegrationTest extends AbstractIntegrationTest {

    /** At the methods: at the class it would replace the users of the base class. */
    @Retention(RetentionPolicy.RUNTIME)
    @Sql(scripts = "classpath:scripts/test-plans.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:scripts/delete-test-plans.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
    @interface WithPlan {
    }

    @Autowired
    private Tenants tenants;

    @AfterEach
    void withoutLogo() {
        tenants.savePicture(TestTenant.ID, PictureKind.LOGO, null, null);
    }

    private PdfDocument pdf() throws IOException {
        ResponseEntity<byte[]> response = restTemplate.exchange(createURLWithPort("plan/download/pdf/6000"), HttpMethod.GET,
                new HttpEntity<>(createHeadersWithToken(UserRole.ROLE_ADMIN)), byte[].class);
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return new PdfDocument(new PdfReader(new ByteArrayInputStream(response.getBody())));
    }

    /** The number of pictures on the first page. */
    private int pictures() throws IOException {
        try (PdfDocument pdf = pdf()) {
            Assertions.assertThat(PdfTextExtractor.getTextFromPage(pdf.getFirstPage())).contains("Aero-Club Langenselbold", "World Domination tour, 01.01.2020");
            PdfDictionary objects = pdf.getFirstPage().getResources().getResource(PdfName.XObject);
            return objects == null ? 0 : objects.size();
        }
    }

    private void logo(byte[] content, String contentType) {
        tenants.savePicture(TestTenant.ID, PictureKind.LOGO, content, contentType);
    }

    @Test
    @WithPlan
    void testNameOfTheClubAndPlan() throws IOException {
        Assertions.assertThat(pictures()).isZero();
        try (PdfDocument pdf = pdf()) {
            Assertions.assertThat(pdf.getDocumentInfo().getTitle()).isEqualTo("World Domination tour – Aero-Club Langenselbold");
            Assertions.assertThat(pdf.getDocumentInfo().getAuthor()).isEqualTo("Aero-Club Langenselbold");
            Assertions.assertThat(pdf.getDocumentInfo().getCreator()).isEqualTo("ACL CMT");
        }
    }

    @Test
    @WithPlan
    void testLogo() throws IOException {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(300, 60, BufferedImage.TYPE_INT_RGB), "png", png);
        logo(png.toByteArray(), "image/png");
        Assertions.assertThat(pictures()).isEqualTo(1);
    }

    /** The plan is more important than its decoration. */
    @Test
    @WithPlan
    void testAPictureThatCannotBeShownIsLeftOut() throws IOException {
        logo("RIFF....WEBPVP8 ".getBytes(StandardCharsets.UTF_8), "image/webp");
        Assertions.assertThat(pictures()).isZero();
        logo("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"40\" height=\"40\"/>".getBytes(StandardCharsets.UTF_8), "image/svg+xml");
        Assertions.assertThat(pictures()).isZero();
        logo("no picture".getBytes(StandardCharsets.UTF_8), "image/png");
        Assertions.assertThat(pictures()).isZero();
    }

    /** The library would load style sheets, fonts and pictures an SVG refers to, whatever type it was uploaded as. */
    @Test
    @WithPlan
    void testAnSvgMakesTheServerCallNothing() throws IOException {
        AtomicInteger calls = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            calls.incrementAndGet();
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
        });
        server.start();
        try {
            String address = "http://" + server.getAddress().getAddress().getHostAddress() + ":" + server.getAddress().getPort();
            byte[] svg = ("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"200\" height=\"40\"><style>@import url(" + address + "/b.css);</style>"
                    + "<image width=\"40\" height=\"40\" href=\"" + address + "/i.png\"/></svg>").getBytes(StandardCharsets.UTF_8);
            for (String type : List.of("image/svg+xml", "image/png")) {
                logo(svg, type);
                Assertions.assertThat(pictures()).as(type).isZero();
            }
            Assertions.assertThat(calls).hasValue(0);
        } finally {
            server.stop(0);
        }
    }
}
