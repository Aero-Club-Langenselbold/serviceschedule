package de.ct.manager.schedule.flightops;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.achievement.AchievementService;
import de.ct.manager.schedule.achievement.Achievements;
import de.ct.manager.schedule.flightops.FlightOpsDtos.Altitude;
import de.ct.manager.schedule.flightops.FlightOpsDtos.CorrectionRequest;
import de.ct.manager.schedule.flightops.FlightOpsDtos.DayView;
import de.ct.manager.schedule.flightops.FlightOpsDtos.DirectionRequest;
import de.ct.manager.schedule.flightops.FlightOpsDtos.EventView;
import de.ct.manager.schedule.flightops.FlightOpsDtos.GrantRequest;
import de.ct.manager.schedule.flightops.FlightOpsDtos.InstructorsRequest;
import de.ct.manager.schedule.flightops.FlightOpsDtos.MomentRequest;
import de.ct.manager.schedule.flightops.FlightOpsDtos.OpenRelease;
import de.ct.manager.schedule.flightops.FlightOpsDtos.RopeNow;
import de.ct.manager.schedule.flightops.FlightOpsDtos.StartRequest;
import de.ct.manager.schedule.flightops.FlightOpsDtos.WithdrawRequest;
import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import de.ct.manager.schedule.operations.OperationsDirection;
import de.ct.manager.schedule.operations.OperationsDirectionRepository;
import de.ct.manager.schedule.operations.OperationsRole;
import de.ct.manager.schedule.operations.OperationsRoles;
import de.ct.manager.schedule.operations.OperationsSector;
import de.ct.manager.schedule.operations.OperationsSectorRepository;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.NamedView;
import de.ct.manager.schedule.operations.OperationsSettingsService;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.util.ClubClock;
import de.ct.manager.schedule.winch.WinchDay;
import de.ct.manager.schedule.winch.WinchDayRepository;
import lombok.extern.slf4j.Slf4j;

/**
 * The flight operations of a day ("Flugbetrieb"): flight directors (and operations administrators) start them, take
 * over the responsibility, set the flight instructors and the operating direction, enter the releases of sectors and end them. Everything is an
 * event that is only ever added ({@link FlightOpsEvent}); what the events amount to is {@link FlightOpsState}. Only the
 * responsible flight director enters anything but a takeover, always as the signed in user. Mistakes are corrected by
 * a new event: on the day by flight directors, later by operations administrators only. Operations still running when
 * the day is over end by themselves ({@link #endOverdueDays()}), withdrawing every release. Every member reads the days.
 */
@Service
@Slf4j
public class FlightOpsService {

    /** An event may be dated this much after the clock of the server (clocks of devices differ a little). */
    private static final Duration TOLERANCE = Duration.ofMinutes(2);

    private final FlightOpsDayRepository dayRepository;
    private final FlightOpsEventRepository eventRepository;
    private final OperationsDirectionRepository directionRepository;
    private final WinchDayRepository winchDayRepository;
    private final OperationsSectorRepository sectorRepository;
    private final OperationsSettingsService settings;
    private final OperationsRoles roles;
    private final MaintenanceAccess access;
    private final FlightOpsLogbook logbook;
    private final FlightOpsChannels channels;
    private final ClubClock clock;
    private final AchievementService achievements;

    public FlightOpsService(FlightOpsDayRepository dayRepository, FlightOpsEventRepository eventRepository, OperationsDirectionRepository directionRepository,
            OperationsSectorRepository sectorRepository, OperationsSettingsService settings, OperationsRoles roles, MaintenanceAccess access,
            FlightOpsLogbook logbook, FlightOpsChannels channels, ClubClock clock,
            AchievementService achievements, WinchDayRepository winchDayRepository) {
        this.dayRepository = dayRepository;
        this.eventRepository = eventRepository;
        this.directionRepository = directionRepository;
        this.sectorRepository = sectorRepository;
        this.settings = settings;
        this.roles = roles;
        this.access = access;
        this.logbook = logbook;
        this.channels = channels;
        this.clock = clock;
        this.achievements = achievements;
        this.winchDayRepository = winchDayRepository;
    }

