package de.ct.manager.schedule.operations;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.achievement.AchievementService;
import de.ct.manager.schedule.achievement.Achievements;
import de.ct.manager.schedule.flightops.FlightOpsService;
import de.ct.manager.schedule.logbook.LogbookChangeAction;
import de.ct.manager.schedule.logbook.LogbookChanges;
import de.ct.manager.schedule.maintenance.AircraftFileService;
import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.maintenance.MaintenanceAccess.Names;
import de.ct.manager.schedule.maintenance.MaintenanceAircraft;
import de.ct.manager.schedule.maintenance.MaintenanceAircraftRepository;
import de.ct.manager.schedule.maintenance.MaintenanceAircraftService;
import de.ct.manager.schedule.maintenance.MaintenanceDefect;
import de.ct.manager.schedule.maintenance.MaintenanceDefectService;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.DefectRef;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.DefectRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import de.ct.manager.schedule.notification.NotificationService;
import de.ct.manager.schedule.operations.OperationsChecklistItemRepository.Progress;
import de.ct.manager.schedule.operations.OperationsDtos.AircraftChecklists;
import de.ct.manager.schedule.operations.OperationsDtos.ChecklistDetail;
import de.ct.manager.schedule.operations.OperationsDtos.ChecklistSummary;
import de.ct.manager.schedule.operations.OperationsDtos.ItemRequest;
import de.ct.manager.schedule.operations.OperationsDtos.ItemResponse;
import de.ct.manager.schedule.operations.OperationsDtos.OverviewResponse;
import de.ct.manager.schedule.operations.OperationsDtos.TemplateDuplicateRequest;
import de.ct.manager.schedule.operations.OperationsDtos.TemplateRequest;
import de.ct.manager.schedule.operations.OperationsDtos.TemplateResponse;
import de.ct.manager.schedule.operations.OperationsDtos.TodayResponse;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.util.ClubClock;
import lombok.extern.slf4j.Slf4j;

/**
 * Checklists for the start and end of operations.
 * <ul>
 * <li>Maintenance and operations administrators maintain one template per aircraft and kind.</li>
 * <li>Every signed in member starts the checklist of today (at most one per aircraft, kind and day; the starter is
 * recorded as initial recorder for good), checks its items as OK or not OK, reports defects to the defect book and
 * finally confirms it complete. If the template asks for approval, it is assigned to the flight instructor of the
 * day or the one chosen, the only one notified then; without one everybody who approves is. Otherwise the checklist is
 * completed.</li>
 * <li>Operations administrators approve submitted checklists, send them back and search the archive. Members only see
 * the checklists of today.</li>
 * </ul>
 */
@Service
@Slf4j
public class OperationsChecklistService {

    private final OperationsChecklistTemplateRepository templateRepository;
    private final OperationsChecklistRepository checklistRepository;
    private final OperationsChecklistItemRepository itemRepository;
    private final MaintenanceAircraftRepository aircraftRepository;
    private final MaintenanceAircraftService aircraftService;
    private final MaintenanceDefectService defectService;
    private final NotificationService notificationService;
    private final MaintenanceAccess access;
    private final OperationsRoles roles;
    private final ClubClock clock;
    private final AchievementService achievements;
    private final LogbookChanges logbookChanges;
    private final AircraftFileService fileService;
    private final FlightOpsService flightOps;

    public OperationsChecklistService(OperationsChecklistTemplateRepository templateRepository, OperationsChecklistRepository checklistRepository,
            OperationsChecklistItemRepository itemRepository, MaintenanceAircraftRepository aircraftRepository,
            MaintenanceAircraftService aircraftService, MaintenanceDefectService defectService, NotificationService notificationService,
            MaintenanceAccess access, ClubClock clock, AchievementService achievements, LogbookChanges logbookChanges,
            AircraftFileService fileService, OperationsRoles roles, FlightOpsService flightOps) {
        this.templateRepository = templateRepository;
        this.checklistRepository = checklistRepository;
        this.itemRepository = itemRepository;
        this.aircraftRepository = aircraftRepository;
        this.aircraftService = aircraftService;
        this.defectService = defectService;
        this.notificationService = notificationService;
        this.access = access;
        this.clock = clock;
        this.achievements = achievements;
        this.logbookChanges = logbookChanges;
        this.fileService = fileService;
        this.roles = roles;
        this.flightOps = flightOps;
    }

