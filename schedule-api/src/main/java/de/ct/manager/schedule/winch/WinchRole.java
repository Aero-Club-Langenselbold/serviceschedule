package de.ct.manager.schedule.winch;

/** Roles of a member in the winch training; granted and revoked by operations and member administrators. */
public enum WinchRole {
    /** Windenausbilder: needs the service of the winch drivers (settings of the winch book); enters the students at their side in the winch book. */
    WINCH_INSTRUCTOR,
    /** Windenschüler: their launches are recorded by the instructors; revoking the role deletes them. */
    WINCH_STUDENT
}
