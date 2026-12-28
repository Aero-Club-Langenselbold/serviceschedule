package de.ct.manager.schedule.winch;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** Request and response bodies of the winch book. Entities never leave the service layer. */
public final class WinchDtos {

    private WinchDtos() {
    }

    /** allowed: the caller is a winch driver or a winch book administrator (see WinchBookAccess); the others: the roles the caller has as a member. */
    public record AccessResponse(boolean allowed, boolean driver, boolean instructor, boolean student) {
    }

    // --- settings

    /**
     * used: referenced by recorded entries, so removing it only deactivates it. launchTotal: only ropes, the launches
     * counted in total (null for incident types). questions and materials (the items that may be used to fix it, empty =
     * every item): only incident types (null for ropes). ropePosition: only ropes, the position the counter belongs to
     * while the names of the ropes follow the operating direction, else null.
     */
    public record OptionResponse(String id, String name, int position, boolean active, boolean used, Long launchTotal,
            List<QuestionResponse> questions, List<ItemRef> materials, String ropePosition) {
    }

    /** An item of the inventory. */
    public record ItemRef(String id, String name) {
    }

    /** The items that may be used to fix an incident of a type; empty = every item. Replaces the former ones. */
    public record TypeMaterialsRequest(@NotNull @Size(max = 200) List<@NotBlank @Size(max = 36) String> itemIds) {
    }

    /** options: the choices of CHOICE questions, empty for the other answer types. */
    public record QuestionResponse(String id, String question, WinchAnswerType answerType, List<String> options, boolean required) {
    }

    /** id of an existing question to keep it (its answers stay linked), null for a new one. */
    public record QuestionRequest(@Size(max = 36) String id, @NotBlank @Size(max = 300) String question, @NotNull WinchAnswerType answerType,
            @Size(max = 20) List<@Size(max = 100) String> options, boolean required) {
    }

    /** All questions of an incident type in their order; replaces the former ones. */
    public record QuestionsRequest(@NotNull @Size(max = 20) List<@Valid @NotNull QuestionRequest> questions) {
    }

    /**
     * defectAircraft: the equipment of the defect book that is the winch, null if none was chosen. winchDriverService:
     * the service winch instructors need, null if none was chosen; services: every service to choose from.
     * logbookTexts: the templates of the logbook texts with their placeholders.
     */
    public record SettingsResponse(List<OptionResponse> ropes, List<OptionResponse> incidentTypes, AircraftRef defectAircraft,
            ServiceRef winchDriverService, List<ServiceRef> services, List<LogbookTextResponse> logbookTexts) {
    }

    /** A service of the service schedules. */
    public record ServiceRef(String id, String name) {
    }

    /** serviceId null: no service chosen, nobody is an effective winch instructor. */
    public record WinchDriverServiceRequest(String serviceId) {
    }

    /**
     * A template of the logbook texts: required placeholders must appear as {name}, optional ones may; numbers allow
     * the plural form {name|one|many}.
     */
    public record LogbookTextResponse(WinchLogbookText key, String template, List<String> required, List<String> optional, List<String> numbers) {
    }

    /** Every template at once, by key. */
    public record LogbookTextsRequest(@NotNull Map<WinchLogbookText, String> texts) {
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

    /** Retires a rope and puts a new one with the same name in its place; comment: why, optional. */
    public record RetireRopeRequest(@Size(max = 500) String comment) {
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

    /** answers: to the questions of the type (required ones must be answered); materials: taken from the inventory. */
    public record IncidentRequest(@NotBlank String ropeId, @NotBlank String typeId, @Size(max = 1000) String comment,
            @Size(max = 20) List<@Valid @NotNull AnswerRequest> answers, @Size(max = 20) List<@Valid @NotNull MaterialRequest> materials) {
    }

    /** answer: YES/NO for yes-no questions, otherwise the text, the number or one of the options; blank = not answered. */
    public record AnswerRequest(@NotBlank @Size(max = 36) String questionId, @Size(max = 1000) String answer) {
    }

    /** quantity: required for items counted as COUNT (booked out of the stock), ignored for LEVEL. */
    public record MaterialRequest(@NotBlank @Size(max = 36) String itemId, @Positive @Max(1_000_000) Integer quantity) {
    }

    public record AnswerResponse(String question, WinchAnswerType answerType, String answer) {
    }

    /**
     * itemId null: the item was deleted meanwhile. incompatible: compound material that did not work with another line of
     * the incident when it was recorded.
     */
    public record MaterialResponse(String id, String itemId, String name, String unit, Integer quantity, boolean incompatible) {
    }

    /** ropePosition: where the rope lay when it was recorded ("links"), null without positions. */
    public record IncidentResponse(String id, OptionRef type, Person driver, Instant createdAt, String comment, List<AnswerResponse> answers,
            List<MaterialResponse> materials, boolean deletable, String ropePosition) {
    }

    /** A kind of incident that can be recorded today, with its questions and the items that may be used (empty = every item). */
    public record IncidentTypeRef(String id, String name, List<QuestionResponse> questions, List<String> materialItemIds) {
    }

    public record PhotoResponse(String id, String filename, String contentType, long size, Person uploadedBy, Instant uploadedAt, boolean deletable) {
    }

    /**
     * launches: of the rope on that day; launchTotal: of the rope in total (as in the settings), as of now;
     * launchesUpdatedBy/At: who changed the count of that day last; retiredOn: the day the rope was retired ("ausgebucht",
     * its launches and incidents are closed), null while in use; position: where the rope lies ("links", see the
     * operations settings), null without. While the names follow the direction, the name of the rope is the one of the
     * direction of the day and the position is there on every day, else only today.
     */
    public record RopeEntries(OptionRef rope, RemarkResponse remark, List<IncidentResponse> incidents, List<PhotoResponse> photos,
            int launches, long launchTotal, Person launchesUpdatedBy, Instant launchesUpdatedAt, LocalDate retiredOn, String position) {
    }

    /** directionId: an operating direction of the settings; null takes the own direction back, the flight director's counts again. */
    public record WinchDirectionRequest(@Size(max = 36) String directionId) {
    }

    /** An operating direction to choose from. */
    public record DirectionRef(String id, String name) {
    }

    /**
     * The operating direction of the winch driver ({@code name} null: none set) and the one of the flight director; for the
     * names of the ropes the one of the winch driver counts, without it the one of the flight director. flightDirector
     * and options (what can be chosen) only today.
     */
    public record DirectionResponse(String id, String name, Person setBy, Instant setAt, String flightDirector, List<DirectionRef> options) {
    }

    /**
     * The page of a day. exists is false for today until the first entry. editable: incidents, photos and launches can be
     * added (only today); remarksEditable: the remarks and the launch counts can be changed (today everybody, earlier days
     * winch book administrators). winch: the equipment the winch book is linked to (its logbook holds the days, spare
     * parts must fit it), null without link; logbookEntryId: the entry of the day in that logbook; training: the winch
     * students at the side of instructors.
     */
    public record DayDetail(
            LocalDate date,
            boolean today,
            boolean exists,
            RemarkResponse remark,
            List<Person> drivers,
            List<RopeEntries> ropes,
            List<IncidentTypeRef> incidentTypes,
            boolean editable,
            boolean remarksEditable,
            AircraftRef winch,
            String logbookEntryId,
            WinchTrainingDtos.TrainingSection training,
            DirectionResponse direction) {
    }
}
