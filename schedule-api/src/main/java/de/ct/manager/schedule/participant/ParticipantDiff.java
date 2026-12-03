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
    /** Members of the source that cannot become participants (Vereinsflieger import only). */
    private List<SkippedMember> skippedMembers = new ArrayList<>();
    /** Functions, roles and sectors of the source and the service each one is mapped to (Vereinsflieger import only). */
    private List<AttributeMapping> attributeMappings = new ArrayList<>();

    public enum SkipReason { STATUS, NO_EMAIL, NO_BIRTHDAY, LEFT, DUPLICATE_EMAIL }

    public enum AttributeKind { FUNCTION, ROLE, SECTOR }

    /** A member that was not imported, with the reason and the member status of the source. */
    public record SkippedMember(String name, String email, SkipReason reason, String status) {}

    /** A value of the source (e.g. the function "Windenfahrer"), how many members have it and the matching service, if any. */
    public record AttributeMapping(AttributeKind kind, String value, int members, String service) {}
}
