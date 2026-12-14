package de.ct.manager.schedule.plan;

import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.io.image.ImageDataFactory;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfDocumentInfo;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.borders.Border;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Image;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.UnitValue;
import com.itextpdf.layout.properties.VerticalAlignment;

import de.ct.manager.schedule.tenant.ClubProfile;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.tenant.Tenants.Picture;
import de.ct.manager.schedule.tenant.Tenants.PictureKind;
import de.ct.manager.schedule.tenant.Tenants.Tenant;
import de.ct.manager.schedule.util.AppName;
import lombok.extern.slf4j.Slf4j;

/** The top of a plan as PDF: logo and name of the club, name and period of the plan. */
@Slf4j
@Component
public class PlanPdfHeader {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final float LOGO_HEIGHT = 42;
    private static final float LOGO_WIDTH = 140;

    /**
     * No SVG on purpose: the library loads what a drawing refers to (a style sheet by "@import") even when told not to,
     * so an uploaded logo could make the server call any address.
     */
    private static final Set<String> LOGO_TYPES = Set.of("image/png", "image/jpeg");

    private final ClubProfile profile;
    private final Tenants tenants;

    public PlanPdfHeader(ClubProfile profile, Tenants tenants) {
        this.profile = profile;
        this.tenants = tenants;
    }

    void addTo(Document document, PdfDocument pdf, Plan plan) throws IOException {
        Tenant club = profile.current();
        PdfDocumentInfo info = pdf.getDocumentInfo();
        info.setTitle(plan.getName() + " – " + club.name());
        info.setAuthor(club.name());
        info.setCreator(AppName.SHORT);

        Cell text = cell().add(new Paragraph(club.name()).setFont(PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD)).setFontSize(14).setMargin(0))
                .add(new Paragraph(plan.getName() + ", " + DAY.format(plan.getDateFrom()) + " – " + DAY.format(plan.getDateUntil())).setFontSize(11).setMargin(0));
        Image logo = tenants.picture(club.id(), PictureKind.LOGO).map(picture -> logo(picture, club)).orElse(null);
        Table header = logo == null ? new Table(1) : new Table(UnitValue.createPointArray(new float[] { LOGO_WIDTH + 12, 500 }));
        if (logo != null) {
            header.addCell(cell().add(logo.scaleToFit(LOGO_WIDTH, LOGO_HEIGHT)));
        }
        document.add(header.addCell(text).setMarginBottom(10));
    }

    private static Cell cell() {
        return new Cell().setBorder(Border.NO_BORDER).setPadding(0).setVerticalAlignment(VerticalAlignment.MIDDLE);
    }

    /** null for a picture that cannot be shown: the plan comes without logo then. */
    private static Image logo(Picture picture, Tenant club) {
        // the type sent with the upload says nothing about the content: the library looks at it and knows no SVG here
        if (!LOGO_TYPES.contains(picture.contentType())) {
            return null;
        }
        try {
            return new Image(ImageDataFactory.create(picture.content()));
        } catch (RuntimeException e) {
            log.warn("The logo of the club {} cannot be shown in a PDF: {}", club.slug(), e.toString());
            return null;
        }
    }
}
