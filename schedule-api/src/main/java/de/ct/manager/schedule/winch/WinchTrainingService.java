package de.ct.manager.schedule.winch;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.winch.WinchDtos.ServiceRef;
import de.ct.manager.schedule.winch.WinchTrainingDtos.InstructorSummary;
import de.ct.manager.schedule.winch.WinchTrainingDtos.MemberOption;
import de.ct.manager.schedule.winch.WinchTrainingDtos.RolesRequest;
import de.ct.manager.schedule.winch.WinchTrainingDtos.StudentEntry;
import de.ct.manager.schedule.winch.WinchTrainingDtos.StudentSummary;
import de.ct.manager.schedule.winch.WinchTrainingDtos.TotalsRequest;
import de.ct.manager.schedule.winch.WinchTrainingDtos.TrainingOverview;
import lombok.extern.slf4j.Slf4j;

/**
 * The roles of the winch training and its overview, for operations and member administrators: who is instructor or
 * student, how many launches students made on how many days. Revoking the student role deletes the student's launches.
 */
@Service
@Slf4j
public class WinchTrainingService {

    private final ParticipantWinchRoleRepository roleRepository;
    private final WinchTrainingRepository trainingRepository;
    private final ParticipantRepository participantRepository;
    private final WinchTrainingRoles roles;
    private final WinchBookService winchBook;
    private final MaintenanceAccess access;

    public WinchTrainingService(ParticipantWinchRoleRepository roleRepository, WinchTrainingRepository trainingRepository,
            ParticipantRepository participantRepository, WinchTrainingRoles roles, WinchBookService winchBook, MaintenanceAccess access) {
        this.roleRepository = roleRepository;
        this.trainingRepository = trainingRepository;
        this.participantRepository = participantRepository;
        this.roles = roles;
        this.winchBook = winchBook;
        this.access = access;
    }

    private void requireManage(UserDetailsImpl currentUser) {
        if (!roles.canManageRoles(currentUser)) {
            throw new AccessDeniedException("Operations or member administrators only");
        }
    }

    private static Person person(Participant participant) {
        return new Person(participant.getId(), participant.getFullname());
    }

    @Transactional(readOnly = true)
    public TrainingOverview overview(UserDetailsImpl currentUser) {
        requireManage(currentUser);
        de.ct.manager.schedule.service.Service driverService = roles.winchDriverService();
        List<ParticipantWinchRole> granted = roleRepository.findAll();
        List<WinchTraining> trainings = trainingRepository.findAllForOverview();
        Map<String, List<WinchTraining>> byStudent = trainings.stream().collect(Collectors.groupingBy(training -> training.getStudent().getId()));
        Map<String, List<WinchTraining>> byInstructor = trainings.stream().filter(training -> training.getInstructor() != null)
                .collect(Collectors.groupingBy(training -> training.getInstructor().getId()));
        Comparator<Person> byName = Comparator.comparing(Person::name, String.CASE_INSENSITIVE_ORDER);

        MaintenanceAccess.Names names = access.names(granted.stream().map(ParticipantWinchRole::getTotalsSetBy).toList());
        List<StudentSummary> students = granted.stream().filter(role -> role.getRole() == WinchRole.WINCH_STUDENT).map(role -> {
            List<WinchTraining> own = byStudent.getOrDefault(role.getParticipant().getId(), List.of());
            long launches = launches(own);
            long days = days(own);
            List<StudentEntry> entries = own.stream()
                    .sorted(Comparator.comparing((WinchTraining training) -> training.getDay().getDate()).reversed()
                            .thenComparing(WinchTraining::getInstructorName))
                    .map(training -> new StudentEntry(training.getId(), training.getDay().getDate(), instructorName(training), training.getLaunches()))
                    .toList();
            return new StudentSummary(person(role.getParticipant()), role.getLaunchOffset() + launches, role.getDayOffset() + days,
                    entries.isEmpty() ? null : entries.getFirst().date(), role.getGrantedAt(), entries, launches, days, role.getTotalsSetAt(),
                    names.of(role.getTotalsSetBy()));
        }).sorted(Comparator.comparing(StudentSummary::member, byName)).toList();

        List<InstructorSummary> instructors = granted.stream().filter(role -> role.getRole() == WinchRole.WINCH_INSTRUCTOR).map(role -> {
            List<WinchTraining> own = byInstructor.getOrDefault(role.getParticipant().getId(), List.of());
            return new InstructorSummary(person(role.getParticipant()), WinchTrainingRoles.isWinchDriver(role.getParticipant(), driverService),
                    launches(own), days(own), role.getGrantedAt());
        }).sorted(Comparator.comparing(InstructorSummary::member, byName)).toList();

        Set<String> instructorIds = granted.stream().filter(role -> role.getRole() == WinchRole.WINCH_INSTRUCTOR)
                .map(role -> role.getParticipant().getId()).collect(Collectors.toSet());
        Set<String> studentIds = granted.stream().filter(role -> role.getRole() == WinchRole.WINCH_STUDENT)
                .map(role -> role.getParticipant().getId()).collect(Collectors.toSet());
        List<MemberOption> members = participantRepository.findAll().stream()
                .sorted(Comparator.comparing(Participant::getFullname, String.CASE_INSENSITIVE_ORDER))
                .map(member -> new MemberOption(member.getId(), member.getFullname(), WinchTrainingRoles.isWinchDriver(member, driverService),
                        instructorIds.contains(member.getId()), studentIds.contains(member.getId())))
                .toList();
        return new TrainingOverview(students, instructors, members,
                driverService == null ? null : new ServiceRef(driverService.getId(), driverService.getServicename()));
    }

