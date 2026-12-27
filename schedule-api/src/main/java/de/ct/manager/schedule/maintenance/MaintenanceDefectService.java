package de.ct.manager.schedule.maintenance;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.achievement.AchievementService;
import de.ct.manager.schedule.achievement.Achievements;
import de.ct.manager.schedule.logbook.LogbookChangeAction;
import de.ct.manager.schedule.logbook.LogbookChanges;
import de.ct.manager.schedule.logbook.LogbookEntry;
import de.ct.manager.schedule.logbook.LogbookEntryRepository;
import de.ct.manager.schedule.logbook.LogbookKind;
import de.ct.manager.schedule.maintenance.MaintenanceAccess.Names;
import de.ct.manager.schedule.maintenance.MaintenanceDefectEventRepository.CommentCounts;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.ClassificationRef;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.DefectDetail;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.DefectEventResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.DefectPhotoResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.DefectRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.DefectResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TaskRef;
import de.ct.manager.schedule.maintenance.MaintenanceMaterialService.Target;
import de.ct.manager.schedule.notification.NotificationService;
import de.ct.manager.schedule.user.MembershipService;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRepository;
import de.ct.manager.schedule.util.ClubClock;
import de.ct.manager.schedule.util.PhotoUpload;
import lombok.extern.slf4j.Slf4j;

/**
 * The defect book. Everybody reports defects, works on them (in progress, done, rejected, reopen) and comments.
 * Reporters, assignees and maintenance administrators edit a defect; maintenance administrators assign it to users,
 * sign off closed defects (which locks them) and delete any defect, reporters delete their own until it is signed off.
 * Everybody records material of the inventory used for a defect ({@link MaintenanceMaterialService}).
 */
@Service
@Slf4j
public class MaintenanceDefectService {

    private static final int MAX_LOGBOOK_SUMMARY = 200;

    private final MaintenanceDefectRepository defectRepository;
    private final MaintenanceDefectEventRepository eventRepository;
    private final MaintenanceTaskRepository taskRepository;
    private final MaintenanceAircraftService aircraftService;
    private final UserRepository userRepository;
    private final MembershipService memberships;
    private final NotificationService notificationService;
    private final LogbookEntryRepository logbookEntryRepository;
    private final MaintenanceMaterialService materialService;
    private final MaintenanceAccess access;
    private final AchievementService achievements;
    private final ClubClock clock;
    private final LogbookChanges logbookChanges;
    private final MaintenanceDefectPhotoRepository photoRepository;
    private final MaintenanceDefectPhotoContentRepository photoContentRepository;
    private final DefectClassificationService classifications;
    private final AircraftSchemaService schemas;

    public MaintenanceDefectService(MaintenanceDefectRepository defectRepository, MaintenanceDefectEventRepository eventRepository,
            MaintenanceTaskRepository taskRepository, MaintenanceAircraftService aircraftService, UserRepository userRepository, MembershipService memberships,
            NotificationService notificationService, LogbookEntryRepository logbookEntryRepository, MaintenanceMaterialService materialService,
            MaintenanceAccess access, AchievementService achievements, ClubClock clock, LogbookChanges logbookChanges,
            MaintenanceDefectPhotoRepository photoRepository, MaintenanceDefectPhotoContentRepository photoContentRepository,
            DefectClassificationService classifications, AircraftSchemaService schemas) {
        this.defectRepository = defectRepository;
        this.eventRepository = eventRepository;
        this.taskRepository = taskRepository;
        this.aircraftService = aircraftService;
        this.userRepository = userRepository;
        this.memberships = memberships;
        this.notificationService = notificationService;
        this.logbookEntryRepository = logbookEntryRepository;
        this.materialService = materialService;
        this.access = access;
        this.achievements = achievements;
        this.clock = clock;
        this.logbookChanges = logbookChanges;
        this.photoRepository = photoRepository;
        this.photoContentRepository = photoContentRepository;
        this.classifications = classifications;
        this.schemas = schemas;
    }

