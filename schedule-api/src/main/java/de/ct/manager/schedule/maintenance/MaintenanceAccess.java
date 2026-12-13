package de.ct.manager.schedule.maintenance;

import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.user.MembershipService;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRepository;
import de.ct.manager.schedule.user.UserPermission;

/** Who is calling, what they may do in the maintenance module and how people are named in responses. */
@Component
public class MaintenanceAccess {

    private final RoleHierarchy roleHierarchy;
    private final UserRepository userRepository;
    private final ParticipantRepository participantRepository;
    private final MembershipService memberships;

    public MaintenanceAccess(RoleHierarchy roleHierarchy, UserRepository userRepository, ParticipantRepository participantRepository,
            MembershipService memberships) {
        this.roleHierarchy = roleHierarchy;
        this.userRepository = userRepository;
        this.participantRepository = participantRepository;
        this.memberships = memberships;
    }

    /** Administrators and users holding the maintenance right. */
    public boolean canManage(UserDetailsImpl currentUser) {
        return holds(currentUser, UserPermission.PERMISSION_MAINTENANCE_MANAGE);
    }

    /** Administrators and users holding the operations right ("Betriebsadmin"). */
    public boolean canManageOperations(UserDetailsImpl currentUser) {
        return holds(currentUser, UserPermission.PERMISSION_OPERATIONS_MANAGE);
    }

    /** Whether the user holds the right, directly or through the role hierarchy (administrators hold all rights). */
    public boolean holds(UserDetailsImpl currentUser, UserPermission permission) {
        return currentUser != null && roleHierarchy.getReachableGrantedAuthorities(currentUser.getAuthorities()).stream()
                .anyMatch(authority -> permission.name().equals(authority.getAuthority()));
    }

    /** Who administers the winch book (settings, corrections of earlier days): maintenance or operations administrators. */
    public boolean canManageWinch(UserDetailsImpl currentUser) {
        return canManage(currentUser) || canManageOperations(currentUser);
    }

    public void requireManageWinch(UserDetailsImpl currentUser) {
        if (!canManageWinch(currentUser)) {
            throw new AccessDeniedException("Maintenance or operations administrators only");
        }
    }

    public void requireManage(UserDetailsImpl currentUser) {
        if (!canManage(currentUser)) {
            throw new AccessDeniedException("Maintenance administrators only");
        }
    }

    public User currentUser(UserDetailsImpl currentUser) {
        return userRepository.findByUsername(currentUser.getUsername())
                .orElseThrow(() -> new AccessDeniedException("Unknown user"));
    }

    public static boolean isSameUser(User user, UserDetailsImpl currentUser) {
        return user != null && currentUser != null && Objects.equals(user.getUsername(), currentUser.getUsername());
    }

    /**
     * Resolves the display names of the given users: the participant of the club, else the name of their membership
     * there (one query each).
     */
    public Names names(Collection<User> users) {
        var usernames = users.stream().filter(Objects::nonNull).map(User::getUsername).distinct().toList();
        Map<String, String> fullnames = usernames.isEmpty() ? Map.of() : participantRepository.findAllByEmailIn(usernames).stream()
                .collect(Collectors.toMap(Participant::getEmail, Participant::getFullname, (first, second) -> first));
        var others = users.stream().filter(user -> user != null && !fullnames.containsKey(user.getUsername())).toList();
        return new Names(fullnames, memberships.fallbackNames(others));
    }

    public static final class Names {
        private final Map<String, String> fullnames;
        /** By account id, for the users without participant. */
        private final Map<String, String> fallbackNames;

        private Names(Map<String, String> fullnames, Map<String, String> fallbackNames) {
            this.fullnames = fullnames;
            this.fallbackNames = fallbackNames;
        }

        public Person of(User user) {
            // name null: a former member whose name is unknown or no member at all, the UI shows "unknown user"
            return user == null ? null : new Person(user.getId(), fullnames.getOrDefault(user.getUsername(), fallbackNames.get(user.getId())));
        }
    }

    public static ResponseStatusException notFound(String what) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, what + " not found");
    }
}
