package de.ct.manager.schedule.operations;

import java.util.List;
import java.util.Set;

import jakarta.validation.constraints.NotNull;

public final class OperationsSettingsDtos {

    private OperationsSettingsDtos() {
    }

    /** A service as it is offered for a role. */
    public record ServiceRef(String id, String name) {
    }

    /** The services that give each role, and every service of the club to choose from. */
    public record RoleSettings(List<ServiceRef> flightDirectorServices, List<ServiceRef> flightInstructorServices, List<ServiceRef> services) {
    }

    /** Replaces the services of both roles; unknown ids {@code 400}. */
    public record RolesRequest(@NotNull Set<String> flightDirectorServiceIds, @NotNull Set<String> flightInstructorServiceIds) {
    }

    /** What the signed in user may do in the operations, for the menus of the UI. */
    public record OperationsAccess(boolean flightOperations, boolean checklistApproval, boolean settings) {
    }
}
