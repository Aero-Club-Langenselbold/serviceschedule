package de.ct.manager.schedule.flightops;

import java.util.Objects;

import org.springframework.stereotype.Component;

import de.ct.manager.schedule.logbook.LogbookEntry;
import de.ct.manager.schedule.logbook.LogbookEntryRepository;
import de.ct.manager.schedule.logbook.LogbookKind;

/**
 * Keeps the logbook entry of a day of the flight operations ({@link LogbookKind#FLIGHT_OPS}, without equipment): written
 * with the first event and rewritten after every one. It carries no language texts: the summary holds the directions of
 * the day ("25 / 07"), the flight directors are its performers, the UI reads the events of the day.
 */
@Component
public class FlightOpsLogbook {

    private static final int MAX_SUMMARY = 200;

    private final LogbookEntryRepository entryRepository;

    public FlightOpsLogbook(LogbookEntryRepository entryRepository) {
        this.entryRepository = entryRepository;
    }

    void write(FlightOpsDay day, FlightOpsState state, FlightOpsEvent first) {
        LogbookEntry entry = entryRepository.findByFlightOpsDay(day).orElseGet(() -> {
            LogbookEntry created = new LogbookEntry();
            created.setFlightOpsDay(day);
            created.setKind(LogbookKind.FLIGHT_OPS);
            created.setDate(day.getDate());
            created.setCreatedBy(first.getRecordedBy());
            return created;
        });
        String summary = String.join(" / ", state.directionNames());
        summary = summary.isEmpty() ? "–" : summary;
        entry.setSummary(summary.length() <= MAX_SUMMARY ? summary : summary.substring(0, MAX_SUMMARY - 1) + "…");
        entry.getPerformers().clear();
        state.directors().stream().map(FlightOpsEvent::getDirector).filter(Objects::nonNull).forEach(entry.getPerformers()::add);
        entryRepository.save(entry);
    }
}