    /** The day of the club, see {@link ClubClock}. */
    public LocalDate today() {
        return clock.today();
    }

    // --- rights

    /** Maintenance and operations administrators maintain the templates. */
    public boolean canManageTemplates(UserDetailsImpl currentUser) {
        return access.canManage(currentUser) || access.canManageOperations(currentUser);
    }

    private void requireTemplates(UserDetailsImpl currentUser) {
        if (!canManageTemplates(currentUser)) {
            throw new AccessDeniedException("Maintenance and operations administrators only");
        }
    }

    /** Approving, reopening and the archive: operations administrators and flight instructors ({@link OperationsRoles}). */
    private void requireApproval(UserDetailsImpl currentUser) {
        if (!roles.canApproveChecklists(currentUser)) {
            throw new AccessDeniedException("Operations administrators and flight instructors only");
        }
    }

    // --- overview and templates

    @Transactional(readOnly = true)
    public OverviewResponse getOverview(UserDetailsImpl currentUser) {
        LocalDate today = today();
        Map<String, OperationsChecklistTemplate> templates = templateRepository.findAllBy().stream()
                .collect(Collectors.toMap(template -> key(template.getAircraft(), template.getKind()), Function.identity()));
        List<OperationsChecklist> checklists = checklistRepository.findAllByDate(today).stream()
                .filter(checklist -> !isOutdated(checklist, templates.get(key(checklist.getAircraft(), checklist.getKind()))))
                .toList();
        Map<String, ChecklistSummary> summaries = summaries(checklists).stream()
                .collect(Collectors.toMap(summary -> summary.aircraftId() + ':' + summary.kind(), Function.identity()));
        Map<String, AircraftFileService.Media> media = fileService.media();

        List<AircraftChecklists> aircraft = aircraftRepository.findAll().stream()
                .sorted(Comparator.comparing(MaintenanceAircraft::getRegistration, String.CASE_INSENSITIVE_ORDER))
                .map(found -> new AircraftChecklists(found.getId(), found.getRegistration(), found.getType(), found.getCategory(),
                        toTemplate(templates.get(key(found, ChecklistKind.START))), toTemplate(templates.get(key(found, ChecklistKind.END))),
                        summaries.get(key(found, ChecklistKind.START)), summaries.get(key(found, ChecklistKind.END)),
                        AircraftFileService.of(media, found.getId()).photoId(), AircraftFileService.of(media, found.getId()).manual()))
                .toList();
        return new OverviewResponse(today, aircraft);
    }

    @Transactional(readOnly = true)
    public TemplateResponse getTemplate(String aircraftId, ChecklistKind kind) {
        return templateRepository.findByAircraftAndKind(aircraftService.find(aircraftId), kind)
                .map(OperationsChecklistService::toTemplate)
                .orElseThrow(() -> MaintenanceAccess.notFound("Checklist template"));
    }

    /** Creates or replaces the template; checklists already started keep their items. */
    @Transactional
    public TemplateResponse saveTemplate(String aircraftId, ChecklistKind kind, TemplateRequest request, UserDetailsImpl currentUser) {
        requireTemplates(currentUser);
        MaintenanceAircraft aircraft = aircraftService.find(aircraftId);
        List<String> items = request.items().stream().map(String::strip).filter(text -> !text.isEmpty()).toList();
        if (items.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A checklist needs at least one item");
        }
        Optional<OperationsChecklistTemplate> existing = templateRepository.findByAircraftAndKind(aircraft, kind);
        OperationsChecklistTemplate template = existing.orElseGet(() -> {
            OperationsChecklistTemplate created = new OperationsChecklistTemplate();
            created.setAircraft(aircraft);
            created.setKind(kind);
            return created;
        });
        // a changed checklist is recorded in the logbook of the aircraft (a new one is not)
        List<LogbookChanges.Line> changes = new ArrayList<>();
        if (existing.isPresent()) {
            changes.addAll(LogbookChanges.itemChanges(List.copyOf(template.getItems()), items));
            if (request.approvalRequired() != null && request.approvalRequired() != template.isApprovalRequired()) {
                changes.add(new LogbookChanges.Line(LogbookChanges.APPROVAL_REQUIRED, String.valueOf(template.isApprovalRequired()),
                        String.valueOf(request.approvalRequired())));
            }
        }
        template.getItems().clear();
        template.getItems().addAll(items);
        if (request.approvalRequired() != null) {
            template.setApprovalRequired(request.approvalRequired());
        }
        template.setUpdatedAt(Instant.now());
        OperationsChecklistTemplate saved = templateRepository.save(template);
        if (!changes.isEmpty()) {
            logbookChanges.record(aircraft, LogbookChangeAction.CHECKLIST_CHANGED, kind.name(), changes, access.currentUser(currentUser));
        }
        log.info("User {} saved the {} checklist of {}", currentUser.getUsername(), kind, aircraft.getRegistration());
        return toTemplate(saved);
    }