    /** The defect book, of one aircraft or (aircraftId null) of all, latest first. */
    @Transactional(readOnly = true)
    public List<DefectResponse> getDefects(String aircraftId, UserDetailsImpl currentUser) {
        List<MaintenanceDefect> defects = aircraftId == null || aircraftId.isBlank()
                ? defectRepository.findAllByOrderByReportedAtDesc()
                : defectRepository.findAllByAircraftOrderByReportedAtDesc(aircraftService.find(aircraftId));
        if (defects.isEmpty()) {
            return List.of();
        }
        Map<String, MaintenanceTask> tasks = taskRepository.findAllByDefectIn(defects).stream()
                .collect(Collectors.toMap(task -> task.getDefect().getId(), task -> task));
        Map<String, Long> comments = eventRepository.countCommentsByDefect(defects).stream()
                .collect(Collectors.toMap(CommentCounts::getDefectId, CommentCounts::getTotal));
        Names names = access.names(defects.stream().flatMap(MaintenanceDefectService::people).toList());

        return defects.stream()
                .map(defect -> toResponse(defect, tasks.get(defect.getId()), comments.getOrDefault(defect.getId(), 0L), names, currentUser))
                .toList();
    }

    @Transactional(readOnly = true)
    public DefectDetail getDefect(String id, UserDetailsImpl currentUser) {
        return toDetail(find(id), currentUser);
    }