    private static long launches(List<WinchTraining> trainings) {
        return trainings.stream().mapToLong(WinchTraining::getLaunches).sum();
    }

    private static long days(List<WinchTraining> trainings) {
        return trainings.stream().map(training -> training.getDay().getDate()).distinct().count();
    }

    private static String instructorName(WinchTraining training) {
        return training.getInstructor() != null ? training.getInstructor().getFullname() : training.getInstructorName();
    }

    /**
     * Grants or revokes the roles of a member. The instructor role needs the service of the winch drivers chosen in the
     * settings of the winch book ({@code 400}, also while none is chosen).
     * Revoking the student role deletes every launch recorded for the member (the winch book days and their logbook
     * entries follow).
     */
    @Transactional
    public TrainingOverview setRoles(String participantId, RolesRequest request, UserDetailsImpl currentUser) {
        requireManage(currentUser);
        Participant member = participantRepository.findById(participantId).orElseThrow(() -> MaintenanceAccess.notFound("Member"));
        boolean wasInstructor = roles.hasRole(member, WinchRole.WINCH_INSTRUCTOR);
        if (request.instructor() && !wasInstructor && !roles.isWinchDriver(member)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A winch instructor needs the service of the winch drivers");
        }
        set(member, WinchRole.WINCH_INSTRUCTOR, request.instructor(), currentUser);
        boolean wasStudent = roles.hasRole(member, WinchRole.WINCH_STUDENT);
        if (wasStudent && !request.student()) {
            List<WinchTraining> trainings = trainingRepository.findAllByStudent(member);
            Set<WinchDay> days = trainings.stream().map(WinchTraining::getDay).collect(Collectors.toCollection(LinkedHashSet::new));
            trainingRepository.deleteAll(trainings);
            trainingRepository.flush();
            winchBook.refreshDays(days, currentUser);
            log.info("User {} revoked the winch student role of {}, deleted {} trainings", currentUser.getUsername(), member.getId(), trainings.size());
        }
        set(member, WinchRole.WINCH_STUDENT, request.student(), currentUser);
        return overview(currentUser);
    }

    private void set(Participant member, WinchRole role, boolean granted, UserDetailsImpl currentUser) {
        var existing = roleRepository.findByParticipantIdAndRole(member.getId(), role);
        if (granted && existing.isEmpty()) {
            ParticipantWinchRole created = new ParticipantWinchRole();
            created.setParticipant(member);
            created.setRole(role);
            created.setGrantedBy(access.currentUser(currentUser));
            roleRepository.saveAndFlush(created);
            log.info("User {} granted {} to {}", currentUser.getUsername(), role, member.getId());
        } else if (!granted && existing.isPresent()) {
            roleRepository.delete(existing.get());
            roleRepository.flush();
            log.info("User {} revoked {} of {}", currentUser.getUsername(), role, member.getId());
        }
    }

    /**
     * Sets the totals of a student (taken over from an earlier system, or 0/0 after a long break): stores offset = total −
     * what the winch book holds, so later entries count on from there and the entries themselves stay. {@code 404} for a
     * member who is no student; more days than launches, or launches without a day, {@code 400}.
     */
    @Transactional
    public TrainingOverview setTotals(String participantId, TotalsRequest request, UserDetailsImpl currentUser) {
        requireManage(currentUser);
        ParticipantWinchRole role = roleRepository.findByParticipantIdAndRole(participantId, WinchRole.WINCH_STUDENT)
                .orElseThrow(() -> MaintenanceAccess.notFound("Winch student"));
        if (request.days() > request.launches() || (request.launches() > 0 && request.days() == 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Every day needs at least one launch");
        }
        List<WinchTraining> own = trainingRepository.findAllByStudent(role.getParticipant());
        role.setLaunchOffset(Math.toIntExact(request.launches() - launches(own)));
        role.setDayOffset(Math.toIntExact(request.days() - days(own)));
        role.setTotalsSetAt(Instant.now());
        role.setTotalsSetBy(access.currentUser(currentUser));
        roleRepository.saveAndFlush(role);
        log.info("User {} set the winch training totals of {} to {} launches on {} days", currentUser.getUsername(), participantId,
                request.launches(), request.days());
        return overview(currentUser);
    }
}
