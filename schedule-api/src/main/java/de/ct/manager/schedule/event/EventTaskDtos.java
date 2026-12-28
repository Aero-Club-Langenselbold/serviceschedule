package de.ct.manager.schedule.event;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import de.ct.manager.schedule.event.EventDtos.EventTypeRef;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.DocumentRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.DocumentResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskCategoryRef;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TemplateRef;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Requests for the board of an activity and its templates; the tasks are answered like the ones of the maintenance. */
public final class EventTaskDtos {

    private EventTaskDtos() {
    }

    /** {@code prerequisiteIds}: tasks of the same activity; {@code assigneeIds}: its organizers. {@code null} keeps either of them. */
    public record EventTaskRequest(@NotBlank @Size(max = 255) String title, @Size(max = 5000) String description, @Valid List<@NotNull DocumentRequest> documents,
            @Positive @Max(10000) Integer durationMinutes, LocalDate deadline, List<@NotBlank @Size(max = 500) String> checklist, @Size(max = 36) String taskCategoryId,
            @Size(max = 100) Set<@NotBlank @Size(max = 36) String> prerequisiteIds, @Size(max = 100) Set<@NotBlank @Size(max = 36) String> assigneeIds) {
    }

    public record EventTemplateImportRequest(@NotEmpty @Size(max = 500) List<@NotBlank @Size(max = 36) String> templateIds) {
    }

    /** {@code typeIds}: the types of activities it is for, none = every one. {@code prerequisiteIds}: other templates of activities, {@code null} keeps them. */
    public record EventTemplateRequest(@NotBlank @Size(max = 255) String title, @Size(max = 5000) String description, @Valid List<@NotNull DocumentRequest> documents,
            @Positive @Max(10000) Integer durationMinutes, @Size(max = 100) Set<@NotBlank @Size(max = 36) String> typeIds, List<@NotBlank @Size(max = 500) String> checklist,
            @Size(max = 36) String taskCategoryId, @Size(max = 100) Set<@NotBlank @Size(max = 36) String> prerequisiteIds) {
    }

    public record EventTemplateResponse(String id, String title, String description, List<DocumentResponse> documents, Integer durationMinutes, List<EventTypeRef> types,
            List<String> checklist, TaskCategoryRef taskCategory, List<TemplateRef> prerequisites) {
    }
}
