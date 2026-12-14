package de.ct.manager.schedule.participant;

/** How many participants taking over an import created and updated, and how many users it created for them. */
public record ImportAcceptResult(int created, int updated, int usersCreated) {
}
