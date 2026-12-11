package de.ct.manager.schedule.user;

import java.util.Arrays;
import java.util.List;

public enum UserRole {
    ROLE_USER, ROLE_ADMIN,
    /**
     * Platform wide role of an account (bug list, later clubs and modules). It is not above {@link #ROLE_ADMIN} in the
     * role hierarchy and never assigned on the users page: super administrators grant it to each other through
     * {@code /platform/super-admins}, the first one comes from the migration or {@code app.bootstrapSuperAdmin}.
     */
    ROLE_SUPER_ADMIN;

    /**
     * Roles administrators assign on the users page; ROLE_USER is the base role every member gets at registration.
     * There are no further roles: what a member may administer is granted with {@link UserPermission}s.
     */
    public static List<UserRole> assignable() {
        return Arrays.stream(values()).filter(role -> role == ROLE_ADMIN).toList();
    }
}
