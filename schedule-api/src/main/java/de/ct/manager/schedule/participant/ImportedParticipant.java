package de.ct.manager.schedule.participant;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * A participant of an import result (CSV or Vereinsflieger) to take over: matched by e-mail, created if new, else its
 * name, date of birth, phone numbers, entry date and member status (if known) and services are updated. Services are given by id.
 */
public record ImportedParticipant(
        @NotBlank @Size(max = 50) String firstname,
        @NotBlank @Size(max = 50) String lastname,
        @NotBlank @Size(max = 150) String email,
        @NotNull LocalDate dateOfBirth,
        @Size(max = Participant.PHONE_LENGTH) String mobileNumber,
        @Size(max = Participant.PHONE_LENGTH) String phoneNumber,
        LocalDate memberSince,
        @Size(max = MemberStatus.NAME_LENGTH) String memberStatus,
        List<String> serviceIds) {
}
