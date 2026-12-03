package de.ct.manager.schedule.participant;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The participants of an import result to take over at once. */
public record ImportAcceptRequest(@NotNull @Size(max = 2000) List<@Valid @NotNull ImportedParticipant> participants) {
}