    // --- reading

    /** Today, also before the operations started. */
    @Transactional
    public DayView today(UserDetailsImpl currentUser) {
        endOverdueDays();
        LocalDate today = clock.today();
        return view(today, dayRepository.findByDate(today), currentUser);
    }

    /** Any day with operations ({@code 404} without), for every member. */
    @Transactional
    public DayView day(LocalDate date, UserDetailsImpl currentUser) {
        endOverdueDays();
        Optional<FlightOpsDay> day = dayRepository.findByDate(date);
        if (day.isEmpty() && !date.equals(clock.today())) {
            throw MaintenanceAccess.notFound("Day of the flight operations");
        }
        return view(date, day, currentUser);
    }

    /** The events of a day with their state, for the minutes. */
    @Transactional(readOnly = true)
    public Optional<Day> events(LocalDate date) {
        return dayRepository.findByDate(date).map(day -> {
            List<FlightOpsEvent> events = eventRepository.findByDayOrderBySeqAsc(day);
            return new Day(day, events, FlightOpsState.of(events));
        });
    }

    public record Day(FlightOpsDay day, List<FlightOpsEvent> events, FlightOpsState state) {
    }

    /** The name of the direction the flight director set today, null without. */
    @Transactional(readOnly = true)
    public String directionNameToday() {
        FlightOpsEvent direction = state(clock.today()).direction();
        return direction == null ? null : direction.getDirectionName();
    }

    /** The direction that counts for the names of the ropes on a day (the last one set), null without. */
    @Transactional(readOnly = true)
    public String ropeDirectionId(LocalDate date) {
        return ropeDirectionId(winchDirection(date), state(date).direction());
    }

    /**
     * The flight instructor of a day, also before a restart and after the end (checklists of the end of operations are
     * filled in then); null without or when they are no flight instructor any more.
     */
    @Transactional(readOnly = true)
    public User instructor(LocalDate date) {
        FlightOpsEvent instructor = state(date).instructor();
        return instructor == null || instructor.getInstructor() == null ? null
                : roles.usersWith(OperationsRole.FLIGHT_INSTRUCTOR).stream().filter(user -> user.getId().equals(instructor.getInstructor().getId())).findFirst().orElse(null);
    }

    private FlightOpsState state(LocalDate date) {
        return FlightOpsState.of(dayRepository.findByDate(date).map(eventRepository::findByDayOrderBySeqAsc).orElse(List.of()));
    }

    /** The direction the winch driver set in the winch book on a day, null without. */
    private OperationsDirection winchDirection(LocalDate date) {
        return winchDayRepository.findByDate(date).map(WinchDay::getDirection).orElse(null);
    }

    /** For the ropes the direction of the winch driver goes before the one of the flight director, whichever was set later. */
    private static String ropeDirectionId(OperationsDirection winchDriver, FlightOpsEvent flightDirector) {
        if (winchDriver != null) {
            return winchDriver.getId();
        }
        return flightDirector == null ? null : flightDirector.getDirectionId();
    }

    // --- the responsible flight director

