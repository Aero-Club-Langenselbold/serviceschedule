package de.ct.manager.schedule.event;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import de.ct.manager.schedule.event.EventDtos.ActivityDetail;
import de.ct.manager.schedule.event.EventDtos.ActivityManagement;
import de.ct.manager.schedule.event.EventDtos.EventTypeRef;
import de.ct.manager.schedule.event.EventDtos.OwnRegistration;
import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import de.ct.manager.schedule.participant.MemberStatusResponse;
import de.ct.manager.schedule.participant.MemberStatusService;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;

/** What somebody sees of an activity: everybody how many come, who comes only the ones who do and its organizers. */
@Component
class ActivityViews {

    private final ClubEventRegistrationRepository registrations;
    private final ParticipantRepository participants;
    private final MaintenanceAccess maintenanceAccess;
    private final MemberStatusService memberStatuses;
    private final EventAccess access;
    private final EventRetention retention;

    ActivityViews(ClubEventRegistrationRepository registrations, ParticipantRepository participants, MaintenanceAccess maintenanceAccess, MemberStatusService memberStatuses,
            EventAccess access, EventRetention retention) {
        this.registrations = registrations;
        this.participants = participants;
        this.maintenanceAccess = maintenanceAccess;
        this.memberStatuses = memberStatuses;
        this.access = access;
        this.retention = retention;
    }

    Optional<ClubEventRegistration> own(ClubEvent event, UserDetailsImpl user) {
        return participants.findFirstByEmailIgnoreCase(user.getUsername()).flatMap(member -> registrations.findByEventIdAndParticipantId(event.getId(), member.getId()));
    }

    static boolean seesNames(boolean organizes, ClubEventRegistration own) {
        return organizes || (own != null && own.getStatus().isComing());
    }

    static EventTypeRef type(ClubEvent event) {
        return event.getType() == null ? null : new EventTypeRef(event.getType().getId(), event.getType().getName());
    }

    ActivityDetail detail(ClubEvent event, ClubEventSetting setting, UserDetailsImpl user) {
        List<ClubEventRegistration> all = registrations.findByEventId(event.getId());
        List<ClubEventRegistration> accepted = all.stream().filter(registration -> registration.getStatus() == RegistrationStatus.ACCEPTED).toList();
        ClubEventRegistration own = own(event, user).orElse(null);
        boolean organizes = access.canOrganize(event, user);
        return new ActivityDetail(type(event), event.getDescription(), event.getCancelledAt(), people(event.getOrganizers()), event.isSelfRegistration(), event.getRegistrationUntil(),
                event.getMaxParticipants(), accepted.size(), (int) all.stream().filter(registration -> registration.getStatus() == RegistrationStatus.MAYBE).count(),
                accepted.stream().mapToInt(ClubEventRegistration::getCompanions).sum(), access.isRegistrationOpen(event), seesNames(organizes, own),
                own == null ? null : new OwnRegistration(own.getStatus(), own.getCompanions(), own.getInvitedAt() != null),
                organizes ? new ActivityManagement(event.getVersion(), retention.lastDay(event, setting), memberStatuses.list().stream().map(MemberStatusResponse::name).toList())
                        : null);
    }

    /** By name. */
    List<Person> people(Collection<User> users) {
        MaintenanceAccess.Names names = maintenanceAccess.names(users);
        return users.stream().map(names::of)
                .sorted(Comparator.comparing(Person::name, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)).thenComparing(Person::id)).toList();
    }
}
