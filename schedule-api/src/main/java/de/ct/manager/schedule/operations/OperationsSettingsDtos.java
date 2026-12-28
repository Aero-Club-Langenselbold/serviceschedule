package de.ct.manager.schedule.operations;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import de.ct.manager.schedule.operations.OperationsContact.ContactKind;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class OperationsSettingsDtos {

    private OperationsSettingsDtos() {
    }

    /** A service as it is offered for a role. */
    public record ServiceRef(String id, String name) {
    }

    /** The services that give each role, and every service of the club to choose from. */
    public record RoleSettings(List<ServiceRef> flightDirectorServices, List<ServiceRef> flightInstructorServices, List<ServiceRef> services) {
    }

    /** Replaces the services of both roles; unknown ids {@code 400}. */
    public record RolesRequest(@NotNull Set<String> flightDirectorServiceIds, @NotNull Set<String> flightInstructorServiceIds) {
    }

    /** What the signed in user may do in the operations, for the menus of the UI; flightDirector/flightInstructor: the roles of the member, without the administrators. */
    public record OperationsAccess(boolean flightOperations, boolean checklistApproval, boolean settings, boolean flightDirector, boolean flightInstructor) {
    }

    // --- the settings of the flight operations

    /** Where a rope lies; {@code positionId} null: nowhere. */
    public record RopeAssignment(@NotBlank String ropeId, String positionId) {
    }

    public record DirectionView(String id, String name, List<RopeAssignment> ropes) {
    }

    public record SectorView(String id, String name, String description) {
    }

    public record ContactView(String id, ContactKind kind, String name, String phone, String note) {
    }

    public record DocumentView(String id, String title, String fileName, String contentType, long sizeBytes, Person uploadedBy, Instant uploadedAt) {
    }

    public record NamedView(String id, String name) {
    }

    /** A rope in use with its fixed position: what is counted for the rope belongs to it, also while the names follow the direction. */
    public record RopeView(String id, String name, String positionId) {
    }

    /** Everything of the operations settings but the roles. */
    public record OperationsSettings(boolean ropePositionsFollowDirection, List<DirectionView> directions, List<SectorView> sectors,
            List<ContactView> contacts, List<DocumentView> documents, List<NamedView> ropePositions, List<RopeView> ropes) {
    }

    /** An entry of a list that replaces the former one: with the id of an entry to keep it, without for a new one. */
    public record DirectionItem(String id, @NotBlank @Size(max = 20) String name) {
    }

    public record DirectionsRequest(@NotNull @Size(max = 50) List<@Valid @NotNull DirectionItem> directions) {
    }

    public record SectorItem(String id, @NotBlank @Size(max = 100) String name, @Size(max = 500) String description) {
    }

    public record SectorsRequest(@NotNull @Size(max = 200) List<@Valid @NotNull SectorItem> sectors) {
    }

    public record ContactItem(String id, @NotNull ContactKind kind, @NotBlank @Size(max = 100) String name,
            @Size(max = 50) @Pattern(regexp = "[0-9+()/ .-]*", message = "Invalid phone number") String phone, @Size(max = 300) String note) {
    }

    public record ContactsRequest(@NotNull @Size(max = 200) List<@Valid @NotNull ContactItem> contacts) {
    }

    public record RopePositionItem(String id, @NotBlank @Size(max = 50) String name) {
    }

    public record RopePositionsRequest(@NotNull @Size(max = 20) List<@Valid @NotNull RopePositionItem> positions) {
    }

    public record DirectionRopes(@NotBlank String directionId, @NotNull List<@Valid @NotNull RopeAssignment> ropes) {
    }

    /**
     * Where the ropes lie: {@code fixed}, and with {@code followDirection} which rope gives a position its name, {@code directions} per
     * direction while they do; both are kept, the switch decides which one counts.
     */
    public record RopeAssignmentRequest(boolean followDirection, @NotNull List<@Valid @NotNull RopeAssignment> fixed,
            @NotNull List<@Valid @NotNull DirectionRopes> directions) {
    }

    public record DocumentTitle(@NotBlank @Size(max = 200) String title) {
    }

    /** The rope at a position, e.g. "links", and the name it goes by ("Stoffseil", may follow the direction); position null: nowhere. */
    public record RopePlace(String ropeId, String rope, String position) {
    }

    public record DocumentOrder(@NotNull List<@NotNull String> ids) {
    }
}
