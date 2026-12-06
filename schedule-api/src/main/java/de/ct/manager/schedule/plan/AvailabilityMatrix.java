package de.ct.manager.schedule.plan;

import java.util.Date;
import java.util.List;

import de.ct.manager.schedule.participant.DefaultAvailability;

/**
 * The availability matrix of a plan ({@code GET /plan/availabilities/{planId}}): the dates of the plan, the members on
 * the plans and their saved answers, only with ids, so large plans stay small.
 */
public record AvailabilityMatrix(List<Date> dates, List<Member> participants, List<Answer> availabilities) {

    /** A member with at least one service and their default answer for dates they did not answer. */
    public record Member(String id, String firstname, String lastname, List<String> serviceIds, DefaultAvailability defaultAvailability) {}

    /** A saved answer: available on {@code date}, wishing for {@code requestedServiceId} if set. */
    public record Answer(String participantId, Date date, String requestedServiceId) {}
}