    /** Users a defect can be assigned to, by name. */
    @Transactional(readOnly = true)
    public List<Person> getAssignableUsers(UserDetailsImpl currentUser) {
        access.requireManage(currentUser);
        List<User> users = userRepository.findAllMembers();
        Names names = access.names(users);
        return users.stream().map(names::of).sorted(Comparator.comparing(Person::name, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    @Transactional
    public DefectDetail create(String aircraftId, DefectRequest request, UserDetailsImpl currentUser) {
        return toDetail(report(aircraftService.find(aircraftId), request, currentUser), currentUser);
    }

    /** Reports a defect of the aircraft to the defect book, e.g. from an operations checklist. */
    @Transactional
    public MaintenanceDefect report(MaintenanceAircraft aircraft, DefectRequest request, UserDetailsImpl currentUser) {
        User actor = access.currentUser(currentUser);
        MaintenanceDefect defect = new MaintenanceDefect();
        defect.setAircraft(aircraft);
        defect.setReportedBy(actor);
        apply(defect, request);
        if (request.location() != null) {
            schemas.requireLocation(aircraft, request.location());
            defect.setLocation(request.location());
        }
        MaintenanceDefect saved = defectRepository.save(defect);
        log(saved, DefectEventAction.REPORTED, actor, null, null);
        achievements.award(actor, Achievements.DEFECT_REPORTED);
        if (request.assigneeIds() != null && !request.assigneeIds().isEmpty()) {
            access.requireManage(currentUser);
            assign(saved, request.assigneeIds(), actor);
        } else {
            notificationService.defectReported(saved, actor);
        }
        log.info("User {} reported defect {} on {}", currentUser.getUsername(), saved.getTitle(), saved.getAircraft().getRegistration());
        return saved;
    }

    @Transactional
    public DefectDetail update(String id, DefectRequest request, UserDetailsImpl currentUser) {
        MaintenanceDefect defect = findUnlocked(id);
        if (!isEditable(defect, currentUser)) {
            throw new AccessDeniedException("Only the reporter, assignees and maintenance administrators edit a defect");
        }
        User actor = access.currentUser(currentUser);
        String before = summary(defect);
        apply(defect, request);
        if (!before.equals(summary(defect))) {
            log(defect, DefectEventAction.UPDATED, actor, null, null);
        }
        if (request.assigneeIds() != null && !request.assigneeIds().equals(ids(defect.getAssignees()))) {
            access.requireManage(currentUser);
            assign(defect, request.assigneeIds(), actor);
        }
        return toDetail(defectRepository.save(defect), currentUser);
    }

    /**
     * Everybody works on a defect. Rejecting is a decision of the maintenance administrators (with a reason),
     * so only they reject a defect or take a rejection back.
     */
    @Transactional
    public DefectDetail setStatus(String id, DefectStatus status, String comment, UserDetailsImpl currentUser) {
        MaintenanceDefect defect = findUnlocked(id);
        if (defect.getStatus() != status && (status == DefectStatus.REJECTED || defect.getStatus() == DefectStatus.REJECTED)) {
            access.requireManage(currentUser);
        }
        String reason = MaintenanceTaskService.blankToNull(comment);
        if (status == DefectStatus.REJECTED && reason == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rejecting a defect needs a reason");
        }
        User actor = access.currentUser(currentUser);
        if (defect.getStatus() != status) {
            DefectStatus previous = defect.getStatus();
            defect.setStatus(status);
            defect.setDoneBy(status.isClosed() ? actor : null);
            defect.setDoneAt(status.isClosed() ? Instant.now() : null);
            log(defect, switch (status) {
                case OPEN -> DefectEventAction.REOPENED;
                case IN_PROGRESS -> DefectEventAction.STARTED;
                case DONE -> DefectEventAction.DONE;
                case REJECTED -> DefectEventAction.REJECTED;
            }, actor, null, reason);
            log.info("User {} set defect {} to {}", currentUser.getUsername(), defect.getTitle(), status);
            awardStatusChange(previous, status, actor);
            if (status.isClosed()) {
                documentInLogbook(defect, actor, reason);
            }
        } else if (reason != null) {
            log(defect, DefectEventAction.COMMENTED, actor, null, reason);
        }
        return toDetail(defectRepository.save(defect), currentUser);
    }

    @Transactional
    public DefectDetail addComment(String id, String content, UserDetailsImpl currentUser) {
        MaintenanceDefect defect = findUnlocked(id);
        log(defect, DefectEventAction.COMMENTED, access.currentUser(currentUser), null, content.strip());
        return toDetail(defect, currentUser);
    }

    /** Authors delete their own comments, maintenance administrators all; the rest of the log stays. */
    @Transactional
    public DefectDetail deleteComment(String id, String eventId, UserDetailsImpl currentUser) {
        MaintenanceDefect defect = findUnlocked(id);
        MaintenanceDefectEvent event = eventRepository.findById(eventId)
                .filter(found -> found.getDefect().getId().equals(id) && found.getAction() == DefectEventAction.COMMENTED)
                .orElseThrow(() -> MaintenanceAccess.notFound("Comment"));
        if (!isCommentDeletable(event, currentUser)) {
            throw new AccessDeniedException("Comment was written by another user");
        }
        eventRepository.delete(event);
        return toDetail(defect, currentUser);
    }

    /** Final acceptance of a done or rejected defect by a maintenance administrator; locks the defect. */
    @Transactional
    public DefectDetail signOff(String id, UserDetailsImpl currentUser) {
        access.requireManage(currentUser);
        MaintenanceDefect defect = find(id);
        if (defect.getSignedAt() == null) {
            if (!defect.getStatus().isClosed()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Only done or rejected defects can be signed off");
            }
            User actor = access.currentUser(currentUser);
            defect.setSignedBy(actor);
            defect.setSignedAt(Instant.now());
            log(defect, DefectEventAction.SIGNED, actor, null, null);
            log.info("User {} signed off defect {}", currentUser.getUsername(), defect.getTitle());
        }
        return toDetail(defectRepository.save(defect), currentUser);
    }

    @Transactional
    public DefectDetail withdrawSignOff(String id, UserDetailsImpl currentUser) {
        access.requireManage(currentUser);
        MaintenanceDefect defect = find(id);
        if (defect.getSignedAt() != null) {
            defect.setSignedBy(null);
            defect.setSignedAt(null);
            log(defect, DefectEventAction.UNSIGNED, access.currentUser(currentUser), null, null);
        }
        return toDetail(defectRepository.save(defect), currentUser);
    }

    /** A linked task stays, it only loses the link. The material of the defect goes back into the stock. */
    @Transactional
    public void delete(String id, UserDetailsImpl currentUser) {
        MaintenanceDefect defect = find(id);
        if (!isDeletable(defect, currentUser)) {
            throw new AccessDeniedException("Only the reporter (until it is signed off) and maintenance administrators delete a defect");
        }
        User actor = access.currentUser(currentUser);
        // the defect and its activity log go: what it was stays in the logbook of the aircraft
        List<LogbookChanges.Line> lines = new ArrayList<>();
        if (defect.getDescription() != null && !defect.getDescription().isBlank()) {
            lines.add(LogbookChanges.Line.removed(LogbookChanges.DESCRIPTION, defect.getDescription()));
        }
        lines.add(LogbookChanges.Line.removed(LogbookChanges.STATUS, defect.getStatus().name()));
        lines.add(LogbookChanges.Line.removed(LogbookChanges.PRIORITY, defect.getPriority().name()));
        logbookChanges.record(defect.getAircraft(), LogbookChangeAction.DEFECT_DELETED, defect.getTitle(), lines, actor);
        taskRepository.findByDefect(defect).ifPresent(task -> task.setDefect(null));
        materialService.removeAll(Target.of(defect), actor);
        logbookEntryRepository.deleteDefectLinks(defect.getId());
        defectRepository.delete(defect);
        log.info("User {} deleted defect {}", currentUser.getUsername(), defect.getTitle());
    }

    // --- location on the schema of the aircraft

    /**
     * Every member sets or changes where the defect is, until it is signed off (everybody works on every defect, e.g. the workshop
     * finds the place later). The location has to be a part of the current schema of the aircraft.
     */
    @Transactional
    public DefectDetail setLocation(String id, DefectLocation location, UserDetailsImpl currentUser) {
        MaintenanceDefect defect = findUnlocked(id);
        if (!location.equals(defect.getLocation())) {
            schemas.requireLocation(defect.getAircraft(), location);
            DefectEventAction action = defect.getLocation() == null ? DefectEventAction.LOCATION_SET : DefectEventAction.LOCATION_CHANGED;
            defect.setLocation(location);
            log(defect, action, access.currentUser(currentUser), null, location.label());
            defectRepository.save(defect);
        }
        return toDetail(defect, currentUser);
    }

    @Transactional
    public DefectDetail removeLocation(String id, UserDetailsImpl currentUser) {
        MaintenanceDefect defect = findUnlocked(id);
        if (defect.getLocation() != null) {
            String label = defect.getLocation().label();
            defect.setLocation(null);
            log(defect, DefectEventAction.LOCATION_REMOVED, access.currentUser(currentUser), null, label);
            defectRepository.save(defect);
        }
        return toDetail(defect, currentUser);
    }

    // --- material

    @Transactional
    public DefectDetail addMaterial(String id, String itemId, Integer quantity, UserDetailsImpl currentUser) {
        MaintenanceDefect defect = findUnlocked(id);
        User actor = access.currentUser(currentUser);
        MaintenanceMaterialUsage usage = materialService.add(Target.of(defect), itemId, quantity, actor);
        log(defect, DefectEventAction.MATERIAL_ADDED, actor, null, usage.label());
        return toDetail(defect, currentUser);
    }

    /** The person who recorded the material and maintenance administrators change the quantity. */
    @Transactional
    public DefectDetail changeMaterial(String id, String materialId, int quantity, UserDetailsImpl currentUser) {
        MaintenanceDefect defect = findUnlocked(id);
        User actor = access.currentUser(currentUser);
        MaintenanceMaterialUsage usage = materialService.changeQuantity(Target.of(defect), materialId, quantity, currentUser, actor);
        log(defect, DefectEventAction.MATERIAL_CHANGED, actor, null, usage.label());
        return toDetail(defect, currentUser);
    }

    /** The person who recorded the material and maintenance administrators remove it; it goes back into the stock. */
    @Transactional
    public DefectDetail removeMaterial(String id, String materialId, UserDetailsImpl currentUser) {
        MaintenanceDefect defect = findUnlocked(id);
        User actor = access.currentUser(currentUser);
        MaintenanceMaterialUsage usage = materialService.remove(Target.of(defect), materialId, currentUser, actor);
        log(defect, DefectEventAction.MATERIAL_REMOVED, actor, null, usage.label());
        return toDetail(defect, currentUser);
    }

    // --- photos

    /** Every member adds photos to a defect that is not signed off: JPEG, PNG, WebP or GIF up to 10 MB ({@link PhotoUpload}). */
    @Transactional
    public DefectDetail addPhoto(String id, MultipartFile file, UserDetailsImpl currentUser) {
        MaintenanceDefect defect = findUnlocked(id);
        PhotoUpload upload = PhotoUpload.of(file);
        User actor = access.currentUser(currentUser);
        MaintenanceDefectPhoto photo = new MaintenanceDefectPhoto();
        photo.setDefect(defect);
        photo.setUploadedBy(actor);
        photo.setFilename(upload.filename());
        photo.setContentType(upload.contentType());
        photo.setSize(upload.data().length);
        photo = photoRepository.save(photo);
        MaintenanceDefectPhotoContent content = new MaintenanceDefectPhotoContent();
        content.setPhoto(photo);
        content.setData(upload.data());
        photoContentRepository.save(content);
        log(defect, DefectEventAction.PHOTO_ADDED, actor, null, upload.filename());
        achievements.award(actor, Achievements.PHOTO_UPLOADED);
        log.info("User {} added a photo to defect {}", currentUser.getUsername(), defect.getTitle());
        return toDetail(defect, currentUser);
    }

    public record PhotoData(String contentType, String filename, byte[] data) {
    }

    @Transactional(readOnly = true)
    public PhotoData getPhoto(String photoId) {
        MaintenanceDefectPhoto photo = photoRepository.findById(photoId).orElseThrow(() -> MaintenanceAccess.notFound("Photo"));
        MaintenanceDefectPhotoContent content = photoContentRepository.findByPhoto(photo).orElseThrow(() -> MaintenanceAccess.notFound("Photo"));
        return new PhotoData(photo.getContentType(), photo.getFilename(), content.getData());
    }

    /** The uploader and maintenance administrators delete a photo until the defect is signed off. */
    @Transactional
    public DefectDetail deletePhoto(String photoId, UserDetailsImpl currentUser) {
        MaintenanceDefectPhoto photo = photoRepository.findById(photoId).orElseThrow(() -> MaintenanceAccess.notFound("Photo"));
        MaintenanceDefect defect = findUnlocked(photo.getDefect().getId());
        if (!isPhotoDeletable(photo, currentUser)) {
            throw new AccessDeniedException("Only the uploader and maintenance administrators delete a photo");
        }
        photoContentRepository.deleteByPhoto(photo);
        photoRepository.delete(photo);
        photoRepository.flush();
        log(defect, DefectEventAction.PHOTO_REMOVED, access.currentUser(currentUser), null, photo.getFilename());
        log.info("User {} deleted a photo of defect {}", currentUser.getUsername(), defect.getTitle());
        return toDetail(defect, currentUser);
    }

    private boolean isPhotoDeletable(MaintenanceDefectPhoto photo, UserDetailsImpl currentUser) {
        return photo.getDefect().getSignedAt() == null && (MaintenanceAccess.isSameUser(photo.getUploadedBy(), currentUser) || access.canManage(currentUser));
    }

    // --- logbook

    /** Records in the activity log that a logbook entry documents work on the defect (or no longer does); also for signed off defects. */
    public void logbookLinked(MaintenanceDefect defect, User actor, String summary, boolean linked) {
        log(defect, linked ? DefectEventAction.LOGBOOK_LINKED : DefectEventAction.LOGBOOK_UNLINKED, actor, null, summary);
    }

    /**
     * A defect that is done or rejected is documented in the logbook of its aircraft, unless an entry already documents
     * it (e.g. the one that reported it as done, or one of an earlier closing): today, kind repair, the title of the
     * defect as summary, the comment of the closing (the reason of a rejection) as details, the user who closed it as creator and performer, linked
     * to the defect. An ordinary entry, editable like any other.
     */
    private void documentInLogbook(MaintenanceDefect defect, User actor, String comment) {
        if (logbookEntryRepository.existsByDefectsId(defect.getId())) {
            return;
        }
        String summary = defect.getTitle();
        LogbookEntry entry = new LogbookEntry();
        entry.setAircraft(defect.getAircraft());
        entry.setDate(clock.today());
        entry.setKind(LogbookKind.REPAIR);
        entry.setSummary(summary.length() <= MAX_LOGBOOK_SUMMARY ? summary : summary.substring(0, MAX_LOGBOOK_SUMMARY - 1) + "…");
        entry.setDetails(comment);
        entry.setCreatedBy(actor);
        if (actor != null) {
            entry.getPerformers().add(actor);
        }
        entry.getDefects().add(defect);
        logbookEntryRepository.save(entry);
        logbookLinked(defect, actor, entry.getSummary(), true);
    }

    /**
     * Reports an open defect as done from the logbook, as everybody may. Defects already closed or signed off stay as
     * they are; answers whether the defect changed.
     */
    public boolean markDoneFromLogbook(MaintenanceDefect defect, User actor) {
        if (defect.getSignedAt() != null || defect.getStatus().isClosed()) {
            return false;
        }
        defect.setStatus(DefectStatus.DONE);
        defect.setDoneBy(actor);
        defect.setDoneAt(Instant.now());
        log(defect, DefectEventAction.DONE, actor, null, null);
        defectRepository.save(defect);
        achievements.award(actor, Achievements.DEFECT_DONE);
        return true;
    }

    /** Starting, finishing and reopening a closed (done or rejected) defect each earn a trophy. */
    private void awardStatusChange(DefectStatus previous, DefectStatus status, User actor) {
        if (previous.isClosed() && !status.isClosed()) {
            achievements.award(actor, Achievements.DEFECT_REOPENED);
        }
        if (status == DefectStatus.IN_PROGRESS) {
            achievements.award(actor, Achievements.DEFECT_STARTED);
        } else if (status == DefectStatus.DONE) {
            achievements.award(actor, Achievements.DEFECT_DONE);
        }
    }

    // --- helpers

    private MaintenanceDefect find(String id) {
        return defectRepository.findById(id).orElseThrow(() -> MaintenanceAccess.notFound("Defect"));
    }

    private MaintenanceDefect findUnlocked(String id) {
        MaintenanceDefect defect = find(id);
        if (defect.getSignedAt() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Defect is signed off");
        }
        return defect;
    }

    /** Replaces the assignees, logs every change and notifies the users who were added. */
    private void assign(MaintenanceDefect defect, Set<String> userIds, User actor) {
        Set<User> wanted = new HashSet<>(userRepository.findAllById(userIds));
        if (wanted.size() != userIds.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown user");
        }
        Set<String> members = memberships.memberIds(wanted);
        Set<String> before = ids(defect.getAssignees());
        // deleted users may stay assigned (the defect keeps its history) but cannot be newly assigned
        if (wanted.stream().anyMatch(user -> !members.contains(user.getId()) && !before.contains(user.getId()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown user");
        }
        Set<String> after = ids(wanted);
        defect.getAssignees().stream().filter(user -> !after.contains(user.getId())).toList().forEach(removed -> {
            defect.getAssignees().remove(removed);
            log(defect, DefectEventAction.UNASSIGNED, actor, removed, null);
            notificationService.defectUnassigned(defect, removed);
        });
        wanted.stream().filter(user -> !before.contains(user.getId())).sorted(Comparator.comparing(User::getUsername)).forEach(added -> {
            defect.getAssignees().add(added);
            log(defect, DefectEventAction.ASSIGNED, actor, added, null);
            notificationService.defectAssigned(defect, added, actor);
        });
    }

    private void log(MaintenanceDefect defect, DefectEventAction action, User actor, User subject, String content) {
        MaintenanceDefectEvent event = new MaintenanceDefectEvent();
        event.setDefect(defect);
        event.setAction(action);
        event.setActor(actor);
        event.setSubject(subject);
        event.setContent(content);
        eventRepository.save(event);
    }

    private static Set<String> ids(Collection<User> users) {
        return users.stream().map(User::getId).collect(Collectors.toSet());
    }

    private static String summary(MaintenanceDefect defect) {
        return defect.getTitle() + '\u0000' + defect.getDescription() + '\u0000' + defect.getPriority() + '\u0000'
                + (defect.getClassification() == null ? "" : defect.getClassification().getId());
    }

    private static Stream<User> people(MaintenanceDefect defect) {
        return Stream.concat(Stream.of(defect.getReportedBy(), defect.getDoneBy(), defect.getSignedBy()), defect.getAssignees().stream());
    }

    private static boolean isAssigned(MaintenanceDefect defect, UserDetailsImpl currentUser) {
        return defect.getAssignees().stream().anyMatch(user -> MaintenanceAccess.isSameUser(user, currentUser));
    }

    private boolean isEditable(MaintenanceDefect defect, UserDetailsImpl currentUser) {
        return defect.getSignedAt() == null && (MaintenanceAccess.isSameUser(defect.getReportedBy(), currentUser)
                || isAssigned(defect, currentUser) || access.canManage(currentUser));
    }

    private boolean isDeletable(MaintenanceDefect defect, UserDetailsImpl currentUser) {
        return access.canManage(currentUser) || (defect.getSignedAt() == null && MaintenanceAccess.isSameUser(defect.getReportedBy(), currentUser));
    }

    private boolean isCommentDeletable(MaintenanceDefectEvent event, UserDetailsImpl currentUser) {
        return event.getAction() == DefectEventAction.COMMENTED && event.getDefect().getSignedAt() == null
                && (MaintenanceAccess.isSameUser(event.getActor(), currentUser) || access.canManage(currentUser));
    }

    private void apply(MaintenanceDefect defect, DefectRequest request) {
        defect.setTitle(request.title().strip());
        defect.setDescription(MaintenanceTaskService.blankToNull(request.description()));
        defect.setPriority(request.priority());
        defect.setClassification(classifications.find(request.classificationId()));
    }

    private DefectDetail toDetail(MaintenanceDefect defect, UserDetailsImpl currentUser) {
        List<MaintenanceDefectEvent> events = eventRepository.findAllByDefectOrderByCreatedAtAscIdAsc(defect);
        List<MaintenanceMaterialUsage> materials = materialService.lines(Target.of(defect));
        List<MaintenanceDefectPhoto> photos = photoRepository.findAllByDefectOrderByUploadedAtAscIdAsc(defect);
        Names names = access.names(Stream.of(people(defect),
                events.stream().flatMap(event -> Stream.of(event.getActor(), event.getSubject())),
                materials.stream().map(MaintenanceMaterialUsage::getUsedBy), photos.stream().map(MaintenanceDefectPhoto::getUploadedBy))
                .flatMap(stream -> stream).toList());
        long comments = events.stream().filter(event -> event.getAction() == DefectEventAction.COMMENTED).count();
        DefectResponse response = toResponse(defect, taskRepository.findByDefect(defect).orElse(null), comments, names, currentUser);
        return new DefectDetail(response, events.stream()
                .map(event -> new DefectEventResponse(event.getId(), event.getAction(), event.getContent(), names.of(event.getActor()),
                        names.of(event.getSubject()), event.getCreatedAt(), isCommentDeletable(event, currentUser)))
                .toList(),
                materialService.responses(materials, names, currentUser, defect.getSignedAt() != null),
                photos.stream().map(photo -> new DefectPhotoResponse(photo.getId(), photo.getFilename(), photo.getContentType(), photo.getSize(),
                        names.of(photo.getUploadedBy()), photo.getUploadedAt(), isPhotoDeletable(photo, currentUser))).toList(),
                schemas.of(defect.getAircraft()));
    }

    private DefectResponse toResponse(MaintenanceDefect defect, MaintenanceTask task, long commentCount, Names names, UserDetailsImpl currentUser) {
        MaintenanceAircraft aircraft = defect.getAircraft();
        List<Person> assignees = defect.getAssignees().stream().map(names::of).filter(Objects::nonNull)
                .sorted(Comparator.comparing(Person::name, String.CASE_INSENSITIVE_ORDER)).toList();
        return new DefectResponse(defect.getId(), aircraft.getId(), aircraft.getRegistration() + " · " + aircraft.getType(), aircraft.getType(), aircraft.getCategory(),
                defect.getTitle(), defect.getDescription(), defect.getPriority(),
                defect.getClassification() == null ? null : new ClassificationRef(defect.getClassification().getId(), defect.getClassification().getName()),
                defect.getLocation(), defect.getStatus(),
                names.of(defect.getReportedBy()), defect.getReportedAt(), names.of(defect.getDoneBy()), defect.getDoneAt(),
                names.of(defect.getSignedBy()), defect.getSignedAt(), assignees, isAssigned(defect, currentUser), commentCount,
                task == null ? null : new TaskRef(task.getId(), task.getTitle(), task.getStatus()),
                isEditable(defect, currentUser), isDeletable(defect, currentUser), defect.getSignedAt() == null);
    }
}
