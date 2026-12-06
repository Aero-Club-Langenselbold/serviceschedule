package de.ct.manager.schedule.participant;

/**
 * A member status: {@code configured} = maintained in the settings ({@code id} set), otherwise only a status members
 * have ({@code id} {@code null}, adds nothing, "I cannot"). {@code members} = number of members having it.
 */
public record MemberStatusResponse(String id, String name, boolean addToSchedule, boolean defaultAvailable, boolean configured, long members) {
}
