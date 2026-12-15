package de.ct.manager.schedule.plan;

import java.time.LocalDate;
import java.util.List;

import de.ct.manager.schedule.participant.DefaultAvailability;

/**
 * The availability matrix of a plan ({@code GET /plan/availabilities/{planId}}): the dates of the plan, the members on
 * the plans and their saved answers, only with ids, so large plans stay small. {@code closed}: the answers can no longer be changed.
 */
public record AvailabilityMatrix(boolean closed, List<LocalDate> dates, List<Member> participants, List<Answer> availabilities) {

    /** A member with at least one service and their default answer for dates they did not answer. */
    public record Member(String id, String firstname, String lastname, List<String> serviceIds, DefaultAvailability defaultAvailability) {}

    /** A saved answer: available on {@code date}, wishing for {@code requestedServiceId} if set. */
    public record Answer(String participantId, LocalDate date, String requestedServiceId) {}
}
