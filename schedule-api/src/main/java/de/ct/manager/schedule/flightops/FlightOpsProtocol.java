package de.ct.manager.schedule.flightops;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.text.MessageFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.ResourceBundle;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.itextpdf.io.font.PdfEncodings;
import com.itextpdf.kernel.colors.Color;
import com.itextpdf.kernel.colors.DeviceRgb;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.font.PdfFontFactory.EmbeddingStrategy;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfString;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.borders.Border;
import com.itextpdf.layout.borders.SolidBorder;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import com.itextpdf.layout.properties.VerticalAlignment;

import de.ct.manager.schedule.tenant.ClubPdfHeader;
import de.ct.manager.schedule.util.ClubClock;

/**
 * The minutes of a day of the flight operations as PDF, for every member: who was responsible, the directions, the
 * releases and every event as it was entered, with the corrections next to what they correct (nothing is left out).
 * Texts in {@code flightops/messages_<language>.properties}.
 */
@Component
public class FlightOpsProtocol {

    private static final List<Locale> LANGUAGES = List.of(Locale.GERMANY, Locale.UK);
    private static final Color MUTED = new DeviceRgb(87, 83, 78);
    private static final Color LINE = new DeviceRgb(214, 211, 209);
    private static final Color HEAD = new DeviceRgb(245, 245, 244);
    private static final Color WARNING = new DeviceRgb(255, 241, 194);
    private static final Color STRUCK = new DeviceRgb(168, 162, 158);
    private static final float MARGIN = 48;
    private static final byte[] REGULAR = font("NotoSans-Regular.ttf");
    private static final byte[] BOLD = font("NotoSans-Bold.ttf");

    public record File(String name, byte[] content) {
    }

    private final FlightOpsService service;
    private final ClubPdfHeader header;
    private final ClubClock clock;

    public FlightOpsProtocol(FlightOpsService service, ClubPdfHeader header, ClubClock clock) {
        this.service = service;
        this.header = header;
        this.clock = clock;
    }