    @Transactional
    public DayView start(StartRequest request, UserDetailsImpl currentUser) {
        requireOperator(currentUser);
        OperationsDirection direction = request.directionId() == null || request.directionId().isBlank() ? null : direction(request.directionId());
        User instructor = request.instructorId() == null || request.instructorId().isBlank() ? null : flightInstructor(request.instructorId());
        endOverdueDays();
        LocalDate today = clock.today();
        FlightOpsDay day = dayForUpdate(today);
        List<FlightOpsEvent> events = eventRepository.findByDayOrderBySeqAsc(day);
        FlightOpsState state = FlightOpsState.of(events);
        if (state.isRunning()) {
            throw conflict("The flight operations of today run already");
        }
        Instant at = moment(request.occurredAt(), today);
        User user = access.currentUser(currentUser);
        List<FlightOpsEvent> added = new ArrayList<>();
        added.add(event(day, state.nextSeq(), FlightOpsEventType.STARTED, at, user));
        FlightOpsEvent takeover = event(day, state.nextSeq() + 1, FlightOpsEventType.DIRECTOR_TAKEN_OVER, at, user);
        takeover.setDirector(user);
        takeover.setDirectorName(takeover.getRecordedByName());
        added.add(takeover);
        if (instructor != null) {
            // a second one from before stays, unless they are the first one now
            User second = instructorOf(state.secondInstructor());
            added.addAll(instructorChanges(day, state, state.nextSeq() + added.size(), instructor, isSame(instructor, second) ? null : second, at, user));
        }
        if (direction != null) {
            FlightOpsEvent set = event(day, state.nextSeq() + added.size(), FlightOpsEventType.DIRECTION_SET, at, user);
            set.setDirectionId(direction.getId());
            set.setDirectionName(direction.getName());
            added.add(set);
        }
        day.setRunning(true);
        log.info("User {} started the flight operations of {}", currentUser.getUsername(), today);
        DayView view = save(day, events, added, currentUser);
        achievements.award(user, Achievements.FLIGHT_OPS_STARTED);
        return view;
    }

    /** The caller becomes the responsible flight director (a handover with the own sign in). */
    @Transactional
    public DayView takeOver(MomentRequest request, UserDetailsImpl currentUser) {
        requireOperator(currentUser);
        Running running = running();
        FlightOpsEvent director = running.state().director();
        if (director != null && MaintenanceAccess.isSameUser(director.getDirector(), currentUser)) {
            throw conflict("You are the flight director already");
        }
        User user = access.currentUser(currentUser);
        FlightOpsEvent takeover = event(running.day(), running.state().nextSeq(), FlightOpsEventType.DIRECTOR_TAKEN_OVER, moment(request.occurredAt(), running.day().getDate()), user);
        takeover.setDirector(user);
        takeover.setDirectorName(takeover.getRecordedByName());
        log.info("User {} took over the flight operations", currentUser.getUsername());
        return save(running.day(), running.events(), List.of(takeover), currentUser);
    }

    /**
     * The flight instructors from now on: the one of the day, whom checklists are assigned to, and a second one. Only
     * who changes is recorded and has to be a flight instructor ({@code 400}); nothing changed is {@code 409}.
     */
    @Transactional
    public DayView setInstructors(InstructorsRequest request, UserDetailsImpl currentUser) {
        Running running = runningAsDirector(currentUser);
        User first = instructor(request.instructorId(), running.state().instructor());
        User second = instructor(request.secondInstructorId(), running.state().secondInstructor());
        if (second != null && (first == null || isSame(first, second))) {
            throw badRequest("The second flight instructor needs another first one");
        }
        List<FlightOpsEvent> added = instructorChanges(running.day(), running.state(), running.state().nextSeq(), first, second,
                moment(request.occurredAt(), running.day().getDate()), access.currentUser(currentUser));
        if (added.isEmpty()) {
            throw conflict("The flight instructors are set already");
        }
        log.info("User {} set the flight instructors", currentUser.getUsername());
        return save(running.day(), running.events(), added, currentUser);
    }

    @Transactional
    public DayView setDirection(DirectionRequest request, UserDetailsImpl currentUser) {
        Running running = runningAsDirector(currentUser);
        OperationsDirection direction = direction(request.directionId());
        FlightOpsEvent current = running.state().direction();
        if (current != null && direction.getId().equals(current.getDirectionId())) {
            throw conflict("The direction is set already");
        }
        FlightOpsEvent set = event(running.day(), running.state().nextSeq(), FlightOpsEventType.DIRECTION_SET, moment(request.occurredAt(), running.day().getDate()),
                access.currentUser(currentUser));
        set.setDirectionId(direction.getId());
        set.setDirectionName(direction.getName());
        log.info("User {} set the direction {}", currentUser.getUsername(), direction.getName());
        return save(running.day(), running.events(), List.of(set), currentUser);
    }

