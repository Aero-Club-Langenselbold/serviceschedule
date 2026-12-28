package de.ct.manager.schedule.flightops;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.ContactView;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.DocumentView;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.NamedView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** Requests and answers of the flight operations. Names are those kept with the events, never looked up anew. */
public final class FlightOpsDtos {

    private FlightOpsDtos() {
    }

    /** An altitude; a lower limit of null is the ground. */
    public record Altitude(@NotNull @PositiveOrZero Integer value, @NotNull AltitudeUnit unit) {
    }

    /**
     * An event as it was entered; {@code correctedBy} the latest correction of it (its fields are what counts), {@code voided}
     * when that takes it back.
     */
    public record EventView(String id, int seq, FlightOpsEventType type, Instant occurredAt, Instant recordedAt, String recordedBy, String director,
            String instructor, String direction, String sector, Altitude lower, Altitude upper, String contact, String refersToId, boolean voided, boolean automatic,
            String comment, String correctedById) {
    }

    /** A release that is open: the effective values of its grant. */
    public record OpenRelease(String grantId, String sectorId, String sector, Altitude lower, Altitude upper, String contact, Instant since) {
    }

    /** A rope with its position, e.g. "links", and the name it goes by in the direction of now; position null: nowhere. */
    public record RopeNow(String ropeId, String name, String position) {
    }

    /**
     * A day of the flight operations. {@code contacts}/{@code documents} only for flight directors and operations
     * administrators (null for others), {@code directions}/{@code sectors} what can be chosen,
     * {@code instructors} the flight instructors to choose from (empty for who may not enter or correct anything),
     * {@code winchDirection} the direction the winch driver set today (it goes before {@code direction} for {@code ropes}), null without.
     */
    public record DayView(LocalDate date, boolean today, boolean exists, boolean running, Person director, Person instructor,
            Person secondInstructor, String direction, String directionId,
            List<OpenRelease> openReleases, List<EventView> events, List<RopeNow> ropes, boolean operable, boolean isDirector, boolean correctable,
            List<NamedView> directions, List<NamedView> sectors, List<ContactView> contacts, List<DocumentView> documents, String winchDirection,
            List<Person> instructors) {
    }

    /** Starts the operations of today; the caller becomes the flight director, optionally with the direction and the flight instructor. */
    public record StartRequest(String directionId, String instructorId, Instant occurredAt) {
    }

    /** Only the time: the caller takes over. */
    public record MomentRequest(Instant occurredAt) {
    }

    public record DirectionRequest(@NotBlank String directionId, Instant occurredAt) {
    }

    /** Both flight instructors as they are from now on; null: nobody. A second one needs a first one. */
    public record InstructorsRequest(String instructorId, String secondInstructorId, Instant occurredAt) {
    }

    public record GrantRequest(@NotBlank String sectorId, @Valid Altitude lower, @NotNull @Valid Altitude upper, @NotBlank @Size(max = 200) String contact,
            Instant occurredAt) {
    }

    public record WithdrawRequest(@NotBlank @Size(max = 200) String contact, Instant occurredAt) {
    }

    /**
     * A correction: the fields that may change for the kind of the event (time, instructor, direction, altitudes, contact; null keeps
     * them) or {@code voided}; always with the reason.
     */
    public record CorrectionRequest(Instant occurredAt, String instructorId, String directionId, @Valid Altitude lower, @Valid Altitude upper, @Size(max = 200) String contact,
            boolean voided, @NotBlank @Size(max = 500) String comment) {
    }
}
