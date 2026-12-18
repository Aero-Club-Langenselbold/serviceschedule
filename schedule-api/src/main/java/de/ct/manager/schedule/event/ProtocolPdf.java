package de.ct.manager.schedule.event;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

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
import com.itextpdf.kernel.pdf.canvas.draw.SolidLine;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.borders.Border;
import com.itextpdf.layout.borders.SolidBorder;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Div;
import com.itextpdf.layout.element.IBlockElement;
import com.itextpdf.layout.element.LineSeparator;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.element.Text;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import com.itextpdf.layout.properties.VerticalAlignment;

import de.ct.manager.schedule.event.ClubEventPoll.Status;
import de.ct.manager.schedule.event.PollOption.Kind;
import de.ct.manager.schedule.tenant.ClubPdfHeader;

/** Draws the minutes: what is in them is decided by {@link EventProtocol}. One object per document, the fonts belong to it. */
final class ProtocolPdf {

    private static final Color MUTED = new DeviceRgb(87, 83, 78);
    private static final Color LINE = new DeviceRgb(214, 211, 209);
    private static final Color HEAD = new DeviceRgb(245, 245, 244);
    private static final Color WARNING = new DeviceRgb(255, 241, 194);
    private static final float MARGIN = 48;
    private static final float SIZE = 10;
    private static final float SMALL = 8;
    private static final String NO_VALUE = "–";
    /** Between names, which have a comma themselves: "Muster, Eva". */
    private static final String NAMES = "; ";

    private final ProtocolTexts texts;
    private final PdfFont regular;
    private final PdfFont bold;
    private final Function<Instant, LocalDateTime> local;
    private Document document;

    ProtocolPdf(ProtocolTexts texts, byte[] regular, byte[] bold, Function<Instant, LocalDateTime> local) {
        this.texts = texts;
        this.local = local;
        this.regular = font(regular);
        this.bold = font(bold);
    }

