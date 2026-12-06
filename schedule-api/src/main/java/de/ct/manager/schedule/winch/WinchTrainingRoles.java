package de.ct.manager.schedule.winch;

import java.util.Optional;

import org.springframework.stereotype.Component;

import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.service.Service;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserPermission;

/**
 * Who is who in the winch training. A winch instructor holds the role {@link WinchRole#WINCH_INSTRUCTOR} and the
 * service of the winch drivers, chosen by winch book administrators in the settings of the winch book; without the
 * service (or while none is chosen) the role has no effect. Users are members through their e-mail address.
 */
@Component
public class WinchTrainingRoles {

    private final ParticipantWinchRoleRepository roleRepository;
    private final ParticipantRepository participantRepository;
    private final MaintenanceAccess access;
    private final WinchBookSettingRepository settingRepository;

    public WinchTrainingRoles(ParticipantWinchRoleRepository roleRepository, ParticipantRepository participantRepository, MaintenanceAccess access,
            WinchBookSettingRepository settingRepository) {
        this.roleRepository = roleRepository;
        this.participantRepository = participantRepository;
        this.access = access;
        this.settingRepository = settingRepository;
    }

    /** The service of the winch drivers as chosen in the settings, or null. */
    public Service winchDriverService() {
        return settingRepository.findById(WinchBookSetting.ID).map(WinchBookSetting::getWinchDriverService).orElse(null);
    }

    /** The member has the service of the winch drivers (never while none is chosen). */
    public boolean isWinchDriver(Participant participant) {
        return isWinchDriver(participant, winchDriverService());
    }

    /** The member has the given service of the winch drivers (null: none chosen, so never). */
    public static boolean isWinchDriver(Participant participant, Service winchDriverService) {
        return participant != null && winchDriverService != null
                && participant.getServices().stream().anyMatch(service -> service.getId().equals(winchDriverService.getId()));
    }

    public boolean hasRole(Participant participant, WinchRole role) {
        return participant != null && roleRepository.existsByParticipantIdAndRole(participant.getId(), role);
    }

    /** Instructor role and the service of the winch drivers. */
    public boolean isInstructor(Participant participant) {
        return hasRole(participant, WinchRole.WINCH_INSTRUCTOR) && isWinchDriver(participant);
    }

    public boolean isStudent(Participant participant) {
        return hasRole(participant, WinchRole.WINCH_STUDENT);
    }

    /** The member the signed in user is (by e-mail, ignoring case). */
    public Optional<Participant> memberOf(UserDetailsImpl currentUser) {
        return currentUser == null ? Optional.empty() : participantRepository.findFirstByEmailIgnoreCase(currentUser.getUsername());
    }

    /** Operations administrators and member administrators (administrators through the role hierarchy). */
    public boolean canManageRoles(UserDetailsImpl currentUser) {
        return access.holds(currentUser, UserPermission.PERMISSION_OPERATIONS_MANAGE) || access.holds(currentUser, UserPermission.PERMISSION_MEMBER_MANAGE);
    }
}
