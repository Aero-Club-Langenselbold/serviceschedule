package de.ct.manager.schedule.participant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Sets the range of services per plan for every member with the service: {@code minAssignments}–{@code maxAssignments}
 * ({@code null} = no limit, 0/0 = only on request).
 */
public record ServiceRangeRequest(@NotBlank String serviceId, @NotNull Integer minAssignments, Integer maxAssignments) {
}