    private static PdfFont font(byte[] content) {
        try {
            return PdfFontFactory.createFont(content, PdfEncodings.IDENTITY_H, EmbeddingStrategy.FORCE_EMBEDDED);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    void write(OutputStream output, ClubEvent event, AttendanceService.Votes votes, List<ClubEventAttendee> attendees, List<ClubEventMotion> motions,
            List<EventProtocol.Poll> polls, LocalDateTime now, ClubPdfHeader header) {
        boolean preliminary = event.getStatus() != EventStatus.ENDED;
        PdfDocument pdf = new PdfDocument(new PdfWriter(output));
        pdf.setTagged();
        pdf.getCatalog().setLang(new PdfString(texts.locale().toLanguageTag()));
        // the pages are kept until the end: only then it is known how many there are
        document = new Document(pdf, PageSize.A4, false);
        document.setMargins(MARGIN, MARGIN, MARGIN + 12, MARGIN);
        document.setFont(regular).setFontSize(SIZE);

        String title = texts.get(preliminary ? "titlePreliminary" : "title") + ": " + event.getName();
        header.addTo(document, pdf, title, title, bold);
        if (preliminary) {
            document.add(text(texts.get("preliminary")).setFont(bold).setBackgroundColor(WARNING).setPadding(6).setMarginBottom(8));
        }
        event(event);
        quorum(votes);
        attendance(event, attendees);
        motions(motions);
        polls(polls, motions);
        if (event.getProceedings() != null) {
            heading("proceedings");
            document.add(text(event.getProceedings()));
        }
        if (!preliminary) {
            signatures(event);
        }
        footer(pdf, now);
        document.close();
    }

    // --- sections

    private void event(ClubEvent event) {
        Table facts = facts();
        fact(facts, "scheduled", period(event.getStartsAt(), event.getEndsAt()));
        fact(facts, "place", orMissing(event.getLocation()));
        fact(facts, "started", event.getStartedAt() == null ? texts.get("notStarted") : moment(event.getStartedAt()));
        fact(facts, "ended", event.getEndedAt() == null ? texts.get("notEnded") : moment(event.getEndedAt()));
        fact(facts, "chairperson", orMissing(event.getChairperson()));
        fact(facts, "minuteTaker", orMissing(event.getMinuteTaker()));
        fact(facts, "convocation", orMissing(event.getConvocation()));
        fact(facts, "dulyConvened", texts.yesNo(event.isDulyConvened()));
        fact(facts, "agendaAnnounced", texts.yesNo(event.isAgendaAnnounced()));
        document.add(facts);
        if (event.getDescription() != null) {
            heading("agenda");
            document.add(text(event.getDescription()));
        }
    }

    private String period(LocalDateTime start, LocalDateTime end) {
        if (end == null) {
            return texts.dayTime(start);
        }
        return texts.dayTime(start) + " – " + (end.toLocalDate().equals(start.toLocalDate()) ? texts.time(end) : texts.dayTime(end));
    }

    private void quorum(AttendanceService.Votes votes) {
        heading("quorum");
        document.add(text(votes.quorum() == null ? texts.get("quorumNone", votes.all()) : texts.get("quorumNeeded", votes.quorum(), votes.all())));
    }

    private void attendance(ClubEvent event, List<ClubEventAttendee> attendees) {
        heading("attendance");
        if (attendees.isEmpty()) {
            document.add(text(texts.get("attendanceNone")));
            return;
        }
        document.add(text(texts.get("attendanceSummary", attendees.size(), attendees.stream().filter(attendee -> attendee.getVotingReason() == VotingRights.Reason.ELIGIBLE).count())));
        if (event.getYouthRepresentative() != null) {
            document.add(text(texts.get("youthRepresentative", event.getYouthRepresentative().getFullname())));
        }
        // of a meeting over several days the time alone would say too little
        LocalDate day = event.getStartsAt().toLocalDate();
        Table table = table(new float[] { 44, 16, 20, 20 }, "name", "vote", "joined", "left");
        for (ClubEventAttendee attendee : attendees) {
            table.addCell(cell(attendee.isSelfJoined() ? attendee.getName() : texts.get("enteredByHand", attendee.getName())));
            table.addCell(cell(texts.yesNo(attendee.getVotingReason() == VotingRights.Reason.ELIGIBLE)));
            table.addCell(cell(time(attendee.getJoinedAt(), day)));
            table.addCell(cell(attendee.getLeftAt() == null ? NO_VALUE : time(attendee.getLeftAt(), day)));
        }
        document.add(table);
        if (attendees.stream().anyMatch(attendee -> !attendee.isSelfJoined())) {
            document.add(small(texts.get("enteredHint")));
        }
    }

    /** Numbered in their order; the polls refer to the numbers. Left out without any. */
    private void motions(List<ClubEventMotion> motions) {
        if (motions.isEmpty()) {
            return;
        }
        heading("motions");
        for (int i = 0; i < motions.size(); i++) {
            ClubEventMotion motion = motions.get(i);
            Div top = new Div().setKeepTogether(true).setMarginTop(i == 0 ? 0 : 8);
            top.add(text(motionTitle(i + 1, motion)).setFont(bold).setKeepWithNext(true));
            Table facts = facts();
            fact(facts, "movers", motion.getMovers().isEmpty() ? texts.get("missing") : String.join(NAMES, motion.getMovers().stream().map(MotionMover::getName).toList()));
            if (motion.getUrl() != null) {
                fact(facts, "link", motion.getUrl());
            }
            if (motion.hasFile()) {
                fact(facts, "file", motion.getFileName() == null ? texts.get("fileWithoutName") : motion.getFileName());
            }
            top.add(facts);
            if (motion.getDescription() != null) {
                top.add(text(motion.getDescription()));
            }
            document.add(top);
        }
    }

    private String motionTitle(int number, ClubEventMotion motion) {
        return texts.get("motionTitle", number, motion.getTitle());
    }

    private void polls(List<EventProtocol.Poll> polls, List<ClubEventMotion> motions) {
        heading("polls");
        if (polls.isEmpty()) {
            document.add(text(texts.get("pollsNone")));
        }
        for (int i = 0; i < polls.size(); i++) {
            poll(i + 1, polls.get(i), motions);
        }
    }

    private void poll(int number, EventProtocol.Poll report, List<ClubEventMotion> motions) {
        ClubEventPoll poll = report.poll();
        boolean result = poll.getResultAt() != null;
        boolean external = result && !poll.isAnonymous() && poll.getExternalBallots() > 0;

        Div top = new Div().setKeepTogether(true).setMarginTop(number == 1 ? 0 : 12);
        top.add(text(number + ". " + poll.getQuestion()).setFont(bold).setFontSize(11).setKeepWithNext(true));
        if (poll.getDescription() != null) {
            top.add(text(poll.getDescription()));
        }
        Table facts = facts();
        if (poll.getMotion() != null) {
            String motionId = poll.getMotion().getId();
            for (int i = 0; i < motions.size(); i++) {
                if (motions.get(i).getId().equals(motionId)) {
                    fact(facts, "motion", motionTitle(i + 1, motions.get(i)));
                }
            }
        }
        fact(facts, "type", texts.get("type." + poll.getType()) + (poll.getMaxChoices() > 1 ? ", " + texts.get("several", poll.getMaxChoices()) : ""));
        fact(facts, "opened", moment(poll.getOpenedAt()));
        if (poll.getStatus() == Status.CLOSED) {
            fact(facts, "closed", texts.get("closed." + poll.getCloseReason(), moment(poll.getClosedAt())));
        }
        if (poll.getQuorumVotes() != null) {
            fact(facts, "quorumAtOpening", poll.getQuorumNeeded() == null ? poll.getQuorumVotes().toString() : texts.get("quorumAtOpeningNeeded", poll.getQuorumVotes(), poll.getQuorumNeeded()));
        }
        if (!report.excluded().isEmpty()) {
            fact(facts, "excluded", String.join(NAMES, report.excluded()));
        }
        if (result) {
            fact(facts, "entitled", poll.getEntitledVotes().toString());
            fact(facts, "ballots", external ? texts.get("ballotsExternal", poll.getBallots(), poll.getExternalBallots()) : poll.getBallots().toString());
            if (poll.getCorrectedAt() != null) {
                fact(facts, "corrected", moment(poll.getCorrectedAt()));
            }
        }
        top.add(facts);
        if (!result) {
            document.add(top.add(text(texts.get(poll.getStatus() == Status.OPEN ? "open" : "pending"))));
            return;
        }
        document.add(top.add(result(poll, external)).add(small(texts.get(poll.getMaxChoices() > 1 ? "baseSeveral" : "base"))));
        if (report.names() != null) {
            names(report, external);
        }
        document.add(new Div().setKeepTogether(true).add(text(texts.get("decision")).setMarginTop(4)).add(line().setMarginTop(22)));
    }

    private Table result(ClubEventPoll poll, boolean external) {
        Table table = external ? table(new float[] { 46, 16, 22, 16 }, "option", "votes", "votesExternal", "share") : table(new float[] { 60, 20, 20 }, "option", "votes", "share");
        int base = poll.getBallots() - poll.getOptions().stream().filter(option -> option.getKind() == Kind.ABSTAIN).mapToInt(PollOption::getVotes).sum();
        for (PollOption option : poll.getOptions()) {
            table.addCell(cell(label(option)));
            table.addCell(cell(option.getVotes().toString()));
            if (external) {
                table.addCell(cell(option.getExternalVotes() == null ? NO_VALUE : option.getExternalVotes().toString()));
            }
            table.addCell(cell(option.getKind() == Kind.ABSTAIN ? NO_VALUE : texts.percent(option.getVotes(), base)));
        }
        return table;
    }

    private void names(EventProtocol.Poll report, boolean external) {
        document.add(text(texts.get("names")).setFont(bold).setMarginTop(4).setKeepWithNext(true));
        if (report.names().isEmpty()) {
            document.add(text(texts.get("namesNone")));
        }
        for (PollOption option : report.poll().getOptions()) {
            List<EventProtocol.Name> names = report.names().get(option.getId());
            if (names != null) {
                document.add(paragraph().add(new Text(texts.get("namesOf", label(option)) + " ").setFont(bold))
                        .add(names.stream().map(name -> name.youth() ? texts.get("youthVote", name.name()) : name.name()).collect(Collectors.joining(NAMES))));
            }
        }
        if (external) {
            document.add(small(texts.get("namesExternal")));
        }
    }

    private void signatures(ClubEvent event) {
        Div div = new Div().setKeepTogether(true).add(headingText("signatures"));
        div.add(signature(texts.get("chairperson"), event.getChairperson()));
        div.add(signature(texts.get("minuteTaker"), event.getMinuteTaker()));
        div.add(signature(texts.get("signatureOther"), null));
        div.add(small(texts.get("keep")).setMarginTop(10));
        document.add(div);
    }

    private Table signature(String role, String name) {
        Table table = new Table(UnitValue.createPercentArray(new float[] { 40, 6, 54 })).useAllAvailableWidth().setMarginTop(34);
        table.addCell(signatureCell(texts.get("signaturePlace")));
        table.addCell(new Cell().setBorder(Border.NO_BORDER));
        return table.addCell(signatureCell(name == null ? role : name + ", " + role));
    }

    private Cell signatureCell(String text) {
        return new Cell().setBorder(Border.NO_BORDER).setBorderTop(new SolidBorder(0.7f)).setPadding(0).setPaddingTop(2).add(small(text));
    }

    private void footer(PdfDocument pdf, LocalDateTime now) {
        int pages = pdf.getNumberOfPages();
        String text = texts.get("footer", texts.dayTime(now));
        for (int page = 1; page <= pages; page++) {
            float y = MARGIN - 18;
            document.showTextAligned(small(text), MARGIN, y, page, TextAlignment.LEFT, VerticalAlignment.BOTTOM, 0);
            document.showTextAligned(small(texts.get("page", page, pages)), PageSize.A4.getWidth() - MARGIN, y, page, TextAlignment.RIGHT, VerticalAlignment.BOTTOM, 0);
        }
    }

    // --- parts

    private String label(PollOption option) {
        return option.getKind() == Kind.CUSTOM ? option.getLabel() : texts.get("kind." + option.getKind());
    }

    private String orMissing(String value) {
        return value == null ? texts.get("missing") : value;
    }

    private String moment(Instant instant) {
        return texts.dayTime(local.apply(instant));
    }

    private String time(Instant instant, LocalDate day) {
        LocalDateTime moment = local.apply(instant);
        return moment.toLocalDate().equals(day) ? texts.time(moment) : texts.dayTime(moment);
    }

    private void heading(String key) {
        document.add(headingText(key));
    }

    private Paragraph headingText(String key) {
        return text(texts.get(key)).setFont(bold).setFontSize(13).setMarginTop(14).setKeepWithNext(true);
    }

    private static Paragraph paragraph() {
        return new Paragraph().setMarginTop(0).setMarginBottom(4);
    }

    private static Paragraph text(String text) {
        return paragraph().add(text);
    }

    private static Paragraph small(String text) {
        return text(text).setFontSize(SMALL).setFontColor(MUTED);
    }

    private static Table facts() {
        return new Table(UnitValue.createPercentArray(new float[] { 34, 66 })).useAllAvailableWidth().setMarginBottom(4);
    }

    private void fact(Table facts, String key, String value) {
        facts.addCell(plain(text(texts.get(key)).setMarginBottom(0).setFontColor(MUTED)));
        facts.addCell(plain(text(value).setMarginBottom(0)));
    }

    private static Cell plain(IBlockElement content) {
        return new Cell().setBorder(Border.NO_BORDER).setPadding(1).setPaddingLeft(0).add(content);
    }

    /** With the names of the columns, repeated on every page. */
    private Table table(float[] widths, String... columns) {
        Table table = new Table(UnitValue.createPercentArray(widths)).useAllAvailableWidth().setMarginTop(4).setMarginBottom(4);
        for (String column : columns) {
            table.addHeaderCell(cell(texts.get(column)).setFont(bold).setBackgroundColor(HEAD));
        }
        return table;
    }

    private static Cell cell(String text) {
        return new Cell().setBorder(new SolidBorder(LINE, 0.5f)).setPadding(3).setKeepTogether(true).add(text(text).setMarginBottom(0));
    }

    private static LineSeparator line() {
        return new LineSeparator(new SolidLine(0.7f));
    }
}