    @Transactional
    public DayView grant(GrantRequest request, UserDetailsImpl currentUser) {
        Running running = runningAsDirector(currentUser);
        OperationsSector sector = sectorRepository.findById(request.sectorId()).orElseThrow(() -> badRequest("Unknown sector"));
        if (running.state().isOpen(sector.getId())) {
            throw conflict("The sector is released already");
        }
        checkAltitudes(request.lower(), request.upper());
        FlightOpsEvent grant = event(running.day(), running.state().nextSeq(), FlightOpsEventType.SECTOR_GRANTED, moment(request.occurredAt(), running.day().getDate()),
                access.currentUser(currentUser));
        grant.setSectorId(sector.getId());
        grant.setSectorName(sector.getName());
        setAltitudes(grant, request.lower(), request.upper());
        grant.setContact(request.contact().strip());
        log.info("User {} entered the release of the sector {}", currentUser.getUsername(), sector.getName());
        return save(running.day(), running.events(), List.of(grant), currentUser);
    }

    /** Withdraws an open release ({@code grantId} = its SECTOR_GRANTED event; unknown or not open {@code 404}). */
    @Transactional
    public DayView withdraw(String grantId, WithdrawRequest request, UserDetailsImpl currentUser) {
        Running running = runningAsDirector(currentUser);
        FlightOpsEvent grant = running.state().openReleases().get(grantId);
        FlightOpsEvent original = running.events().stream().filter(event -> event.getId().equals(grantId)).findFirst().orElse(null);
        if (grant == null || original == null) {
            throw MaintenanceAccess.notFound("Open release");
        }
        Instant at = moment(request.occurredAt(), running.day().getDate());
        if (at.isBefore(grant.getOccurredAt())) {
            throw badRequest("A release cannot be withdrawn before it was granted");
        }
        FlightOpsEvent withdrawal = withdrawal(running.day(), running.state().nextSeq(), original, grant, at, access.currentUser(currentUser));
        withdrawal.setContact(request.contact().strip());
        log.info("User {} entered the withdrawal of the sector {}", currentUser.getUsername(), grant.getSectorName());
        return save(running.day(), running.events(), List.of(withdrawal), currentUser);
    }

    /** Ends the operations: every open release is withdrawn first ({@code automatic}). */
    @Transactional
    public DayView end(MomentRequest request, UserDetailsImpl currentUser) {
        Running running = runningAsDirector(currentUser);
        Instant at = moment(request.occurredAt(), running.day().getDate());
        User user = access.currentUser(currentUser);
        List<FlightOpsEvent> added = closing(running, at, user, FlightOpsEventType.ENDED);
        log.info("User {} ended the flight operations", currentUser.getUsername());
        return save(running.day(), running.events(), added, currentUser);
    }

    // --- corrections

