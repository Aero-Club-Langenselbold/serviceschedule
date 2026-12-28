package de.ct.manager.schedule.maintenance;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** Request and response bodies of the maintenance API. Entities never leave the service layer. */
public final class MaintenanceDtos {

    private MaintenanceDtos() {
    }

    /** A user as shown in the UI: participant name if known, otherwise the username. */
    public record Person(String id, String name) {
    }

    // --- aircraft

    public record AircraftRequest(
            @NotNull EquipmentCategory category,
            @NotBlank @Size(max = 100) String type,
            @NotBlank @Size(max = 20) String registration) {
    }

    public record AircraftResponse(
            String id,
            EquipmentCategory category,
            String type,
            String registration,
            /** The current workshop period or else the next one with its progress, null if none is planned. */
            WorkshopSlotResponse workshop,
            /** Tasks on the board without workshop period. */
            long unscheduledTaskCount,
            long openDefectCount,
            /** Id of the photo (changes with every upload, GET /maintenance/aircraft/{id}/photo), null without. */
            String photoId,
            /** The manual, null without. */
            AircraftManual manual,
            /** The schema defects are marked on, null without (only aircraft of the category AIRCRAFT have one). */
            AircraftSchema schema) {
    }

    /** The schema of an aircraft ({@link MaintenanceAircraftSchema}): what the UI draws its schematic drawing from. */
    public record AircraftSchema(
            @NotNull MaintenanceAircraftSchema.Engine engine,
            @NotNull MaintenanceAircraftSchema.Tail tail,
            @NotNull MaintenanceAircraftSchema.WingPosition wingPosition,
            @NotNull MaintenanceAircraftSchema.WingSpan wingSpan,
            @NotNull MaintenanceAircraftSchema.Seats seats,
            @NotNull MaintenanceAircraftSchema.LandingGear landingGear,
            boolean winglets,
            boolean flaps,
            boolean airbrakes,
            boolean wingStruts) {

        public static AircraftSchema of(MaintenanceAircraftSchema schema) {
            return schema == null ? null : new AircraftSchema(schema.getEngine(), schema.getTail(), schema.getWingPosition(), schema.getWingSpan(),
                    schema.getSeats(), schema.getLandingGear(), schema.isWinglets(), schema.isFlaps(), schema.isAirbrakes(), schema.isWingStruts());
        }
    }

    /** The manual of an aircraft: an uploaded PDF (fileName, sizeBytes; GET /maintenance/aircraft/{id}/manual) or a link (url). */
    public record AircraftManual(String fileName, Long sizeBytes, String url) {
    }

    public record ManualLinkRequest(@NotBlank @Size(max = 2000) String url) {
    }

    /** A type in use and the category of its aircraft/equipment, suggestions for templates and spare parts. */
    public record AircraftTypeResponse(EquipmentCategory category, String type) {
    }

    // --- workshop schedule

    public record WorkshopSlotRequest(
            @NotBlank @Size(max = 36) String aircraftId,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            @Size(max = 255) String note) {
    }

    /** A workshop visit with the progress of its board. */
    public record WorkshopSlotResponse(
            String id,
            String aircraftId,
            LocalDate startDate,
            LocalDate endDate,
            String note,
            long taskCount,
            long doneCount,
            long signedCount,
            /** Checklist steps of the tasks of the visit (a task without checklist is one step). */
            long stepCount,
            long stepDoneCount) {
    }

    /** Creates a task from each of the chosen templates on the board of the workshop visit (null = without period). */
    public record TemplateImportRequest(
            @Size(max = 36) String workshopId,
            @NotEmpty List<@NotBlank @Size(max = 36) String> templateIds) {
    }

    public record ImportResponse(int created) {
    }

    // --- documents

    /** Link to a document with an optional name; "www.example.com/manual.pdf" gets https://. */
    public record DocumentRequest(@Size(max = 100) String title, @NotBlank @Size(max = 2000) String url) {
    }

    public record DocumentResponse(String title, String url) {
    }

    // --- templates

    public record TemplateRequest(
            @NotBlank @Size(max = 255) String title,
            @Size(max = 5000) String description,
            @Valid List<@NotNull DocumentRequest> documents,
            @NotNull SkillLevel level,
            @Positive @Max(10000) Integer durationMinutes,
            /** The template applies to aircraft/equipment of this category, … */
            @NotNull EquipmentCategory category,
            /** … and of these types of it, empty = every type. */
            Set<@NotBlank @Size(max = 100) String> aircraftTypes,
            List<@NotBlank @Size(max = 500) String> checklist,
            /** Optional category of the tasks created from it, null = none. */
            @Size(max = 36) String taskCategoryId,
            /** Templates whose tasks have to be done first; null keeps them (a new template has none). */
            @Size(max = 100) Set<@NotBlank @Size(max = 36) String> prerequisiteIds) {
    }

