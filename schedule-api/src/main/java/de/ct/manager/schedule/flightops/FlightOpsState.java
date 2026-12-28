package de.ct.manager.schedule.flightops;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * What the events of a day amount to, with every correction applied: whether the operations run, who is responsible,
 * the direction and the open releases. The only place that reads the events this way; the events are in the order
 * they were entered ({@code seq}).
 */
public final class FlightOpsState {

    private final List<FlightOpsEvent> events;
    /** Original id → its latest correction. */
    private final Map<String, FlightOpsEvent> corrections = new HashMap<>();
    private boolean running;
    private FlightOpsEvent director;
    private FlightOpsEvent instructor;
    private FlightOpsEvent secondInstructor;
    private FlightOpsEvent direction;
    private final Map<String, FlightOpsEvent> openReleases = new LinkedHashMap<>();

    private FlightOpsState(List<FlightOpsEvent> events) {
        this.events = events;
        for (FlightOpsEvent event : events) {
            if (event.getType() == FlightOpsEventType.CORRECTED) {
                corrections.put(event.getRefersTo().getId(), event);
            }
        }
        Set<String> withdrawn = new HashSet<>();
        for (FlightOpsEvent event : events) {
            FlightOpsEvent effective = effective(event);
            if (effective == null) {
                continue;
            }
            switch (event.getType()) {
                case STARTED -> running = true;
                case ENDED, AUTO_ENDED -> running = false;
                case DIRECTOR_TAKEN_OVER -> director = effective;
                case INSTRUCTOR_SET -> instructor = effective.getInstructorName() == null ? null : effective;
                case SECOND_INSTRUCTOR_SET -> secondInstructor = effective.getInstructorName() == null ? null : effective;
                case DIRECTION_SET -> direction = effective;
                case SECTOR_GRANTED -> openReleases.put(event.getId(), effective);
                case SECTOR_WITHDRAWN -> withdrawn.add(event.getRefersTo().getId());
                case CORRECTED -> {
                    // applied with the original
                }
            }
        }
        withdrawn.forEach(openReleases::remove);
        if (secondInstructor != null && Objects.equals(id(secondInstructor), id(instructor))) {
            // only corrections can lead here
            secondInstructor = null;
        }
    }

    public static FlightOpsState of(List<FlightOpsEvent> events) {
        return new FlightOpsState(events);
    }

    /** The event with its latest correction: the correction (which carries every field), the event itself or null when voided. */
    public FlightOpsEvent effective(FlightOpsEvent event) {
        FlightOpsEvent correction = corrections.get(event.getId());
        if (correction == null) {
            return event;
        }
        return correction.isVoided() ? null : correction;
    }

    /** The latest correction of an event, null without. */
    public FlightOpsEvent correctionOf(FlightOpsEvent event) {
        return corrections.get(event.getId());
    }

    public boolean isRunning() {
        return running;
    }

    /** The effective DIRECTOR_TAKEN_OVER (or its correction) of the responsible flight director, null before. */
    public FlightOpsEvent director() {
        return director;
    }

    private static String id(FlightOpsEvent event) {
        return event == null || event.getInstructor() == null ? null : event.getInstructor().getId();
    }

    /** The effective INSTRUCTOR_SET (or its correction) of the flight instructor of the day, null without. */
    public FlightOpsEvent instructor() {
        return instructor;
    }

    /** The effective SECOND_INSTRUCTOR_SET (or its correction), null without. */
    public FlightOpsEvent secondInstructor() {
        return secondInstructor;
    }

    /** The effective DIRECTION_SET (or its correction), null before. */
    public FlightOpsEvent direction() {
        return direction;
    }

    /** Grant id → the effective grant, in the order they were granted. */
    public Map<String, FlightOpsEvent> openReleases() {
        return openReleases;
    }

    /** Whether a sector is released now. */
    public boolean isOpen(String sectorId) {
        return openReleases.values().stream().anyMatch(grant -> sectorId.equals(grant.getSectorId()));
    }

    /** The directions of the day in their order, each once (for the logbook). */
    public List<String> directionNames() {
        List<String> names = new ArrayList<>();
        for (FlightOpsEvent event : events) {
            FlightOpsEvent effective = event.getType() == FlightOpsEventType.DIRECTION_SET ? effective(event) : null;
            if (effective != null && effective.getDirectionName() != null && !names.contains(effective.getDirectionName())) {
                names.add(effective.getDirectionName());
            }
        }
        return names;
    }

    /** The flight directors of the day (their events), in their order. */
    public List<FlightOpsEvent> directors() {
        List<FlightOpsEvent> directors = new ArrayList<>();
        for (FlightOpsEvent event : events) {
            FlightOpsEvent effective = event.getType() == FlightOpsEventType.DIRECTOR_TAKEN_OVER ? effective(event) : null;
            if (effective != null) {
                directors.add(effective);
            }
        }
        return directors;
    }

    /** The names of the flight instructors of the day, the second ones too, in their order, each once. */
    public List<String> instructorNames() {
        return events.stream().filter(event -> event.getType().isInstructor()).map(this::effective).filter(Objects::nonNull)
                .map(FlightOpsEvent::getInstructorName).filter(Objects::nonNull).distinct().toList();
    }

    public int nextSeq() {
        return events.stream().mapToInt(FlightOpsEvent::getSeq).max().orElse(-1) + 1;
    }
}
