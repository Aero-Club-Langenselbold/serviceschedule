package de.ct.manager.schedule.operations;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.maintenance.MaintenanceAccess.Names;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRepository;

/**
 * Who has a role of the operations: members holding one of the services chosen for it in the operations settings
 * ({@link OperationsRoleService}), the same way the winch drivers follow from their service
 * ({@code WinchTrainingRoles#isWinchDriver}). Users are members through their e-mail address (ignoring case). The roles
 * hold in kiosk sessions too, since they come from the member, not from a right.
 * <ul>
 * <li>Flight directors ({@link OperationsRole#FLIGHT_DIRECTOR}) run the flight operations, so do operations
 * administrators ({@link #canRunFlightOperations}).</li>
 * <li>Flight instructors ({@link OperationsRole#FLIGHT_INSTRUCTOR}) approve and reopen checklists and read their archive,
 * like operations administrators ({@link #canApproveChecklists}); the templates stay with the administrators.</li>
 * </ul>
 */
@Component
public class OperationsRoles {

    private final OperationsRoleServiceRepository roleServiceRepository;
    private final ParticipantRepository participantRepository;
    private final UserRepository userRepository;
    private final MaintenanceAccess access;

    public OperationsRoles(OperationsRoleServiceRepository roleServiceRepository, ParticipantRepository participantRepository, UserRepository userRepository,
            MaintenanceAccess access) {
        this.roleServiceRepository = roleServiceRepository;
        this.participantRepository = participantRepository;
        this.userRepository = userRepository;
        this.access = access;
    }

    /** The ids of the services that give the role. */
    public Set<String> serviceIds(OperationsRole role) {
        return roleServiceRepository.findAllByRole(role).stream().map(assignment -> assignment.getService().getId()).collect(Collectors.toSet());
    }

    /** The e-mail addresses (lower case) of the members with the role. */
    private Set<String> addresses(OperationsRole role) {
        Set<String> services = serviceIds(role);
        return services.isEmpty() ? Set.of() : new HashSet<>(participantRepository.findEmailsWithServices(services));
    }

    /** The signed in user is a member holding a service of the role. */
    public boolean has(UserDetailsImpl currentUser, OperationsRole role) {
        return currentUser != null && addresses(role).contains(currentUser.getUsername().toLowerCase(Locale.ROOT));
    }

    /** The members of the club with an account and the role. */
    public List<User> usersWith(OperationsRole role) {
        Set<String> addresses = addresses(role);
        return addresses.isEmpty() ? List.of()
                : userRepository.findAllMembers().stream().filter(user -> addresses.contains(user.getUsername().toLowerCase(Locale.ROOT))).toList();
    }

    /** {@link #usersWith} with their names, in the order of these, to choose from. */
    public List<Person> people(OperationsRole role) {
        List<User> users = usersWith(role);
        Names names = access.names(users);
        return users.stream().map(names::of).sorted(Comparator.comparing(Person::name, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))).toList();
    }

    /** Flight directors and operations administrators run the flight operations. */
    public boolean canRunFlightOperations(UserDetailsImpl currentUser) {
        return access.canManageOperations(currentUser) || has(currentUser, OperationsRole.FLIGHT_DIRECTOR);
    }

    /** For {@code @PreAuthorize("@operationsRoles.canRunFlightOperations(authentication)")}. */
    public boolean canRunFlightOperations(Authentication authentication) {
        return authentication != null && authentication.getPrincipal() instanceof UserDetailsImpl user && canRunFlightOperations(user);
    }

    /** Flight instructors and operations administrators approve and reopen checklists and read their archive. */
    public boolean canApproveChecklists(UserDetailsImpl currentUser) {
        return access.canManageOperations(currentUser) || has(currentUser, OperationsRole.FLIGHT_INSTRUCTOR);
    }
}