    public record TemplateRef(String id, String title) {
    }

    public record TemplateResponse(
            String id,
            String title,
            String description,
            List<DocumentResponse> documents,
            SkillLevel level,
            Integer durationMinutes,
            EquipmentCategory category,
            List<String> aircraftTypes,
            List<String> checklist,
            TaskCategoryRef taskCategory,
            List<TemplateRef> prerequisites) {
    }

    // --- task categories

    public record TaskCategoryRef(String id, String name, TaskCategoryColor color) {
    }

    public record TaskCategoryRequest(@NotBlank @Size(max = 100) String name, TaskCategoryColor color) {
    }

    /** Every category exactly once, in the new order. */
    public record TaskCategoryOrderRequest(@NotNull List<@NotBlank @Size(max = 36) String> ids) {
    }

    /** taskCount/templateCount: how many tasks and templates name it, they lose it when it is deleted. */
    public record TaskCategoryResponse(String id, String name, TaskCategoryColor color, int position, long taskCount, long templateCount) {
    }

    // --- tasks

    public record TaskRequest(
            @NotBlank @Size(max = 255) String title,
            @Size(max = 5000) String description,
            @Valid List<@NotNull DocumentRequest> documents,
            @NotNull SkillLevel level,
            @Positive @Max(10000) Integer durationMinutes,
            LocalDate deadline,
            String defectId,
            /** Workshop visit of the same aircraft, null for the board without period. */
            @Size(max = 36) String workshopId,
            List<@NotBlank @Size(max = 500) String> checklist,
            /** Optional category, null = none. */
            @Size(max = 36) String taskCategoryId,
            /** Tasks of the same aircraft that have to be done first; null keeps them (a new task has none). */
            @Size(max = 100) Set<@NotBlank @Size(max = 36) String> prerequisiteIds) {
    }

    public record DefectRef(String id, String title, DefectStatus status) {
    }

    /** Card on the kanban board; without aircraft, level, visit, defect and sign-off on the board of an event. */
    public record TaskSummary(
            String id,
            String aircraftId,
            String workshopId,
            String templateId,
            String title,
            String description,
            SkillLevel level,
            TaskStatus status,
            Integer durationMinutes,
            LocalDate deadline,
            boolean fromTemplate,
            DefectRef defect,
            long checklistTotal,
            long checklistDone,
            long noteCount,
            Person doneBy,
            Instant doneAt,
            Person signedBy,
            Instant signedAt,
            TaskCategoryRef taskCategory,
            /** What has to be done first; the task is blocked while one of them is not DONE. */
            List<TaskRef> prerequisites,
            /** Who takes care of a task of an event, empty for the ones of an aircraft. */
            List<Person> assignees) {
    }

    public record ChecklistItemResponse(String id, String text, boolean done, Person doneBy, Instant doneAt) {
    }

    public record NoteResponse(String id, String content, Person author, Instant createdAt, boolean deletable) {
    }

    public record HistoryResponse(String id, TaskHistoryAction action, Person actor, Instant createdAt) {
    }

    public record TaskDetail(
            String id,
            String aircraftId,
            String aircraftLabel,
            /** Category and type of the aircraft, spare parts of the inventory fit them. */
            String aircraftType,
            EquipmentCategory aircraftCategory,
            String workshopId,
            String title,
            String description,
            /** Documents of the template as they are now, changed there only. */
            List<DocumentResponse> templateDocuments,
            /** Documents of the task itself. */
            List<DocumentResponse> documents,
            SkillLevel level,
            TaskStatus status,
            Integer durationMinutes,
            LocalDate deadline,
            boolean fromTemplate,
            DefectRef defect,
            Person doneBy,
            Instant doneAt,
            Person signedBy,
            Instant signedAt,
            List<ChecklistItemResponse> checklist,
            List<NoteResponse> notes,
            List<MaterialUsageResponse> materials,
            List<HistoryResponse> history,
            TaskCategoryRef taskCategory,
            List<TaskRef> prerequisites,
            List<Person> assignees) {
    }

