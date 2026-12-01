package de.ct.manager.schedule.winch;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** Request and response bodies of the winch book. Entities never leave the service layer. */
public final class WinchDtos {

    private WinchDtos() {
    }

    // --- settings

    /**
     * used: referenced by recorded entries, so removing it only deactivates it. launchTotal: only ropes, the launches
     * counted in total (null for incident types).
     */
    public record OptionResponse(String id, String name, int position, boolean active, boolean used, Long launchTotal) {
    }

    /** defectAircraft: the equipment of the defect book that is the winch, null if none was chosen. */
    public record SettingsResponse(List<OptionResponse> ropes, List<OptionResponse> incidentTypes, AircraftRef defectAircraft) {
    }

    /** An aircraft or equipment of the defect book; label = registration · type, as in the defect book. */
    public record AircraftRef(String id, String label) {
    }

    /** aircraftId null unlinks the winch book from the defect book. */
    public record DefectAircraftRequest(String aircraftId) {
    }

    public record OptionCreateRequest(@NotBlank @Size(max = 100) String name) {
    }

    public record OptionUpdateRequest(@NotBlank @Size(max = 100) String name, boolean active) {
    }

    /** Sets the total of a rope, e.g. 0 to reset it. */
    public record LaunchTotalRequest(@NotNull @PositiveOrZero @Max(MAX_LAUNCH_TOTAL) Integer launchTotal) {
    }

    /** Largest total that can be set for a rope and largest number of launches of a rope on one day. */
    public static final int MAX_LAUNCH_TOTAL = 999_999;
    public static final int MAX_LAUNCHES_PER_DAY = 9_999;

    /** The ids of all options of the list in their new order. */
    public record OrderRequest(@NotNull List<@NotNull String> ids) {
    }

    // --- a day

    public record OptionRef(String id, String name, boolean active) {
    }

    /** text null if there is no remark; version is sent back when changing it, null while there is none. */
    public record RemarkResponse(String text, Integer version, Person updatedBy, Instant updatedAt) {
    }

    /** version: of the remark as the caller loaded it (null if there was none), a different one answers 409. */
    public record RemarkRequest(@Size(max = 4000) String text, Integer version) {
    }

    /** The launches of a rope on a day, entered by hand; 0 removes the count. */
    public record LaunchCountRequest(@NotNull @PositiveOrZero @Max(MAX_LAUNCHES_PER_DAY) Integer launches) {
    }

    public record IncidentRequest(@NotBlank String ropeId, @NotBlank String typeId, @Size(max = 1000) String comment) {
    }

    public record IncidentResponse(String id, OptionRef type, Person driver, Instant createdAt, String comment, boolean deletable) {
    }

    public record PhotoResponse(String id, String filename, String contentType, long size, Person uploadedBy, Instant uploadedAt, boolean deletable) {
    }

    /**
     * launches: of the rope on that day; launchTotal: of the rope in total (as in the settings), as of now;
     * launchesUpdatedBy/At: who changed the count of that day last.
     */
    public record RopeEntries(OptionRef rope, RemarkResponse remark, List<IncidentResponse> incidents, List<PhotoResponse> photos,
            int launches, long launchTotal, Person launchesUpdatedBy, Instant launchesUpdatedAt) {
    }

    /**
     * The page of a day. exists is false for today until the first entry. editable: incidents, photos and launches can be
     * added (only today); remarksEditable: the remarks and the launch counts can be changed (today everybody, earlier days
     * maintenance administrators).
     */
    public record DayDetail(
            LocalDate date,
            boolean today,
            boolean exists,
            RemarkResponse remark,
            List<Person> drivers,
            List<RopeEntries> ropes,
            List<OptionRef> incidentTypes,
            boolean editable,
            boolean remarksEditable) {
    }

    // --- list of days

    public record TypeCount(String typeId, String name, long count) {
    }

    /** launchCount: launches of all ropes on that day. */
    public record DaySummary(LocalDate date, List<Person> drivers, List<TypeCount> incidents, long incidentCount, long photoCount, boolean hasRemarks,
            long launchCount) {
    }
}