    /**
     * Corrects an event of a day: on the day flight directors, later operations administrators. The correction carries
     * every field of the event as it should have been, or takes it back ({@code voided}; not for withdrawals, which would
     * leave a release open).
     */
    @Transactional
    public DayView correct(LocalDate date, String eventId, CorrectionRequest request, UserDetailsImpl currentUser) {
        requireCorrector(date, currentUser);
        FlightOpsDay day = dayRepository.findForUpdate(date).orElseThrow(() -> MaintenanceAccess.notFound("Day of the flight operations"));
        List<FlightOpsEvent> events = eventRepository.findByDayOrderBySeqAsc(day);
        FlightOpsState state = FlightOpsState.of(events);
        FlightOpsEvent original = events.stream().filter(event -> event.getId().equals(eventId)).findFirst()
                .orElseThrow(() -> MaintenanceAccess.notFound("Event"));
        if (!original.getType().isCorrectable()) {
            throw badRequest("This event cannot be corrected");
        }
        FlightOpsEvent current = state.effective(original);
        if (current == null) {
            throw conflict("The event was taken back already");
        }
        if (request.voided() && original.getType() == FlightOpsEventType.SECTOR_WITHDRAWN) {
            throw badRequest("A withdrawal cannot be taken back, correct its time or contact");
        }
        FlightOpsEvent correction = event(day, state.nextSeq(), FlightOpsEventType.CORRECTED, current.getOccurredAt(), access.currentUser(currentUser));
        correction.setRefersTo(original);
        correction.setComment(request.comment().strip());
        correction.setVoided(request.voided());
        copy(current, correction);
        if (!request.voided()) {
            if (request.occurredAt() != null) {
                correction.setOccurredAt(moment(request.occurredAt(), date, false));
            }
            switch (original.getType()) {
                case INSTRUCTOR_SET, SECOND_INSTRUCTOR_SET -> {
                    if (request.instructorId() != null && !(current.getInstructor() != null && request.instructorId().equals(current.getInstructor().getId()))) {
                        setInstructor(correction, flightInstructor(request.instructorId()));
                    }
                }
                case DIRECTION_SET -> {
                    if (request.directionId() != null) {
                        OperationsDirection direction = direction(request.directionId());
                        correction.setDirectionId(direction.getId());
                        correction.setDirectionName(direction.getName());
                    }
                }
                case SECTOR_GRANTED -> {
                    if (request.upper() != null) {
                        checkAltitudes(request.lower(), request.upper());
                        setAltitudes(correction, request.lower(), request.upper());
                    }
                    if (request.contact() != null && !request.contact().isBlank()) {
                        correction.setContact(request.contact().strip());
                    }
                }
                case SECTOR_WITHDRAWN -> {
                    if (request.contact() != null && !request.contact().isBlank()) {
                        correction.setContact(request.contact().strip());
                    }
                    FlightOpsEvent grant = state.effective(original.getRefersTo());
                    if (grant != null && correction.getOccurredAt().isBefore(grant.getOccurredAt())) {
                        throw badRequest("A release cannot be withdrawn before it was granted");
                    }
                }
                default -> {
                    // only the time
                }
            }
        }
        log.info("User {} corrected an event of the flight operations of {}", currentUser.getUsername(), date);
        return save(day, events, List.of(correction), currentUser);
    }

    // --- the end of the day

    /**
     * Ends the operations of every day before today that still run, at the end of the day, withdrawing the open releases;
     * called by the job after midnight and before every access, so a missed job changes nothing.
     */
    @Transactional
    public int endOverdueDays() {
        List<FlightOpsDay> overdue = dayRepository.findByRunningTrueAndDateBefore(clock.today());
        for (FlightOpsDay found : overdue) {
            FlightOpsDay day = dayRepository.findForUpdate(found.getDate()).orElseThrow();
            List<FlightOpsEvent> events = eventRepository.findByDayOrderBySeqAsc(day);
            FlightOpsState state = FlightOpsState.of(events);
            if (!state.isRunning()) {
                day.setRunning(false);
                continue;
            }
            Instant end = day.getDate().plusDays(1).atStartOfDay(clock.zone()).toInstant().minusSeconds(1);
            List<FlightOpsEvent> added = closing(new Running(day, events, state), end, null, FlightOpsEventType.AUTO_ENDED);
            save(day, events, added, null);
            log.info("The flight operations of {} ended with the day", day.getDate());
        }
        return overdue.size();
    }

    // --- helpers

    private record Running(FlightOpsDay day, List<FlightOpsEvent> events, FlightOpsState state) {
    }

    /** The withdrawals of every open release and the end. */
    private List<FlightOpsEvent> closing(Running running, Instant at, User user, FlightOpsEventType end) {
        List<FlightOpsEvent> added = new ArrayList<>();
        int seq = running.state().nextSeq();
        for (Map.Entry<String, FlightOpsEvent> open : running.state().openReleases().entrySet()) {
            FlightOpsEvent original = running.events().stream().filter(event -> event.getId().equals(open.getKey())).findFirst().orElseThrow();
            Instant withdrawn = at.isBefore(open.getValue().getOccurredAt()) ? open.getValue().getOccurredAt() : at;
            FlightOpsEvent withdrawal = withdrawal(running.day(), seq++, original, open.getValue(), withdrawn, user);
            withdrawal.setAutomatic(true);
            added.add(withdrawal);
        }
        added.add(event(running.day(), seq, end, at, user));
        running.day().setRunning(false);
        return added;
    }