    private static byte[] font(String name) {
        try {
            return new ClassPathResource("fonts/" + name).getContentAsByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static PdfFont pdfFont(byte[] content) {
        try {
            return PdfFontFactory.createFont(content, PdfEncodings.IDENTITY_H, EmbeddingStrategy.FORCE_EMBEDDED);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** {@code 404} without operations that day, {@code 400} for an unknown language. */
    @Transactional(readOnly = true)
    public File create(LocalDate date, String language) {
        Locale locale = LANGUAGES.stream().filter(item -> item.getLanguage().equals(language)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown language"));
        FlightOpsService.Day day = service.events(date).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No flight operations that day"));
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        new Writer(locale).write(output, day);
        return new File(new Writer(locale).get("fileName") + "-" + date + ".pdf", output.toByteArray());
    }

    /** One per document, the fonts belong to it. */
    private final class Writer {

        private final Locale locale;
        private final ResourceBundle bundle;
        private final DateTimeFormatter dayFormat;
        private final DateTimeFormatter timeFormat;
        private final PdfFont regular = pdfFont(REGULAR);
        private final PdfFont bold = pdfFont(BOLD);
        private Document document;

        Writer(Locale locale) {
            this.locale = locale;
            this.bundle = ResourceBundle.getBundle("flightops/messages", Locale.of(locale.getLanguage()),
                    ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
            this.dayFormat = DateTimeFormatter.ofPattern(locale.equals(Locale.GERMANY) ? "EEEE, d. MMMM yyyy" : "EEEE, d MMMM yyyy", locale);
            this.timeFormat = DateTimeFormatter.ofPattern("HH:mm", locale);
        }

        String get(String key, Object... values) {
            Object[] texts = new Object[values.length];
            for (int i = 0; i < values.length; i++) {
                texts[i] = String.valueOf(values[i]);
            }
            return new MessageFormat(bundle.getString(key), locale).format(texts);
        }

        private String time(Instant instant) {
            return get("time", timeFormat.format(LocalDateTime.ofInstant(instant, clock.zone())));
        }

        void write(ByteArrayOutputStream output, FlightOpsService.Day day) {
            FlightOpsState state = day.state();
            PdfDocument pdf = new PdfDocument(new PdfWriter(output));
            pdf.setTagged();
            pdf.getCatalog().setLang(new PdfString(locale.toLanguageTag()));
            document = new Document(pdf, PageSize.A4, false);
            document.setMargins(MARGIN, MARGIN, MARGIN + 12, MARGIN);
            document.setFont(regular).setFontSize(10);

            String title = get(state.isRunning() ? "titleRunning" : "title");
            header.addTo(document, pdf, title, title, bold);
            if (state.isRunning()) {
                document.add(text(get("running")).setFont(bold).setBackgroundColor(WARNING).setPadding(6).setMarginBottom(8));
            }
            Table facts = new Table(UnitValue.createPercentArray(new float[] { 30, 70 })).useAllAvailableWidth().setMarginBottom(4);
            fact(facts, "date", dayFormat.format(day.day().getDate()));
            fact(facts, "directors", orNone(String.join("; ", state.directors().stream().map(FlightOpsEvent::getDirectorName).filter(Objects::nonNull).distinct().toList())));
            fact(facts, "instructors", orNone(String.join("; ", state.instructorNames())));
            fact(facts, "directions", orNone(String.join(" / ", state.directionNames())));
            fact(facts, "releases", orNone(String.join("; ", state.openReleases().values().stream()
                    .map(grant -> grant.getSectorName() + " (" + altitude(grant.getLowerAltitude(), grant.getLowerUnit()) + " – "
                            + altitude(grant.getUpperAltitude(), grant.getUpperUnit()) + ")").toList())));
            document.add(facts);

            document.add(text(get("events")).setFont(bold).setFontSize(13).setMarginTop(14).setKeepWithNext(true));
            Table table = new Table(UnitValue.createPercentArray(new float[] { 7, 11, 56, 26 })).useAllAvailableWidth().setMarginTop(4);
            for (String column : List.of("number", "occurred", "event", "recorded")) {
                table.addHeaderCell(cell(get(column)).setFont(bold).setBackgroundColor(HEAD));
            }
            Map<String, Integer> numbers = new HashMap<>();
            day.events().forEach(event -> numbers.put(event.getId(), event.getSeq() + 1));
            for (FlightOpsEvent event : day.events()) {
                FlightOpsEvent correction = event.getType() == FlightOpsEventType.CORRECTED ? null : state.correctionOf(event);
                boolean replaced = correction != null;
                String description = describe(event, numbers);
                if (replaced) {
                    description += "\n" + get(correction.isVoided() ? "voidedBy" : "correctedBy", numbers.get(correction.getId()));
                }
                Color color = replaced ? STRUCK : null;
                table.addCell(cell(String.valueOf(event.getSeq() + 1), color));
                table.addCell(cell(time(event.getOccurredAt()), color));
                table.addCell(cell(description, color));
                String recordedAt = time(event.getRecordedAt());
                table.addCell(cell(event.getRecordedByName() == null ? get("automatically", recordedAt) : get("recordedBy", event.getRecordedByName(), recordedAt), color));
            }
            document.add(table);
            footer(pdf);
            document.close();
        }

        private String describe(FlightOpsEvent event, Map<String, Integer> numbers) {
            return switch (event.getType()) {
                case DIRECTOR_TAKEN_OVER -> get("type.DIRECTOR_TAKEN_OVER", orNone(event.getDirectorName()));
                case INSTRUCTOR_SET, SECOND_INSTRUCTOR_SET -> event.getInstructorName() == null ? get("type." + event.getType() + ".none")
                        : get("type." + event.getType(), event.getInstructorName());
                case DIRECTION_SET -> get("type.DIRECTION_SET", orNone(event.getDirectionName()));
                case SECTOR_GRANTED -> get("type.SECTOR_GRANTED", event.getSectorName(), altitude(event.getLowerAltitude(), event.getLowerUnit()),
                        altitude(event.getUpperAltitude(), event.getUpperUnit()), orNone(event.getContact()));
                case SECTOR_WITHDRAWN -> event.isAutomatic() ? get("type.SECTOR_WITHDRAWN.automatic", event.getSectorName())
                        : get("type.SECTOR_WITHDRAWN", event.getSectorName(), orNone(event.getContact()));
                case CORRECTED -> {
                    FlightOpsEvent original = event.getRefersTo();
                    String change = event.isVoided() ? get("voided", numbers.get(original.getId()))
                            : get("corrected", numbers.get(original.getId()), time(event.getOccurredAt()), describe(corrected(original, event), numbers));
                    yield change + "\n" + get("reason", orNone(event.getComment()));
                }
                default -> get("type." + event.getType());
            };
        }

        /** The original with the fields of its correction, to describe it as it should have been. */
        private static FlightOpsEvent corrected(FlightOpsEvent original, FlightOpsEvent correction) {
            FlightOpsEvent copy = new FlightOpsEvent();
            copy.setType(original.getType());
            copy.setDirectorName(correction.getDirectorName());
            copy.setInstructorName(correction.getInstructorName());
            copy.setDirectionName(correction.getDirectionName());
            copy.setSectorName(correction.getSectorName());
            copy.setLowerAltitude(correction.getLowerAltitude());
            copy.setLowerUnit(correction.getLowerUnit());
            copy.setUpperAltitude(correction.getUpperAltitude());
            copy.setUpperUnit(correction.getUpperUnit());
            copy.setContact(correction.getContact());
            copy.setAutomatic(correction.isAutomatic());
            return copy;
        }

        private String altitude(Integer value, AltitudeUnit unit) {
            return value == null || unit == null ? get("ground") : get("altitude." + unit, value);
        }

        private String orNone(String value) {
            return value == null || value.isBlank() ? get("none") : value;
        }

        private void fact(Table facts, String key, String value) {
            facts.addCell(new Cell().setBorder(Border.NO_BORDER).setPadding(1).setPaddingLeft(0).add(text(get(key)).setMarginBottom(0).setFontColor(MUTED)));
            facts.addCell(new Cell().setBorder(Border.NO_BORDER).setPadding(1).setPaddingLeft(0).add(text(value).setMarginBottom(0)));
        }

        private Cell cell(String value) {
            return cell(value, null);
        }

        private Cell cell(String value, Color color) {
            Paragraph paragraph = text(value).setMarginBottom(0);
            if (color != null) {
                paragraph.setFontColor(color);
            }
            return new Cell().setBorder(new SolidBorder(LINE, 0.5f)).setPadding(3).setKeepTogether(true).add(paragraph);
        }

        private void footer(PdfDocument pdf) {
            int pages = pdf.getNumberOfPages();
            LocalDateTime now = clock.now();
            String created = get("footer", dayFormat.format(now.toLocalDate()) + ", " + get("time", timeFormat.format(now)));
            for (int page = 1; page <= pages; page++) {
                float y = MARGIN - 18;
                document.showTextAligned(text(created).setFontSize(8).setFontColor(MUTED), MARGIN, y, page, TextAlignment.LEFT, VerticalAlignment.BOTTOM, 0);
                document.showTextAligned(text(get("page", page, pages)).setFontSize(8).setFontColor(MUTED), PageSize.A4.getWidth() - MARGIN, y, page,
                        TextAlignment.RIGHT, VerticalAlignment.BOTTOM, 0);
            }
        }
    }

    private static Paragraph text(String text) {
        return new Paragraph().setMarginTop(0).setMarginBottom(4).add(text);
    }
}
