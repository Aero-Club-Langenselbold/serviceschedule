package de.ct.manager.schedule.logbook;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import de.ct.manager.schedule.maintenance.DefectStatus;
import de.ct.manager.schedule.maintenance.InventoryCounting;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public final class LogbookDtos {

    private LogbookDtos() {
    }

    /**
     * A material line: {@code id} of a line of the entry to keep it (also when its item was deleted meanwhile), or
     * {@code itemId} of an inventory item for a new line. {@code quantity} is required for items counted as COUNT.
     */
    public record MaterialRequest(String id, String itemId, @Positive @Max(1_000_000) Integer quantity) {
    }

    /**
     * Creates or replaces an entry. {@code aircraftId} may be left out for incidents only ({@link LogbookKind#allowsNoEquipment()}),
     * entries without equipment have no defects and only material that fits everything. {@code markDefectsDone} reports the linked defects that are still open as done.
     * {@code version} is the version the caller loaded (updates only, {@code 409} if somebody else changed it).
     */
    public record LogbookEntryRequest(
            String aircraftId,
            @NotNull LocalDate date,
            @NotNull LogbookKind kind,
            @NotBlank @Size(max = 200) String summary,
            @Size(max = 20000) String details,
            @NotEmpty Set<String> performerIds,
            List<@Valid MaterialRequest> materials,
            Set<String> defectIds,
            boolean markDefectsDone,
            Integer version) {
    }

    /** counting null: the item was deleted. */
    public record MaterialResponse(String id, String itemId, String name, String unit, InventoryCounting counting, Integer quantity) {
    }

    public record LinkedDefect(String id, String title, DefectStatus status, boolean signed) {
    }

    public record PhotoResponse(String id, String filename, String contentType, long size, Person uploadedBy, Instant uploadedAt, boolean deletable) {
    }

    public record LogbookEntryResponse(
            String id,
            Integer version,
            /** null: an entry without equipment. */
            String aircraftId,
            String aircraftLabel,
            LocalDate date,
            LogbookKind kind,
            String summary,
            String details,
            List<Person> performers,
            List<MaterialResponse> materials,
            List<LinkedDefect> defects,
            List<PhotoResponse> photos,
            Person createdBy,
            Instant createdAt,
            Person updatedBy,
            Instant updatedAt,
            boolean editable,
            boolean deletable,
            /** Written by the winch book: the day (= date) is changed there, the entry follows it. */
            boolean winchBook,
            /** Written by the winch book: an incident of the day used material that does not work together. */
            boolean incompatibleMaterial,
            /** Entries of the kind CHANGE: what happened to the record (the summary is its subject); null otherwise. */
            ChangeResponse change,
            /** Entries of the kind FLIGHT_OPS: the day of the flight operations (its events are read there); null otherwise. */
            LocalDate flightOpsDate) {
    }

    /** A record of a change: the action and its lines, both translated by the UI. */
    public record ChangeResponse(LogbookChangeAction action, List<LogbookChanges.Line> lines) {
    }
}