    /** The events that make {@code first} and {@code second} the flight instructors, none for who is it already. */
    private List<FlightOpsEvent> instructorChanges(FlightOpsDay day, FlightOpsState state, int seq, User first, User second, Instant at, User user) {
        List<FlightOpsEvent> changes = new ArrayList<>();
        if (!isSame(first, instructorOf(state.instructor()))) {
            FlightOpsEvent set = event(day, seq, FlightOpsEventType.INSTRUCTOR_SET, at, user);
            setInstructor(set, first);
            changes.add(set);
        }
        if (!isSame(second, instructorOf(state.secondInstructor()))) {
            FlightOpsEvent set = event(day, seq + changes.size(), FlightOpsEventType.SECOND_INSTRUCTOR_SET, at, user);
            setInstructor(set, second);
            changes.add(set);
        }
        return changes;
    }

    private void setInstructor(FlightOpsEvent event, User instructor) {
        event.setInstructor(instructor);
        event.setInstructorName(instructor == null ? null : Objects.requireNonNullElse(access.names(List.of(instructor)).of(instructor).name(), instructor.getUsername()));
    }

    private static User instructorOf(FlightOpsEvent event) {
        return event == null ? null : event.getInstructor();
    }

    private static boolean isSame(User one, User other) {
        return Objects.equals(one == null ? null : one.getId(), other == null ? null : other.getId());
    }

    /** Who is it already stays, also without the role by now. */
    private User instructor(String id, FlightOpsEvent current) {
        if (id == null || id.isBlank()) {
            return null;
        }
        User same = instructorOf(current);
        return same != null && same.getId().equals(id) ? same : flightInstructor(id);
    }

    private User flightInstructor(String id) {
        return roles.usersWith(OperationsRole.FLIGHT_INSTRUCTOR).stream().filter(user -> user.getId().equals(id)).findFirst()
                .orElseThrow(() -> badRequest("Unknown flight instructor"));
    }

    private FlightOpsEvent withdrawal(FlightOpsDay day, int seq, FlightOpsEvent original, FlightOpsEvent grant, Instant at, User user) {
        FlightOpsEvent withdrawal = event(day, seq, FlightOpsEventType.SECTOR_WITHDRAWN, at, user);
        withdrawal.setRefersTo(original);
        withdrawal.setSectorId(grant.getSectorId());
        withdrawal.setSectorName(grant.getSectorName());
        return withdrawal;
    }

    private FlightOpsEvent event(FlightOpsDay day, int seq, FlightOpsEventType type, Instant occurredAt, User user) {
        FlightOpsEvent event = new FlightOpsEvent();
        event.setDay(day);
        event.setSeq(seq);
        event.setType(type);
        event.setOccurredAt(occurredAt);
        event.setRecordedAt(now());
        event.setRecordedBy(user);
        event.setRecordedByName(user == null ? null : access.names(List.of(user)).of(user).name());
        return event;
    }

    /** Now by the clock of the club (fixed in the tests). */
    private Instant now() {
        return clock.now().atZone(clock.zone()).toInstant();
    }

    /** The fields of the event a correction replaces. */
    private static void copy(FlightOpsEvent from, FlightOpsEvent to) {
        to.setOccurredAt(from.getOccurredAt());
        to.setDirector(from.getDirector());
        to.setDirectorName(from.getDirectorName());
        to.setInstructor(from.getInstructor());
        to.setInstructorName(from.getInstructorName());
        to.setDirectionId(from.getDirectionId());
        to.setDirectionName(from.getDirectionName());
        to.setSectorId(from.getSectorId());
        to.setSectorName(from.getSectorName());
        to.setLowerAltitude(from.getLowerAltitude());
        to.setLowerUnit(from.getLowerUnit());
        to.setUpperAltitude(from.getUpperAltitude());
        to.setUpperUnit(from.getUpperUnit());
        to.setContact(from.getContact());
        to.setAutomatic(from.isAutomatic());
    }