    public record ChecklistToggleRequest(boolean done) {
    }

    public record TaskStatusRequest(@NotNull TaskStatus status) {
    }

    public record NoteRequest(@NotBlank @Size(max = 5000) String content) {
    }

    // --- defects (defect book)

    /** assigneeIds: null keeps the assignees; only maintenance administrators change them. */
    public record DefectRequest(
            @NotBlank @Size(max = 255) String title,
            @Size(max = 5000) String description,
            @NotNull DefectPriority priority,
            Set<@NotBlank @Size(max = 36) String> assigneeIds,
            /** Optional, null = none (also when editing: the request replaces it like the other fields). */
            @Size(max = 36) String classificationId,
            /**
             * Where the defect is on the schema of the aircraft, null = nowhere; only when reporting it. Editing a defect leaves the
             * location as it is: every member changes it with PUT/DELETE /maintenance/defects/{id}/location.
             */
            @Valid DefectLocation location) {

        public DefectRequest(String title, String description, DefectPriority priority, Set<String> assigneeIds) {
            this(title, description, priority, assigneeIds, null, null);
        }

        public DefectRequest(String title, String description, DefectPriority priority, Set<String> assigneeIds, String classificationId) {
            this(title, description, priority, assigneeIds, classificationId, null);
        }
    }

    /** A classification of defects; defectCount: the defects that have it (a deleted one leaves them without). */
    public record DefectClassificationResponse(String id, String name, DefectPriority priority, long defectCount) {
    }

    /** One classification of the list sent by the settings; without id it is new. */
    public record DefectClassificationInput(@Size(max = 36) String id, @NotBlank @Size(max = 100) String name, @NotNull DefectPriority priority) {
    }

    public record DefectClassificationsRequest(@NotNull @Size(max = 100) List<@Valid @NotNull DefectClassificationInput> classifications) {
    }

    public record ClassificationRef(String id, String name) {
    }

    /** comment: optional reason, required for REJECTED. */
    public record DefectStatusRequest(@NotNull DefectStatus status, @Size(max = 5000) String comment) {
    }

    public record DefectCommentRequest(@NotBlank @Size(max = 5000) String content) {
    }

    public record TaskRef(String id, String title, TaskStatus status) {
    }

    public record DefectResponse(
            String id,
            String aircraftId,
            /** Registration and type of the aircraft or equipment, for lists across all of them. */
            String aircraftLabel,
            /** Category and type of the aircraft, spare parts of the inventory fit them. */
            String aircraftType,
            EquipmentCategory aircraftCategory,
            String title,
            String description,
            DefectPriority priority,
            /** null without classification */
            ClassificationRef classification,
            /** Where it is on the schema of the aircraft, null without. */
            DefectLocation location,
            DefectStatus status,
            Person reportedBy,
            Instant reportedAt,
            /** Who closed the defect (DONE or REJECTED). */
            Person doneBy,
            Instant doneAt,
            Person signedBy,
            Instant signedAt,
            List<Person> assignees,
            boolean assignedToMe,
            long commentCount,
            TaskRef task,
            /** Title, description and priority may be changed by the caller. */
            boolean editable,
            boolean deletable,
            /** The caller may set, change or remove the location (every member until the defect is signed off). */
            boolean locatable) {
    }

    public record DefectEventResponse(String id, DefectEventAction action, String content, Person actor, Person subject, Instant createdAt,
            boolean deletable) {
    }

    /** schema: the one of the aircraft the location is marked on, null without. */
    public record DefectDetail(DefectResponse defect, List<DefectEventResponse> events, List<MaterialUsageResponse> materials, List<DefectPhotoResponse> photos,
            AircraftSchema schema) {
    }

    /** A photo of a defect (GET /maintenance/defects/photos/{id}); deletable: the uploader and maintenance administrators until sign-off. */
    public record DefectPhotoResponse(String id, String filename, String contentType, long size, Person uploadedBy, Instant uploadedAt, boolean deletable) {
    }

    // --- material of tasks and defects

    /** quantity: required for items counted as COUNT (booked out of the stock), ignored for LEVEL. */
    public record MaterialUsageRequest(@NotBlank @Size(max = 36) String itemId, @Positive @Max(1_000_000) Integer quantity) {
    }

    public record MaterialQuantityRequest(@NotNull @Positive @Max(1_000_000) Integer quantity) {
    }