    /**
     * Copies a template (items and whether it needs approval) to another aircraft/equipment or to the other kind.
     * The target must not have a template yet ({@code 409}), so a copy never replaces one; the source is only read.
     */
    @Transactional
    public TemplateResponse duplicateTemplate(String aircraftId, ChecklistKind kind, TemplateDuplicateRequest request, UserDetailsImpl currentUser) {
        requireTemplates(currentUser);
        MaintenanceAircraft aircraft = aircraftService.find(aircraftId);
        OperationsChecklistTemplate original = templateRepository.findByAircraftAndKind(aircraft, kind)
                .orElseThrow(() -> MaintenanceAccess.notFound("Checklist template"));
        MaintenanceAircraft target = aircraftRepository.findById(request.aircraftId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown aircraft"));
        if (target.getId().equals(aircraft.getId()) && request.kind() == kind) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A checklist cannot be copied onto itself");
        }
        if (templateRepository.findByAircraftAndKind(target, request.kind()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The target already has such a checklist");
        }
        OperationsChecklistTemplate copy = new OperationsChecklistTemplate();
        copy.setAircraft(target);
        copy.setKind(request.kind());
        copy.getItems().addAll(original.getItems());
        copy.setApprovalRequired(original.isApprovalRequired());
        OperationsChecklistTemplate saved = templateRepository.save(copy);
        log.info("User {} copied the {} checklist of {} to the {} checklist of {}", currentUser.getUsername(), kind, aircraft.getRegistration(),
                request.kind(), target.getRegistration());
        return toTemplate(saved);
    }

    @Transactional
    public void deleteTemplate(String aircraftId, ChecklistKind kind, UserDetailsImpl currentUser) {
        requireTemplates(currentUser);
        MaintenanceAircraft aircraft = aircraftService.find(aircraftId);
        OperationsChecklistTemplate template = templateRepository.findByAircraftAndKind(aircraft, kind)
                .orElseThrow(() -> MaintenanceAccess.notFound("Checklist template"));
        logbookChanges.record(aircraft, LogbookChangeAction.CHECKLIST_DELETED, kind.name(),
                template.getItems().stream().map(text -> LogbookChanges.Line.removed(LogbookChanges.ITEM, text)).toList(),
                access.currentUser(currentUser));
        templateRepository.delete(template);
        log.info("User {} deleted the {} checklist of {}", currentUser.getUsername(), kind, aircraft.getRegistration());
    }

    // --- the checklist of today

    /** Opening the checklist of today discards it if it is outdated (see {@link #isOutdated}). */
    @Transactional
    public TodayResponse getToday(String aircraftId, ChecklistKind kind, UserDetailsImpl currentUser) {
        MaintenanceAircraft aircraft = aircraftService.find(aircraftId);
        LocalDate today = today();
        OperationsChecklistTemplate template = templateRepository.findByAircraftAndKind(aircraft, kind).orElse(null);
        ChecklistDetail checklist = findCurrent(aircraft, kind, today, template, currentUser)
                .map(found -> toDetail(found, currentUser)).orElse(null);
        List<String> templateItems = template == null ? null : List.copyOf(template.getItems());
        return new TodayResponse(aircraft.getId(), aircraft.getRegistration(), aircraft.getType(), kind, today, templateItems,
                template != null && template.isApprovalRequired(), checklist);
    }

    /**
     * A checklist of today still in progress whose template was deleted and created anew is outdated: it no longer belongs
     * to the checklist that hangs on the aircraft. Submitted and approved checklists are records and never outdated, nor
     * is one whose template was only changed (that keeps the template) or deleted without a new one.
     */
    static boolean isOutdated(OperationsChecklist checklist, OperationsChecklistTemplate current) {
        return checklist.getStatus() == ChecklistStatus.IN_PROGRESS && current != null
                && (checklist.getTemplate() == null || !checklist.getTemplate().getId().equals(current.getId()));
    }

    /** The checklist of today, after discarding an outdated one; until it is opened, an outdated one stays in the archive. */
    private Optional<OperationsChecklist> findCurrent(MaintenanceAircraft aircraft, ChecklistKind kind, LocalDate today,
            OperationsChecklistTemplate template, UserDetailsImpl currentUser) {
        return checklistRepository.findByAircraftAndKindAndDate(aircraft, kind, today).filter(found -> {
            if (!isOutdated(found, template)) {
                return true;
            }
            // what was checked so far stays in the logbook
            logbookChanges.record(aircraft, LogbookChangeAction.CHECKLIST_DISCARDED, kind.name(),
                    itemRepository.findAllByChecklistOrderByPosition(found).stream()
                            .map(item -> new LogbookChanges.Line(LogbookChanges.ITEM, item.getText(),
                                    item.getResult() == null ? null : item.getResult().name()))
                            .toList(),
                    access.currentUser(currentUser));
            checklistRepository.delete(found);
            checklistRepository.flush();
            log.info("User {} opened the outdated {} checklist of {} on {}, it was discarded", currentUser.getUsername(), kind,
                    aircraft.getRegistration(), today);
            return false;
        });
    }

    /**
     * Checks an item of the checklist of today by its position. There is no explicit start: the first item filled in
     * creates the checklist from the template (in progress from then on, the caller its initial recorder), so a checklist
     * nobody has touched stays "not started". Filling in nothing (no result, no comment) creates none ({@code 400}).
     */
    @Transactional
    public ChecklistDetail checkTodayItem(String aircraftId, ChecklistKind kind, int position, ItemRequest request, UserDetailsImpl currentUser) {
        boolean nothing = request.result() == null && blankToNull(request.comment()) == null;
        OperationsChecklist checklist = today(aircraftId, kind, !nothing, currentUser);
        return checkItem(checklist.getId(), itemAt(checklist, position).getId(), request, currentUser);
    }

    /** Reports a defect from an item of the checklist of today by its position; like checking it, it may create the checklist. */
    @Transactional
    public ChecklistDetail reportTodayDefect(String aircraftId, ChecklistKind kind, int position, DefectRequest request, UserDetailsImpl currentUser) {
        OperationsChecklist checklist = today(aircraftId, kind, true, currentUser);
        return reportDefect(checklist.getId(), itemAt(checklist, position).getId(), request, currentUser);
    }

    /** The checklist of today, created from the template if there is none yet and {@code create} is set (else {@code 400}). */
    private OperationsChecklist today(String aircraftId, ChecklistKind kind, boolean create, UserDetailsImpl currentUser) {
        MaintenanceAircraft aircraft = aircraftService.find(aircraftId);
        LocalDate today = today();
        OperationsChecklistTemplate template = templateRepository.findByAircraftAndKind(aircraft, kind)
                .orElseThrow(() -> MaintenanceAccess.notFound("Checklist template"));
        Optional<OperationsChecklist> current = findCurrent(aircraft, kind, today, template, currentUser);
        if (current.isPresent()) {
            return current.get();
        }
        if (!create) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nothing to fill in");
        }
        OperationsChecklist checklist = new OperationsChecklist();
        checklist.setAircraft(aircraft);
        checklist.setKind(kind);
        checklist.setDate(today);
        checklist.setTemplate(template);
        checklist.setApprovalRequired(template.isApprovalRequired());
        checklist.setCreatedBy(access.currentUser(currentUser));
        try {
            checklist = checklistRepository.saveAndFlush(checklist);
        } catch (DataIntegrityViolationException e) {
            // somebody else filled in the first item at the same moment: the page loads theirs
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The checklist of today has already been started");
        }
        List<OperationsChecklistItem> items = new ArrayList<>();
        for (String text : template.getItems()) {
            OperationsChecklistItem item = new OperationsChecklistItem();
            item.setChecklist(checklist);
            item.setPosition(items.size());
            item.setText(text);
            items.add(item);
        }
        itemRepository.saveAllAndFlush(items);
        log.info("User {} started the {} checklist of {} on {}", currentUser.getUsername(), kind, aircraft.getRegistration(), today);
        return checklist;
    }