    private DayView save(FlightOpsDay day, List<FlightOpsEvent> events, List<FlightOpsEvent> added, UserDetailsImpl currentUser) {
        dayRepository.save(day);
        try {
            eventRepository.saveAllAndFlush(added);
        } catch (DataIntegrityViolationException e) {
            // two devices at the same moment: the order of the events is taken
            throw conflict("Somebody else entered something at the same moment, try again");
        }
        List<FlightOpsEvent> all = new ArrayList<>(events);
        all.addAll(added);
        FlightOpsState state = FlightOpsState.of(all);
        logbook.write(day, state, all.getFirst());
        channels.changed();
        return view(day.getDate(), Optional.of(day), all, state, currentUser);
    }

    private FlightOpsDay dayForUpdate(LocalDate date) {
        return dayRepository.findForUpdate(date).orElseGet(() -> {
            FlightOpsDay day = new FlightOpsDay();
            day.setDate(date);
            try {
                return dayRepository.saveAndFlush(day);
            } catch (DataIntegrityViolationException e) {
                throw conflict("Somebody else started the flight operations at the same moment");
            }
        });
    }

    private Running running() {
        endOverdueDays();
        FlightOpsDay day = dayRepository.findForUpdate(clock.today()).orElseThrow(() -> conflict("The flight operations of today have not started"));
        List<FlightOpsEvent> events = eventRepository.findByDayOrderBySeqAsc(day);
        FlightOpsState state = FlightOpsState.of(events);
        if (!state.isRunning()) {
            throw conflict("The flight operations of today have not started");
        }
        return new Running(day, events, state);
    }

    /** Only the responsible flight director enters anything but a takeover ({@code 409}: take over first). */
    private Running runningAsDirector(UserDetailsImpl currentUser) {
        requireOperator(currentUser);
        Running running = running();
        FlightOpsEvent director = running.state().director();
        if (director == null || !MaintenanceAccess.isSameUser(director.getDirector(), currentUser)) {
            throw conflict("Only the responsible flight director enters this, take over first");
        }
        return running;
    }

    private void requireOperator(UserDetailsImpl currentUser) {
        if (!roles.canRunFlightOperations(currentUser)) {
            throw new AccessDeniedException("Flight directors and operations administrators only");
        }
    }

    private boolean canCorrect(LocalDate date, UserDetailsImpl currentUser) {
        return date.equals(clock.today()) ? roles.canRunFlightOperations(currentUser) : access.canManageOperations(currentUser);
    }

    private void requireCorrector(LocalDate date, UserDetailsImpl currentUser) {
        if (date.isAfter(clock.today())) {
            throw MaintenanceAccess.notFound("Day of the flight operations");
        }
        if (!canCorrect(date, currentUser)) {
            throw new AccessDeniedException("On the day flight directors correct, later operations administrators");
        }
    }

    private OperationsDirection direction(String id) {
        return directionRepository.findById(id).orElseThrow(() -> badRequest("Unknown direction"));
    }

    /** A moment of the day: now without one, never in the future nor on another day ({@code 400}). */
    private Instant moment(Instant occurredAt, LocalDate date) {
        return moment(occurredAt, date, true);
    }

    private Instant moment(Instant occurredAt, LocalDate date, boolean nowWithout) {
        Instant now = now();
        if (occurredAt == null) {
            if (!nowWithout) {
                throw badRequest("The time is required");
            }
            return now;
        }
        ZoneId zone = clock.zone();
        if (occurredAt.isAfter(now.plus(TOLERANCE))) {
            throw badRequest("The time is in the future");
        }
        if (!occurredAt.atZone(zone).toLocalDate().equals(date)) {
            throw badRequest("The time is on another day");
        }
        return occurredAt;
    }

    private static void checkAltitudes(Altitude lower, Altitude upper) {
        if (upper == null || upper.value() > upper.unit().max() || (lower != null && lower.value() > lower.unit().max())) {
            throw badRequest("Invalid altitude");
        }
        if (lower != null && lower.unit().feet(lower.value()) >= upper.unit().feet(upper.value())) {
            throw badRequest("The lower limit has to be below the upper limit");
        }
    }

