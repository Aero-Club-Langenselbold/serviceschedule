package de.ct.manager.schedule.participant;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Every configured member status, in the order to show them. */
public record MemberStatusSettingsRequest(@NotNull @Size(max = 100) List<@Valid @NotNull MemberStatusRequest> statuses) {
}