    /** counting null: the item was deleted. editable: the caller may change the quantity or remove the line. */
    public record MaterialUsageResponse(String id, String itemId, String name, String unit, InventoryCounting counting, Integer quantity,
            Person usedBy, Instant usedAt, boolean editable) {
    }

    /**
     * Duplicating an inventory item or a task: name (title) of the copy, null or blank keeps the one of the original.
     * The client sends it, so the suffix ("(Kopie)") follows the language of the UI.
     */
    public record DuplicateRequest(@Size(max = 255) String name) {

        public String nameOr(String original) {
            return name == null || name.isBlank() ? original : name.strip();
        }
    }

    // --- inventory

    public record InventoryItemRequest(
            @NotBlank @Size(max = 255) String name,
            @NotNull InventoryKind kind,
            /**
             * Storage locations in order, names unique ignoring case; null or empty = the stock has no location. For
             * items counted in units their quantities add up to the stock ({@code quantity} is then ignored), fill
             * levels only name them.
             */
            @Size(max = 50) List<@Valid @NotNull InventoryStockRequest> stocks,
            @NotNull InventoryCounting counting,
            @PositiveOrZero @Max(1_000_000) Integer quantity,
            @PositiveOrZero @Max(1_000_000) Integer minQuantity,
            @Size(max = 30) String unit,
            @Size(max = 5000) String comment,
            /** Required for spare parts, ignored for consumables. */
            EquipmentCategory category,
            Set<@NotBlank @Size(max = 100) String> aircraftTypes,
            /**
             * Compound material: the items this one works with; the link counts for both items, so it is set in one of
             * them. null keeps the links as they are (a new item has none).
             */
            @Size(max = 200) Set<@NotBlank @Size(max = 36) String> compatibleItemIds,
            // master data ("Artikelstamm"); the website gets https:// when it lacks a scheme
            @Size(max = 255) String supplier,
            @Size(max = 50) @Pattern(regexp = "[0-9+()/ .-]*", message = "Invalid phone number") String supplierPhone,
            @Size(max = 480) String supplierWebsite,
            @Size(max = 100) String articleNumber,
            @DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal price) {
    }

    /** One storage location of an item; the quantity counts only for items counted in units (null = 0). */
    public record InventoryStockRequest(@NotBlank @Size(max = 255) String location, @PositiveOrZero @Max(1_000_000) Integer quantity) {
    }

    public record InventoryStockResponse(String location, int quantity) {
    }

    /**
     * A goods receipt: the amount received (units) or the level after the receipt (fill levels). location: where it
     * is put, for items with locations (null = the first one); fill levels ignore it.
     */
    public record InventoryReceiptRequest(@NotNull @Positive @Max(1_000_000) Integer quantity, @Size(max = 255) String location) {
    }

    public record InventoryItemResponse(
            String id,
            String name,
            InventoryKind kind,
            /** Storage locations in order; for items counted in units their quantities add up to {@code quantity}. */
            List<InventoryStockResponse> stocks,
            InventoryCounting counting,
            int quantity,
            Integer minQuantity,
            String unit,
            String comment,
            EquipmentCategory category,
            List<String> aircraftTypes,
            InventoryStockStatus status,
            /** Compound material: the items this one works with, wherever the link was set. */
            List<String> compatibleItemIds,
            String supplier,
            String supplierPhone,
            String supplierWebsite,
            String articleNumber,
            BigDecimal price,
            /** Changes with every new photo (the UI adds it to the address, so the browser loads a replaced one anew); null without photo. */
            String photoId) {
    }

    /** quantity: the stock after the action; change: what the action changed (negative = taken out), null on creation. */
    public record InventoryHistoryResponse(String id, InventoryHistoryAction action, Integer quantity, Integer change, Person actor, Instant createdAt) {
    }

    /** One counted item of a stocktaking: the stock really found. */
    /**
     * One count of a stocktaking: the stock really found. Items counted in units with locations are counted per
     * location (location required, every location of the item once at most); others without location.
     */
    public record StocktakingCount(@NotBlank @Size(max = 36) String itemId, @Size(max = 255) String location,
            @NotNull @PositiveOrZero @Max(1_000_000) Integer quantity) {
    }

    /** The items counted in a stocktaking; items not listed stay as they are. */
    public record StocktakingRequest(@NotEmpty List<@Valid @NotNull StocktakingCount> counts) {
    }

    /** counted: items in the request, corrected: of those, the ones whose stock (in any location) was different. */
    public record StocktakingResponse(int counted, int corrected, List<InventoryItemResponse> items) {
    }
}