    private OperationsChecklistItem itemAt(OperationsChecklist checklist, int position) {
        return itemRepository.findAllByChecklistOrderByPosition(checklist).stream()
                .filter(item -> item.getPosition() == position).findFirst()
                .orElseThrow(() -> MaintenanceAccess.notFound("Checklist item"));
    }

    @Transactional(readOnly = true)
    public ChecklistDetail getChecklist(String id, UserDetailsImpl currentUser) {
        OperationsChecklist checklist = find(id);
        if (!checklist.getDate().equals(today())) {
            requireApproval(currentUser);
        }
        return toDetail(checklist, currentUser);
    }

    /** Checks (OK / NOT_OK) or unchecks an item; whoever does it is recorded with the item. */
    @Transactional
    public ChecklistDetail checkItem(String id, String itemId, ItemRequest request, UserDetailsImpl currentUser) {
        OperationsChecklist checklist = findEditable(id);
        OperationsChecklistItem item = findItem(checklist, itemId);
        if (request.result() == null && item.getDefect() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An item with a reported defect stays not OK");
        }
        if (request.result() == ChecklistItemResult.OK && item.getDefect() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An item with a reported defect stays not OK");
        }
        item.setResult(request.result());
        item.setComment(blankToNull(request.comment()));
        item.setCheckedBy(request.result() == null ? null : access.currentUser(currentUser));
        item.setCheckedAt(request.result() == null ? null : Instant.now());
        itemRepository.save(item);
        return toDetail(checklist, currentUser);
    }

