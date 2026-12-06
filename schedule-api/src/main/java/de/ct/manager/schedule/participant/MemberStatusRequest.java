package de.ct.manager.schedule.participant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A member status to keep in the settings (see {@link MemberStatus}). */
public record MemberStatusRequest(@NotBlank @Size(max = MemberStatus.NAME_LENGTH) String name, boolean addToSchedule, boolean defaultAvailable) {
}
