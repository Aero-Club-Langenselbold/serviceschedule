package de.ct.manager.schedule.plan;

import java.io.IOException;
import java.time.format.DateTimeFormatter;

import org.springframework.stereotype.Component;

import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.layout.Document;

import de.ct.manager.schedule.tenant.ClubPdfHeader;

/** The top of a plan as PDF: logo and name of the club, name and period of the plan. */
@Component
public class PlanPdfHeader {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final ClubPdfHeader header;

    public PlanPdfHeader(ClubPdfHeader header) {
        this.header = header;
    }

    void addTo(Document document, PdfDocument pdf, Plan plan) throws IOException {
        header.addTo(document, pdf, plan.getName(), plan.getName() + ", " + DAY.format(plan.getDateFrom()) + " – " + DAY.format(plan.getDateUntil()),
                PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD));
    }
}
