package de.ct.manager.schedule.winch;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The texts the winch book writes into the logbook of the winch, one template per line (table
 * {@code winch_logbook_text}, set by winch book administrators). Each lists the placeholders it must contain
 * ({@link #required}), the ones it may contain ({@link #optional}) and which of them are numbers (they allow the plural
 * form {@code {name|one|many}}). See {@link LogbookTemplate} for the syntax.
 */
public enum WinchLogbookText {

    /** Summary of the entry; parts = the launches and incidents parts, joined by ", ". */
    SUMMARY(List.of("parts"), List.of()),
    /** Launches part of the summary, only used when there were launches. */
    SUMMARY_LAUNCHES(List.of("launches"), List.of()),
    /** Incidents part of the summary, only used when there were incidents; types = their types, joined by ", ". */
    SUMMARY_INCIDENTS(List.of("incidents"), List.of("types")),
    /** The remark of the day. */
    DAY_REMARK(List.of("remark"), List.of()),
    /** Heading of a rope; launches of the rope that day (0 without count). */
    ROPE(List.of("rope"), List.of("launches")),
    /** An incident; time HH:mm, driver = name of the winch driver (empty if unknown), comment may be empty. */
    INCIDENT(List.of("type"), List.of("time", "driver", "comment")),
    /** An answer to a question of an incident. */
    ANSWER(List.of("question", "answer"), List.of()),
    /** The answer "yes" of a yes/no question. */
    ANSWER_YES(List.of(), List.of()),
    /** The answer "no" of a yes/no question. */
    ANSWER_NO(List.of(), List.of()),
    /** The material of an incident, joined by ", ". */
    INCIDENT_MATERIAL(List.of("material"), List.of()),
    /** Material of an incident that does not work together (compound material of different compounds), joined by ", ". */
    INCOMPATIBLE_MATERIAL(List.of("material"), List.of()),
    /** The remark of a rope. */
    ROPE_REMARK(List.of("remark"), List.of()),
    /** The photos of a rope. */
    PHOTOS(List.of("photos"), List.of()),
    /** Heading of the winch training. */
    TRAINING_HEADER(List.of(), List.of()),
    /** A student at the side of an instructor. */
    TRAINING(List.of("student", "launches"), List.of("instructor")),
    /**
     * Summary of the logbook entry written when a rope is retired (an entry of its own, editable like any other);
     * launches = its launch total.
     */
    ROPE_RETIRED(List.of("rope"), List.of("launches")),
    /** Its time in use: from (empty if unknown) and to as dates, days with entries, launch total. */
    ROPE_RETIRED_USE(List.of("to"), List.of("from", "days", "launches")),
    /** Its incidents, only when there were any; types = count and type, joined by ", ". */
    ROPE_RETIRED_INCIDENTS(List.of("incidents"), List.of("types")),
    /** The comment given when retiring it, only with a comment. */
    ROPE_RETIRED_COMMENT(List.of("comment"), List.of());

    /** Placeholders holding numbers, wherever they are used. */
    static final Set<String> NUMBERS = Set.of("launches", "incidents", "photos", "days");

    /** Longest template, as the column allows. */
    public static final int MAX_LENGTH = 300;

    private final List<String> required;
    private final List<String> optional;

    WinchLogbookText(List<String> required, List<String> optional) {
        this.required = required;
        this.optional = optional;
    }

    public List<String> required() {
        return required;
    }

    public List<String> optional() {
        return optional;
    }

    /** The number placeholders of this template. */
    public List<String> numbers() {
        return Stream.concat(required.stream(), optional.stream()).filter(NUMBERS::contains).toList();
    }

    /** Parses a template for this text; IllegalArgumentException with the reason if it is not valid. */
    public LogbookTemplate parse(String template) {
        if (template == null || template.isBlank()) {
            throw new IllegalArgumentException("empty");
        }
        if (template.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("too long");
        }
        if (template.contains("\n") || template.contains("\r")) {
            throw new IllegalArgumentException("line break");
        }
        LogbookTemplate parsed = LogbookTemplate.parse(template, Set.copyOf(Stream.concat(required.stream(), optional.stream()).toList()), NUMBERS);
        List<String> missing = required.stream().filter(name -> !parsed.values().contains(name)).toList();
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("missing {" + String.join("}, {", missing) + "}");
        }
        return parsed;
    }
}