    /** Reports a defect of the aircraft to the defect book from an item, which is checked as not OK. */
    @Transactional
    public ChecklistDetail reportDefect(String id, String itemId, DefectRequest request, UserDetailsImpl currentUser) {
        OperationsChecklist checklist = findEditable(id);
        OperationsChecklistItem item = findItem(checklist, itemId);
        if (item.getDefect() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A defect has already been reported for this item");
        }
        if (request.assigneeIds() != null && !request.assigneeIds().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Defects are assigned in the defect book");
        }
        MaintenanceDefect defect = defectService.report(checklist.getAircraft(), request, currentUser);
        item.setDefect(defect);
        item.setResult(ChecklistItemResult.NOT_OK);
        item.setCheckedBy(access.currentUser(currentUser));
        item.setCheckedAt(Instant.now());
        itemRepository.save(item);
        return toDetail(checklist, currentUser);
    }

    /**
     * Confirms the checklist complete (every item checked). If its template asks for approval it is assigned to the
     * flight instructor chosen ({@code instructorId}) or else the one of the flight operations of the day: only they are
     * notified, though everybody who approves still can. Without either all of these are. No approval: it is completed.
     */
    @Transactional
    public ChecklistDetail submit(String id, String instructorId, UserDetailsImpl currentUser) {
        OperationsChecklist checklist = findEditable(id);
        List<User> instructors = roles.usersWith(OperationsRole.FLIGHT_INSTRUCTOR);
        User chosen = blankToNull(instructorId) == null ? null : instructors.stream().filter(user -> user.getId().equals(instructorId)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown flight instructor"));
        if (itemRepository.findAllByChecklistOrderByPosition(checklist).stream().anyMatch(item -> item.getResult() == null)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Every item has to be checked first");
        }
        User actor = access.currentUser(currentUser);
        if (checklist.getTemplate() != null) {
            // the template may have been changed since the checklist was started
            checklist.setApprovalRequired(checklist.getTemplate().isApprovalRequired());
        }
        checklist.setStatus(checklist.isApprovalRequired() ? ChecklistStatus.SUBMITTED : ChecklistStatus.COMPLETED);
        checklist.setSubmittedBy(actor);
        checklist.setSubmittedAt(Instant.now());
        if (checklist.isApprovalRequired()) {
            checklist.setInstructor(chosen != null ? chosen : flightOps.instructor(checklist.getDate()));
        }
        checklistRepository.save(checklist);
        if (checklist.isApprovalRequired()) {
            notificationService.checklistSubmitted(checklist, actor, instructors);
        }
        achievements.award(actor, Achievements.CHECKLIST_SUBMITTED);
        log.info("User {} submitted the {} checklist of {} on {}", currentUser.getUsername(), checklist.getKind(),
                checklist.getAircraft().getRegistration(), checklist.getDate());
        return toDetail(checklist, currentUser);
    }

    @Transactional
    public ChecklistDetail approve(String id, UserDetailsImpl currentUser) {
        requireApproval(currentUser);
        OperationsChecklist checklist = find(id);
        if (checklist.getStatus() != ChecklistStatus.SUBMITTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only submitted checklists can be approved");
        }
        checklist.setStatus(ChecklistStatus.APPROVED);
        checklist.setApprovedBy(access.currentUser(currentUser));
        achievements.award(checklist.getApprovedBy(), Achievements.CHECKLIST_APPROVED);
        checklist.setApprovedAt(Instant.now());
        checklistRepository.save(checklist);
        notificationService.checklistDone(checklist);
        log.info("User {} approved the {} checklist of {} on {}", currentUser.getUsername(), checklist.getKind(),
                checklist.getAircraft().getRegistration(), checklist.getDate());
        return toDetail(checklist, currentUser);
    }

    /** Sends a submitted, approved or completed checklist of today back to be filled in again. */
    @Transactional
    public ChecklistDetail reopen(String id, UserDetailsImpl currentUser) {
        requireApproval(currentUser);
        OperationsChecklist checklist = find(id);
        if (!isReopenable(checklist, currentUser)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only submitted, approved or completed checklists of today can be reopened");
        }
        checklist.setStatus(ChecklistStatus.IN_PROGRESS);
        if (checklist.getTemplate() != null) {
            checklist.setApprovalRequired(checklist.getTemplate().isApprovalRequired());
        }
        checklist.setSubmittedBy(null);
        checklist.setSubmittedAt(null);
        checklist.setInstructor(null);
        checklist.setApprovedBy(null);
        checklist.setApprovedAt(null);
        checklistRepository.save(checklist);
        notificationService.checklistReopened(checklist);
        return toDetail(checklist, currentUser);
    }

    // --- archive

    @Transactional(readOnly = true)
    public Page<ChecklistSummary> search(String aircraftId, ChecklistKind kind, ChecklistStatus status, LocalDate from, LocalDate to,
            String search, Pageable pageable, UserDetailsImpl currentUser) {
        requireApproval(currentUser);
        String pattern = search == null || search.isBlank() ? null : '%' + search.strip().toLowerCase() + '%';
        Page<OperationsChecklist> page = checklistRepository.search(blankToNull(aircraftId), kind, status, from, to, pattern, pageable);
        Map<String, ChecklistSummary> summaries = summaries(page.getContent()).stream()
                .collect(Collectors.toMap(ChecklistSummary::id, Function.identity()));
        return page.map(checklist -> summaries.get(checklist.getId()));
    }

    // --- helpers

    private OperationsChecklist find(String id) {
        return checklistRepository.findById(id).orElseThrow(() -> MaintenanceAccess.notFound("Checklist"));
    }

    /** Only the checklist of today is filled in, and only until it is submitted. */
    private OperationsChecklist findEditable(String id) {
        OperationsChecklist checklist = find(id);
        if (!isEditable(checklist)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only the checklist of today can be filled in until it is submitted");
        }
        return checklist;
    }

    private OperationsChecklistItem findItem(OperationsChecklist checklist, String itemId) {
        return itemRepository.findById(itemId)
                .filter(item -> item.getChecklist().getId().equals(checklist.getId()))
                .orElseThrow(() -> MaintenanceAccess.notFound("Checklist item"));
    }

    private boolean isEditable(OperationsChecklist checklist) {
        return checklist.getStatus() == ChecklistStatus.IN_PROGRESS && checklist.getDate().equals(today());
    }

    private boolean isReopenable(OperationsChecklist checklist, UserDetailsImpl currentUser) {
        return checklist.getStatus() != ChecklistStatus.IN_PROGRESS && checklist.getDate().equals(today()) && roles.canApproveChecklists(currentUser);
    }

    private static String key(MaintenanceAircraft aircraft, ChecklistKind kind) {
        return aircraft.getId() + ':' + kind;
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static TemplateResponse toTemplate(OperationsChecklistTemplate template) {
        return template == null ? null : new TemplateResponse(template.getId(), template.getAircraft().getId(), template.getKind(),
                List.copyOf(template.getItems()), template.isApprovalRequired(), template.getUpdatedAt());
    }

    private List<ChecklistSummary> summaries(List<OperationsChecklist> checklists) {
        if (checklists.isEmpty()) {
            return List.of();
        }
        Map<String, Progress> progress = itemRepository.progressOf(checklists).stream()
                .collect(Collectors.toMap(Progress::getChecklistId, Function.identity()));
        Names names = access.names(checklists.stream().flatMap(OperationsChecklistService::people).toList());
        return checklists.stream().map(checklist -> toSummary(checklist, progress.get(checklist.getId()), names)).toList();
    }

    private static Stream<User> people(OperationsChecklist checklist) {
        return Stream.of(checklist.getCreatedBy(), checklist.getSubmittedBy(), checklist.getInstructor(), checklist.getApprovedBy());
    }

    private static ChecklistSummary toSummary(OperationsChecklist checklist, Progress progress, Names names) {
        MaintenanceAircraft aircraft = checklist.getAircraft();
        return new ChecklistSummary(checklist.getId(), aircraft.getId(), aircraft.getRegistration(), aircraft.getType(), checklist.getKind(),
                checklist.getDate(), checklist.getStatus(), checklist.isApprovalRequired(), names.of(checklist.getCreatedBy()), checklist.getCreatedAt(),
                names.of(checklist.getSubmittedBy()), checklist.getSubmittedAt(), names.of(checklist.getInstructor()),
                names.of(checklist.getApprovedBy()), checklist.getApprovedAt(),
                progress == null ? 0 : progress.getTotal(), progress == null ? 0 : progress.getChecked(), progress == null ? 0 : progress.getNotOk());
    }

    private ChecklistDetail toDetail(OperationsChecklist checklist, UserDetailsImpl currentUser) {
        List<OperationsChecklistItem> items = itemRepository.findAllByChecklistOrderByPosition(checklist);
        Names names = access.names(Stream.concat(people(checklist), items.stream().map(OperationsChecklistItem::getCheckedBy)).toList());
        long checked = items.stream().filter(item -> item.getResult() != null).count();
        long notOk = items.stream().filter(item -> item.getResult() == ChecklistItemResult.NOT_OK).count();
        ChecklistSummary summary = new ChecklistSummary(checklist.getId(), checklist.getAircraft().getId(), checklist.getAircraft().getRegistration(),
                checklist.getAircraft().getType(), checklist.getKind(), checklist.getDate(), checklist.getStatus(), checklist.isApprovalRequired(),
                names.of(checklist.getCreatedBy()),
                checklist.getCreatedAt(), names.of(checklist.getSubmittedBy()), checklist.getSubmittedAt(), names.of(checklist.getInstructor()),
                names.of(checklist.getApprovedBy()), checklist.getApprovedAt(), items.size(), checked, notOk);
        boolean editable = isEditable(checklist);
        // as when it is confirmed: the template may have been changed meanwhile
        boolean assignable = editable && (checklist.getTemplate() == null ? checklist.isApprovalRequired() : checklist.getTemplate().isApprovalRequired());
        List<Person> instructors = assignable ? roles.people(OperationsRole.FLIGHT_INSTRUCTOR) : List.of();
        User dayInstructor = instructors.isEmpty() ? null : flightOps.instructor(checklist.getDate());
        return new ChecklistDetail(summary,
                items.stream().map(item -> new ItemResponse(item.getId(), item.getPosition(), item.getText(), item.getResult(), item.getComment(),
                        names.of(item.getCheckedBy()), item.getCheckedAt(),
                        item.getDefect() == null ? null : new DefectRef(item.getDefect().getId(), item.getDefect().getTitle(), item.getDefect().getStatus())))
                        .toList(),
                editable, editable && checked == items.size(),
                checklist.getStatus() == ChecklistStatus.SUBMITTED && roles.canApproveChecklists(currentUser),
                isReopenable(checklist, currentUser),
                dayInstructor == null ? null : instructors.stream().filter(person -> person.id().equals(dayInstructor.getId())).findFirst().orElse(null), instructors);
    }
}
