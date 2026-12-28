package de.ct.manager.schedule.operations;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import de.ct.manager.schedule.maintenance.EquipmentCategory;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.AircraftManual;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.DefectRef;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

/** Request and response bodies of the operations checklists. Entities never leave the service layer. */
public final class OperationsDtos {

    private OperationsDtos() {
    }

    // --- templates

    /** Blank items are left out; approvalRequired null keeps the setting of an existing template (new ones: required). */
    public record TemplateRequest(@NotEmpty @Size(max = 200) List<@NotNull @Size(max = 500) String> items, Boolean approvalRequired) {
    }

    /** Target of a copy of a template: another aircraft/equipment or the other kind, which has no template yet. */
    public record TemplateDuplicateRequest(@NotBlank @Size(max = 36) String aircraftId, @NotNull ChecklistKind kind) {
    }

    public record TemplateResponse(String id, String aircraftId, ChecklistKind kind, List<String> items, boolean approvalRequired,
            Instant updatedAt) {
    }

    // --- checklists

    /** progress: items checked (OK or NOT_OK) of itemCount, notOkCount of them NOT_OK. */
    public record ChecklistSummary(
            String id,
            String aircraftId,
            String registration,
            String aircraftType,
            ChecklistKind kind,
            LocalDate date,
            ChecklistStatus status,
            /** Whether an operations administrator has to approve it once confirmed (see ChecklistStatus). */
            boolean approvalRequired,
            /** The initial recorder, who started the checklist. */
            Person createdBy,
            Instant createdAt,
            Person submittedBy,
            Instant submittedAt,
            /** The flight instructor it was assigned to when it was confirmed, null without. */
            Person instructor,
            Person approvedBy,
            Instant approvedAt,
            long itemCount,
            long checkedCount,
            long notOkCount) {
    }

    public record ItemResponse(String id, int position, String text, ChecklistItemResult result, String comment, Person checkedBy,
            Instant checkedAt, DefectRef defect) {
    }

    /**
     * The flags tell the UI what the caller may do, so it does not duplicate the rules. {@code dayInstructor}: the flight
     * instructor of the flight operations of the day, whom it is assigned to unless another one of {@code instructors} is
     * chosen; both only while it is filled in and needs approval (null, empty).
     */
    public record ChecklistDetail(
            ChecklistSummary checklist,
            List<ItemResponse> items,
            boolean editable,
            boolean submittable,
            boolean approvable,
            boolean reopenable,
            Person dayInstructor,
            List<Person> instructors) {
    }

    /** The flight instructor who shall approve; null: the one of the day, without one everybody who approves is notified. */
    public record SubmitRequest(@Size(max = 36) String instructorId) {
    }

    /** result null unchecks the item. */
    public record ItemRequest(ChecklistItemResult result, @Size(max = 1000) String comment) {
    }

    /**
     * What the fixed link (QR code) of an aircraft and kind opens: the checklist of today, or (checklist null, nobody
     * filled in an item yet) the template items it will start with, templateItems null if the aircraft has no such
     * checklist; approvalRequired is the one of the template (false without one).
     */
    public record TodayResponse(
            String aircraftId,
            String registration,
            String aircraftType,
            ChecklistKind kind,
            LocalDate date,
            List<String> templateItems,
            boolean approvalRequired,
            ChecklistDetail checklist) {
    }

    /** An aircraft with its checklist templates and the checklists of today, for the overview page. */
    public record AircraftChecklists(
            String aircraftId,
            String registration,
            String aircraftType,
            EquipmentCategory category,
            TemplateResponse startTemplate,
            TemplateResponse endTemplate,
            ChecklistSummary todayStart,
            ChecklistSummary todayEnd,
            /** Id of the photo of the aircraft (GET /maintenance/aircraft/{id}/photo), null without. */
            String photoId,
            /** The manual of the aircraft, null without. */
            AircraftManual manual) {
    }

    public record OverviewResponse(LocalDate today, List<AircraftChecklists> aircraft) {
    }
}
