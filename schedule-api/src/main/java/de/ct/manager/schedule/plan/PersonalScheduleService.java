package de.ct.manager.schedule.plan;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.transaction.annotation.Transactional;

import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.tenant.ClubProfile;
import de.ct.manager.schedule.util.AppName;
import de.ct.manager.schedule.util.ClubClock;

/**
 * The services a signed in user is assigned to. Users are matched to participants by e-mail address,
 * only published plans count. Past services disappear together with their plan.
 */
@org.springframework.stereotype.Service
public class PersonalScheduleService {

    /** One assigned service as shown in "my services" and in the calendar export. */
    public record PersonalService(
            String id,
            String planId,
            String planName,
            String serviceName,
            LocalDateTime startTime,
            LocalDateTime endTime,
            List<String> colleagues) {
    }

    private static final DateTimeFormatter ICS_UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");
    private static final DateTimeFormatter ICS_DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final PlanEntryRepository planEntryRepository;
    private final ClubClock clock;
    private final ClubProfile profile;

    public PersonalScheduleService(PlanEntryRepository planEntryRepository,
            ClubClock clock, ClubProfile profile) {
        this.profile = profile;
        this.planEntryRepository = planEntryRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<PersonalService> getServices(String username, boolean includePast) {
        LocalDateTime from = includePast ? LocalDateTime.of(1900, 1, 1, 0, 0) : clock.now();
        List<PlanEntry> own = planEntryRepository.findPublishedByParticipantEmail(username, from);
        if (own.isEmpty()) {
            return List.of();
        }

        Set<String> planIds = own.stream().map(entry -> entry.getPlan().getId()).collect(Collectors.toSet());
        // entries of removed participants have no participant but keep the name
        Map<String, List<PlanEntry>> onDuty = planEntryRepository.findAssignedByPlanIds(planIds).stream()
            .collect(Collectors.groupingBy(PersonalScheduleService::slot));

        return own.stream()
            .map(entry -> new PersonalService(
                entry.getId(),
                entry.getPlan().getId(),
                entry.getPlan().getName(),
                entry.getService().getServicename(),
                entry.getStartTime(),
                entry.getEndTime(),
                onDuty.getOrDefault(slot(entry), List.of()).stream()
                    .filter(colleague -> colleague.getParticipant() == null || !username.equalsIgnoreCase(colleague.getParticipant().getEmail()))
                    .map(PersonalScheduleService::colleagueName)
                    .filter(Objects::nonNull)
                    .distinct()
                    .sorted()
                    .toList()))
            .toList();
    }

    private static String colleagueName(PlanEntry entry) {
        Participant participant = entry.getParticipant();
        return participant != null ? participant.getFirstname() + " " + participant.getLastname() : entry.getParticipantName();
    }

    /**
     * An iCalendar file (RFC 5545) with the services, times in UTC so every calendar shows them right, or as all-day events
     * on the days of the club ({@code allDay}). Both kinds have the same UID, so importing the other one replaces the event.
     */
    public byte[] toIcs(List<PersonalService> services, boolean allDay) {
        String stamp = ICS_UTC.format(Instant.now().atOffset(ZoneOffset.UTC));
        StringBuilder ics = new StringBuilder();
        line(ics, "BEGIN:VCALENDAR");
        line(ics, "VERSION:2.0");
        line(ics, "PRODID:-//" + AppName.SHORT + "//" + AppName.FULL + "//DE");
        // the name calendars offer for a new calendar
        line(ics, "X-WR-CALNAME:" + escape(profile.current().name()));
        line(ics, "CALSCALE:GREGORIAN");
        line(ics, "METHOD:PUBLISH");
        for (PersonalService service : services) {
            line(ics, "BEGIN:VEVENT");
            // keeps the former name of the application: another one would double what was imported before
            line(ics, "UID:" + service.id() + "@serviceschedule");
            line(ics, "DTSTAMP:" + stamp);
            if (allDay) {
                line(ics, "DTSTART;VALUE=DATE:" + ICS_DAY.format(service.startTime()));
                line(ics, "DTEND;VALUE=DATE:" + ICS_DAY.format(dayAfter(service)));
            } else {
                line(ics, "DTSTART:" + utc(service.startTime()));
                line(ics, "DTEND:" + utc(service.endTime()));
            }
            line(ics, "SUMMARY:" + escape(service.serviceName()));
            String description = service.planName()
                + (service.colleagues().isEmpty() ? "" : "\n" + String.join(", ", service.colleagues()));
            line(ics, "DESCRIPTION:" + escape(description));
            line(ics, "END:VEVENT");
        }
        line(ics, "END:VCALENDAR");
        return ics.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** The end of an all-day event is exclusive: the day after the last one; a service until midnight does not touch the next day. */
    static LocalDate dayAfter(PersonalService service) {
        LocalDate first = service.startTime().toLocalDate();
        LocalDate last = service.endTime().minusNanos(1).toLocalDate();
        return (last.isBefore(first) ? first : last).plusDays(1);
    }

    private String utc(LocalDateTime time) {
        return ICS_UTC.format(time.atZone(clock.zone()).withZoneSameInstant(ZoneOffset.UTC));
    }

    private static String slot(PlanEntry entry) {
        return entry.getPlan().getId() + "|" + Objects.toString(entry.getService() == null ? null : entry.getService().getId()) + "|" + entry.getStartTime();
    }

    private static String escape(String text) {
        return text.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\r\n", "\\n").replace("\n", "\\n");
    }

    /** Appends a content line, folded after 75 octets as the standard requires. */
    private static void line(StringBuilder ics, String content) {
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        int start = 0;
        int limit = 75;
        while (bytes.length - start > limit) {
            int end = start + limit;
            while ((bytes[end] & 0xC0) == 0x80) { // never split a UTF-8 character
                end--;
            }
            ics.append(new String(bytes, start, end - start, StandardCharsets.UTF_8)).append("\r\n ");
            start = end;
            limit = 74; // the leading space of a continuation line counts
        }
        ics.append(new String(bytes, start, bytes.length - start, StandardCharsets.UTF_8)).append("\r\n");
    }
}
