package de.ct.manager.schedule.logbook;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import de.ct.manager.schedule.maintenance.MaintenanceAircraft;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.ModuleAccess;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.util.ClubClock;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes a logbook entry of the kind {@link LogbookKind#CHANGE} when a record of an aircraft or other equipment is
 * changed or deleted, so what was there stays in the logbook. Called in the transaction of the change, before a record
 * is deleted; only with the module {@code LOGBOOK}. The entries carry no language texts: the action and the
 * {@link Line lines} are translated by the UI.
 */
@Component
@Slf4j
public class LogbookChanges {

    /** Fields of the {@link Line lines}; the UI translates them ({@code maintenance.logbook.changes.fields.*}). */
    public static final String ITEM = "item";
    public static final String APPROVAL_REQUIRED = "approvalRequired";
    public static final String DESCRIPTION = "description";
    public static final String STATUS = "status";
    public static final String PRIORITY = "priority";

    private static final int MAX_SUMMARY = 200;

    // a mapper of its own: the stored format must not follow the configuration of the API
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final TypeReference<List<Line>> LINES = new TypeReference<>() {
    };

    /**
     * A line of a change: a field with its value before and after (null = not there), e.g. an item of a checklist that
     * was removed ({@code after} null) or added ({@code before} null), or the result of an item when the list was deleted.
     */
    public record Line(String field, String before, String after) {

        public static Line removed(String field, String before) {
            return new Line(field, before, null);
        }

        public static Line added(String field, String after) {
            return new Line(field, null, after);
        }
    }

    private final LogbookEntryRepository entryRepository;
    private final ModuleAccess modules;
    private final ClubClock clock;

    public LogbookChanges(LogbookEntryRepository entryRepository, ModuleAccess modules, ClubClock clock) {
        this.entryRepository = entryRepository;
        this.modules = modules;
        this.clock = clock;
    }

    /**
     * Writes the entry (today, the actor as creator and performer); {@code subject} is the title of the record, for
     * checklists its kind.
     */
    public void record(MaintenanceAircraft aircraft, LogbookChangeAction action, String subject, List<Line> lines, User actor) {
        if (!modules.isActive(ClubModule.LOGBOOK)) {
            return;
        }
        LogbookEntry entry = new LogbookEntry();
        entry.setAircraft(aircraft);
        entry.setDate(clock.today());
        entry.setKind(LogbookKind.CHANGE);
        entry.setChangeAction(action);
        String summary = subject == null || subject.isBlank() ? action.name() : subject.strip();
        entry.setSummary(summary.length() <= MAX_SUMMARY ? summary : summary.substring(0, MAX_SUMMARY - 1) + "…");
        entry.setChangeLines(JSON.writeValueAsString(lines == null ? List.of() : lines));
        entry.setCreatedBy(actor);
        if (actor != null) {
            entry.getPerformers().add(actor);
        }
        entryRepository.save(entry);
        log.info("Logbook of {}: {} '{}'", aircraft.getRegistration(), action, entry.getSummary());
    }

    /** The lines of an entry, empty for entries of other kinds. */
    public static List<Line> lines(LogbookEntry entry) {
        if (entry.getChangeLines() == null || entry.getChangeLines().isBlank()) {
            return List.of();
        }
        return JSON.readValue(entry.getChangeLines(), LINES);
    }

    /**
     * The items removed and added from {@code before} to {@code after}, compared as texts (each text as often as it
     * occurs); only a changed order gives no line.
     */
    public static List<Line> itemChanges(List<String> before, List<String> after) {
        Map<String, Integer> remaining = new HashMap<>();
        after.forEach(text -> remaining.merge(text, 1, Integer::sum));
        List<Line> lines = new ArrayList<>();
        Map<String, Integer> kept = new HashMap<>();
        for (String text : before) {
            if (remaining.getOrDefault(text, 0) > 0) {
                remaining.merge(text, -1, Integer::sum);
                kept.merge(text, 1, Integer::sum);
            } else {
                lines.add(Line.removed(ITEM, text));
            }
        }
        for (String text : after) {
            if (kept.getOrDefault(text, 0) > 0) {
                kept.merge(text, -1, Integer::sum);
            } else {
                lines.add(Line.added(ITEM, text));
            }
        }
        return lines;
    }
}