    private static void setAltitudes(FlightOpsEvent event, Altitude lower, Altitude upper) {
        event.setLowerAltitude(lower == null ? null : lower.value());
        event.setLowerUnit(lower == null ? null : lower.unit());
        event.setUpperAltitude(upper.value());
        event.setUpperUnit(upper.unit());
    }

    private static Altitude lower(FlightOpsEvent event) {
        return event.getLowerAltitude() == null ? null : new Altitude(event.getLowerAltitude(), event.getLowerUnit());
    }

    private static Altitude upper(FlightOpsEvent event) {
        return event.getUpperAltitude() == null ? null : new Altitude(event.getUpperAltitude(), event.getUpperUnit());
    }

    // --- views

    private DayView view(LocalDate date, Optional<FlightOpsDay> day, UserDetailsImpl currentUser) {
        List<FlightOpsEvent> events = day.map(eventRepository::findByDayOrderBySeqAsc).orElse(List.of());
        return view(date, day, events, FlightOpsState.of(events), currentUser);
    }

    private DayView view(LocalDate date, Optional<FlightOpsDay> day, List<FlightOpsEvent> events, FlightOpsState state, UserDetailsImpl currentUser) {
        boolean today = date.equals(clock.today());
        boolean operator = currentUser != null && roles.canRunFlightOperations(currentUser);
        FlightOpsEvent director = state.director();
        FlightOpsEvent direction = state.direction();
        List<EventView> eventViews = events.stream().map(event -> {
            FlightOpsEvent correction = state.correctionOf(event);
            return new EventView(event.getId(), event.getSeq(), event.getType(), event.getOccurredAt(), event.getRecordedAt(), event.getRecordedByName(),
                    event.getDirectorName(), event.getInstructorName(), event.getDirectionName(), event.getSectorName(), lower(event), upper(event), event.getContact(),
                    event.getRefersTo() == null ? null : event.getRefersTo().getId(), event.isVoided(), event.isAutomatic(), event.getComment(),
                    correction == null ? null : correction.getId());
        }).toList();
        List<OpenRelease> open = state.openReleases().entrySet().stream()
                .map(entry -> new OpenRelease(entry.getKey(), entry.getValue().getSectorId(), entry.getValue().getSectorName(), lower(entry.getValue()),
                        upper(entry.getValue()), entry.getValue().getContact(), entry.getValue().getOccurredAt()))
                .toList();
        OperationsDirection winchDirection = today ? winchDirection(date) : null;
        List<RopeNow> ropes = today ? settings.ropePlaces(ropeDirectionId(winchDirection, direction)).stream()
                .map(place -> new RopeNow(place.ropeId(), place.rope(), place.position())).toList() : List.of();
        boolean isDirector = director != null && currentUser != null && MaintenanceAccess.isSameUser(director.getDirector(), currentUser);
        boolean correctable = currentUser != null && day.isPresent() && canCorrect(date, currentUser);
        return new DayView(date, today, day.isPresent(), state.isRunning(),
                director == null ? null : new Person(director.getDirector() == null ? null : director.getDirector().getId(), director.getDirectorName()),
                instructorView(state.instructor()), instructorView(state.secondInstructor()),
                direction == null ? null : direction.getDirectionName(), direction == null ? null : direction.getDirectionId(), open, eventViews, ropes,
                today && operator, today && operator && isDirector, correctable,
                today ? directionRepository.findAllByOrderByPositionAsc().stream().map(item -> new NamedView(item.getId(), item.getName())).toList() : List.of(),
                today ? sectorRepository.findAllByOrderByPositionAsc().stream().map(item -> new NamedView(item.getId(), item.getName())).toList() : List.of(),
                operator ? settings.contacts() : null, operator ? settings.documents() : null,
                winchDirection == null ? null : winchDirection.getName(),
                correctable || (today && operator) ? roles.people(OperationsRole.FLIGHT_INSTRUCTOR) : List.of());
    }

    private static Person instructorView(FlightOpsEvent event) {
        return event == null ? null : new Person(event.getInstructor() == null ? null : event.getInstructor().getId(), event.getInstructorName());
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
