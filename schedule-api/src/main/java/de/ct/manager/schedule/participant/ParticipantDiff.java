package de.ct.manager.schedule.participant;

import java.util.ArrayList;
import java.util.List;

import lombok.Data;

/**
 * Result of a participant import (CSV or Vereinsflieger): nothing is saved, the import page lets the administrator
 * take over each new, changed or missing participant.
 */
@Data
public class ParticipantDiff {
    private List<Participant> newParticipants = new ArrayList<>();
    private List<Participant> updatedParticipants = new ArrayList<>();
    private List<Participant> unchangedParticipants = new ArrayList<>();
    private List<Participant> missingParticipants = new ArrayList<>();
    /** For every changed participant: the stored member and the fields the import changes. */
    private List<ParticipantChange> changes = new ArrayList<>();
    /** E-mail addresses of unchanged members who are no user yet. */
    private List<String> usersMissing = new ArrayList<>();
    /** Members of the source that cannot become participants (Vereinsflieger import only). */
    private List<SkippedMember> skippedMembers = new ArrayList<>();
    /** Functions of the source and the service each one is mapped to (Vereinsflieger import only). */
    private List<AttributeMapping> attributeMappings = new ArrayList<>();

    public enum SkipReason { NO_EMAIL, NO_BIRTHDAY, LEFT, DUPLICATE_EMAIL }

    /** A changed participant: the member as stored and the fields the import changes (see {@link Participant#changedFields}). */
    public record ParticipantChange(String email, Participant existing, List<String> fields) {}

    /** Only functions are mapped to services (not roles or sectors). */
    public enum AttributeKind { FUNCTION }

    /**
     * A member that was not imported, with the reason and the member status of the source. {@code participant} is what
     * the member would become (members skipped for their exit with e-mail and birthday), so the administrator
     * can take them over one by one; {@code null} if that is not possible.
     */
    public record SkippedMember(String name, String email, SkipReason reason, String status, Participant participant) {}

    /** A value of the source (e.g. the function "Windenfahrer"), how many members have it and the matching service, if any. */
    public record AttributeMapping(AttributeKind kind, String value, int members, String service) {}
}
