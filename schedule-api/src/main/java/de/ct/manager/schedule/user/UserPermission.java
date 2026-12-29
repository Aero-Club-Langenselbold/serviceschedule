package de.ct.manager.schedule.user;

import java.util.Set;

import de.ct.manager.schedule.tenant.ClubModule;

/**
 * Rights an administrator can grant to or revoke from a user at runtime, unlike roles which are
 * only assigned in the database. WebSecurityConfig#roleHierarchy defines what each right unlocks.
 * <p>
 * A right can only be granted while the club uses one of the modules it administers; it is revoked once the last one is
 * switched off ({@code ModuleService}).
 */
public enum UserPermission {
    PERMISSION_SCHEDULE_MANAGE(ClubModule.SCHEDULE),
    PERMISSION_ALARM_MANAGE(ClubModule.ALARM),
    PERMISSION_MAINTENANCE_MANAGE(ClubModule.MAINTENANCE, ClubModule.DEFECTS, ClubModule.INVENTORY, ClubModule.CHECKLISTS, ClubModule.WINCH),
    /** "Betriebsadmin": manages the start/end of operations checklists, approves completed ones and reads the archive. */
    PERMISSION_OPERATIONS_MANAGE(ClubModule.CHECKLISTS, ClubModule.WINCH),
    /** "Mitglieder-Admin": the member list, adding and importing members (schedule administrators may do the same). No module, every club has members. */
    PERMISSION_MEMBER_MANAGE,
    /** "Veranstaltungs-Admin": manages every event of the club with its attendance and votes. */
    PERMISSION_EVENT_MANAGE(ClubModule.EVENTS),
    /** "Flugvorbereitungsadmin": the interfaces the flight preparation gets its maps and data from. */
    PERMISSION_FLIGHT_PREPARATION_MANAGE(ClubModule.FLIGHT_PREPARATION);

    private final Set<ClubModule> modules;

    UserPermission(ClubModule... modules) {
        this.modules = Set.of(modules);
    }

    /** Whether a club with these modules has anything to administer with the right. */
    public boolean isGrantable(Set<ClubModule> active) {
        return modules.isEmpty() || modules.stream().anyMatch(active::contains);
    }
}
