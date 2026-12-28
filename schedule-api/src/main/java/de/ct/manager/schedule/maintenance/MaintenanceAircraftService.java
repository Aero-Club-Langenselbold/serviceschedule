package de.ct.manager.schedule.maintenance;

import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.achievement.AchievementService;
import de.ct.manager.schedule.achievement.Achievements;
import de.ct.manager.schedule.logbook.LogbookEntryRepository;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.AircraftRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.AircraftResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.AircraftSchema;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.AircraftTypeResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.ImportResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.TemplateImportRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.WorkshopSlotResponse;
import de.ct.manager.schedule.maintenance.MaintenanceTaskRepository.UnscheduledCounts;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.util.ClubClock;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class MaintenanceAircraftService {

    private final MaintenanceAircraftRepository aircraftRepository;
    private final MaintenanceTemplateRepository templateRepository;
    private final MaintenanceTaskRepository taskRepository;
    private final MaintenanceDefectRepository defectRepository;
    private final MaintenanceWorkshopSlotRepository slotRepository;
    private final MaintenanceWorkshopService workshopService;
    private final LogbookEntryRepository logbookEntryRepository;
    private final MaintenanceAccess access;
    private final AchievementService achievements;
    private final ClubClock clock;
    private final AircraftFileService fileService;
    private final AircraftSchemaService schemaService;
    private final TemplatePrerequisites templatePrerequisites;

    public MaintenanceAircraftService(MaintenanceAircraftRepository aircraftRepository, MaintenanceTemplateRepository templateRepository,
            MaintenanceTaskRepository taskRepository, MaintenanceDefectRepository defectRepository,
            MaintenanceWorkshopSlotRepository slotRepository, MaintenanceWorkshopService workshopService,
            LogbookEntryRepository logbookEntryRepository, MaintenanceAccess access, AchievementService achievements, ClubClock clock,
            AircraftFileService fileService, AircraftSchemaService schemaService, TemplatePrerequisites templatePrerequisites) {
        this.templatePrerequisites = templatePrerequisites;
        this.aircraftRepository = aircraftRepository;
        this.templateRepository = templateRepository;
        this.taskRepository = taskRepository;
        this.defectRepository = defectRepository;
        this.slotRepository = slotRepository;
        this.workshopService = workshopService;
        this.logbookEntryRepository = logbookEntryRepository;
        this.access = access;
        this.achievements = achievements;
        this.clock = clock;
        this.fileService = fileService;
        this.schemaService = schemaService;
    }

    @Transactional(readOnly = true)
    public List<AircraftResponse> getAircraft() {
        Map<String, Long> unscheduled = taskRepository.countUnscheduledByAircraft().stream()
                .collect(Collectors.toMap(UnscheduledCounts::getAircraftId, UnscheduledCounts::getTotal));
        Map<String, Long> openDefects = defectRepository.countOpenByAircraft().stream()
                .collect(Collectors.toMap(MaintenanceDefectRepository.OpenDefectCounts::getAircraftId, MaintenanceDefectRepository.OpenDefectCounts::getTotal));
        Map<String, WorkshopSlotResponse> workshops = currentOrNextWorkshops();
        Map<String, AircraftFileService.Media> media = fileService.media();
        Map<String, AircraftSchema> schemas = schemaService.all();

        return aircraftRepository.findAllByOrderByCategoryAscTypeAscRegistrationAsc().stream()
                .map(aircraft -> toResponse(aircraft, workshops.get(aircraft.getId()), unscheduled.getOrDefault(aircraft.getId(), 0L),
                        openDefects.getOrDefault(aircraft.getId(), 0L), AircraftFileService.of(media, aircraft.getId()),
                        schemas.get(aircraft.getId())))
                .toList();
    }

    /** Per aircraft the workshop period running today or else the next one; past periods are ignored. */
    private Map<String, WorkshopSlotResponse> currentOrNextWorkshops() {
        LocalDate today = clock.today();
        Map<String, MaintenanceWorkshopService.Progress> progress = workshopService.progressBySlot();
        return slotRepository.findAllByOrderByStartDateAscEndDateAsc().stream()
                .filter(slot -> !slot.getEndDate().isBefore(today))
                .collect(Collectors.toMap(slot -> slot.getAircraft().getId(),
                        slot -> MaintenanceWorkshopService.toResponse(slot, progress.get(slot.getId())), (first, second) -> first));
    }

    @Transactional(readOnly = true)
    public AircraftResponse getAircraft(String id) {
        return getAircraft().stream().filter(aircraft -> aircraft.id().equals(id)).findFirst()
                .orElseThrow(() -> MaintenanceAccess.notFound("Aircraft"));
    }

    @Transactional(readOnly = true)
    /** The types in use with their category (the same type name may appear in several categories). */
    public List<AircraftTypeResponse> getTypes() {
        return aircraftRepository.findAllTypes().stream()
                .map(row -> new AircraftTypeResponse((EquipmentCategory) row[0], (String) row[1]))
                .toList();
    }

    @Transactional
    public AircraftResponse create(AircraftRequest request, UserDetailsImpl currentUser) {
        String registration = request.registration().strip();
        if (aircraftRepository.existsByRegistrationIgnoreCase(registration)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Registration already exists");
        }
        MaintenanceAircraft aircraft = new MaintenanceAircraft();
        apply(aircraft, request);
        MaintenanceAircraft saved = aircraftRepository.save(aircraft);
        log.info("User {} created aircraft {}", currentUser.getUsername(), saved.getRegistration());
        return toResponse(saved, null, 0, 0, AircraftFileService.Media.NONE, null);
    }

    @Transactional
    public AircraftResponse update(String id, AircraftRequest request, UserDetailsImpl currentUser) {
        MaintenanceAircraft aircraft = find(id);
        if (aircraftRepository.existsByRegistrationIgnoreCaseAndIdNot(request.registration().strip(), id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Registration already exists");
        }
        apply(aircraft, request);
        if (aircraft.getCategory() != EquipmentCategory.AIRCRAFT) {
            // only aircraft are drawn: the locations of its defects stay, only the drawing goes
            schemaService.deleteOf(aircraft);
        }
        aircraftRepository.save(aircraft);
        log.info("User {} updated aircraft {}", currentUser.getUsername(), aircraft.getRegistration());
        return getAircraft(id);
    }

    /** Removes the aircraft together with its tasks, defects and logbook (cascaded by the database). */
    @Transactional
    public void delete(String id, UserDetailsImpl currentUser) {
        MaintenanceAircraft aircraft = find(id);
        // the logbook goes first: its links to the defects of the aircraft would otherwise block deleting them in the test schema
        logbookEntryRepository.deleteByAircraftId(aircraft.getId());
        aircraftRepository.delete(aircraft);
        log.info("User {} deleted aircraft {}", currentUser.getUsername(), aircraft.getRegistration());
    }

    /**
     * Creates a task from each chosen template on the board of the workshop visit. Templates must apply to the aircraft;
     * templates that already have a task on that board are skipped. The tasks take over the order of the templates.
     */
    @Transactional
    public ImportResponse importTemplates(String id, TemplateImportRequest request, UserDetailsImpl currentUser) {
        MaintenanceAircraft aircraft = find(id);
        MaintenanceWorkshopSlot slot = workshopService.resolve(aircraft, request.workshopId());
        List<String> existing = slot == null ? taskRepository.findUnscheduledTemplateIdsByAircraft(aircraft) : taskRepository.findTemplateIdsByWorkshopSlot(slot);
        Set<String> chosen = new LinkedHashSet<>(request.templateIds());
        List<MaintenanceTemplate> templates = templateRepository.findAllByIdInAndScope(chosen, BoardScope.EQUIPMENT);
        if (templates.size() != chosen.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown template");
        }
        if (templates.stream().anyMatch(template -> !template.appliesTo(aircraft))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Template does not apply to the aircraft type");
        }
        var actor = access.currentUser(currentUser);

        List<MaintenanceTask> tasks = templates.stream()
                .filter(template -> !existing.contains(template.getId()))
                .map(template -> {
                    MaintenanceTask task = TaskWorkflow.fromTemplate(template, actor);
                    task.setAircraft(aircraft);
                    task.setWorkshopSlot(slot);
                    return task;
                })
                .toList();
        taskRepository.saveAll(tasks);
        if (!tasks.isEmpty()) {
            templatePrerequisites.order(taskRepository.findBoard(aircraft, slot), tasks.stream().map(MaintenanceTask::getId).collect(Collectors.toSet()));
            achievements.award(actor, Achievements.TASK_CREATED);
        }
        log.info("User {} created {} tasks from templates for {}", currentUser.getUsername(), tasks.size(), aircraft.getRegistration());
        return new ImportResponse(tasks.size());
    }

    public MaintenanceAircraft find(String id) {
        return aircraftRepository.findById(id).orElseThrow(() -> MaintenanceAccess.notFound("Aircraft"));
    }

    private static void apply(MaintenanceAircraft aircraft, AircraftRequest request) {
        aircraft.setCategory(request.category());
        aircraft.setType(request.type().strip());
        aircraft.setRegistration(request.registration().strip());
    }

    private static AircraftResponse toResponse(MaintenanceAircraft aircraft, WorkshopSlotResponse workshop, long unscheduledTasks, long openDefects,
            AircraftFileService.Media media, AircraftSchema schema) {
        return new AircraftResponse(aircraft.getId(), aircraft.getCategory(), aircraft.getType(), aircraft.getRegistration(), workshop, unscheduledTasks, openDefects,
                media.photoId(), media.manual(), schema);
    }
}
