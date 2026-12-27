package de.ct.manager.schedule.winch;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.achievement.AchievementService;
import de.ct.manager.schedule.achievement.Achievements;
import de.ct.manager.schedule.maintenance.InventoryCounting;
import de.ct.manager.schedule.maintenance.InventoryHistoryAction;
import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.maintenance.MaintenanceInventoryItem;
import de.ct.manager.schedule.maintenance.MaintenanceInventoryItemRepository;
import de.ct.manager.schedule.maintenance.MaintenanceInventoryService;
import de.ct.manager.schedule.maintenance.MaintenanceAircraftRepository;
import de.ct.manager.schedule.maintenance.MaintenanceAircraft;
import de.ct.manager.schedule.maintenance.MaintenanceAccess.Names;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import de.ct.manager.schedule.flightops.FlightOpsChannels;
import de.ct.manager.schedule.flightops.FlightOpsService;
import de.ct.manager.schedule.flightops.RopePlaces;
import de.ct.manager.schedule.operations.OperationsDirection;
import de.ct.manager.schedule.operations.OperationsDirectionRepository;
import de.ct.manager.schedule.operations.OperationsDirectionRopeRepository;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.RopePlace;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.util.ClubClock;
import de.ct.manager.schedule.util.PhotoUpload;
import de.ct.manager.schedule.winch.WinchDtos.DirectionRef;
import de.ct.manager.schedule.winch.WinchDtos.DirectionResponse;
import de.ct.manager.schedule.winch.WinchDtos.AircraftRef;
import de.ct.manager.schedule.winch.WinchDtos.LogbookTextResponse;
import de.ct.manager.schedule.winch.WinchDtos.ServiceRef;
import de.ct.manager.schedule.service.ServiceRepository;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.ModuleAccess;
import de.ct.manager.schedule.winch.WinchDtos.AnswerRequest;
import de.ct.manager.schedule.winch.WinchDtos.AnswerResponse;
import de.ct.manager.schedule.winch.WinchDtos.DayDetail;
import de.ct.manager.schedule.winch.WinchDtos.IncidentRequest;
import de.ct.manager.schedule.winch.WinchDtos.IncidentResponse;
import de.ct.manager.schedule.winch.WinchDtos.IncidentTypeRef;
import de.ct.manager.schedule.winch.WinchDtos.ItemRef;
import de.ct.manager.schedule.winch.WinchDtos.MaterialRequest;
import de.ct.manager.schedule.winch.WinchDtos.MaterialResponse;
import de.ct.manager.schedule.winch.WinchDtos.OptionRef;
import de.ct.manager.schedule.winch.WinchDtos.OptionResponse;
import de.ct.manager.schedule.winch.WinchDtos.PhotoResponse;
import de.ct.manager.schedule.winch.WinchDtos.QuestionRequest;
import de.ct.manager.schedule.winch.WinchDtos.QuestionResponse;
import de.ct.manager.schedule.winch.WinchDtos.RemarkRequest;
import de.ct.manager.schedule.winch.WinchDtos.RemarkResponse;
import de.ct.manager.schedule.winch.WinchDtos.RopeEntries;
import de.ct.manager.schedule.winch.WinchDtos.SettingsResponse;
import de.ct.manager.schedule.winch.WinchTrainingDtos.TrainingRequest;
import de.ct.manager.schedule.winch.WinchTrainingDtos.TrainingResponse;
import de.ct.manager.schedule.winch.WinchTrainingDtos.TrainingSection;
import lombok.extern.slf4j.Slf4j;

/**
 * The winch book ("Windenbuch") of the club's winch.
 * <ul>
 * <li>Winch book administrators (maintenance or operations administrators, {@link MaintenanceAccess#canManageWinch})
 * define the ropes of the winch and the kinds of incidents. Options referenced by entries are only deactivated when
 * removed, so the book keeps them.</li>
 * <li>Every signed in member (also in the kiosk mode) writes into the page of today: incidents per rope (any number,
 * the caller is recorded as winch driver), photos per rope, the general remark of the day and a remark per rope.
 * Whoever writes into the page of today becomes a winch driver of the day. Members delete their own incidents and
 * photos of today.</li>
 * <li>Everybody reads the pages of earlier days. Only winch book administrators change them: they correct remarks and
 * launch counts and delete incidents and photos, but nobody adds incidents or photos to an earlier day.</li>
 * <li>Launches are counted per rope and day: "+" counts one more for today, the count can also be entered by hand. The
 * total of a rope runs over all days; winch book administrators set it in the settings (e.g. reset it to 0).</li>
 * </ul>
 * The winch driver also sets the operating direction of today ({@link #setDirection}), which the ropes follow.
 * A page without any entry left is removed. Every change of a day is written into its entry in the logbook of the winch
 * ({@link WinchLogbook}), which is how earlier days are found.
 */
@Service
@Slf4j
public class WinchBookService {

    /** Largest photo accepted (10 MB); the UI scales photos down before uploading them. */
    public static final int MAX_PHOTO_BYTES = PhotoUpload.MAX_BYTES;

    /** Length of {@code WinchRopeRetirement#ropeName}. */
    private static final int MAX_ROPE_NAME = 100;

    private final WinchRopeRepository ropeRepository;
    private final OperationsDirectionRopeRepository directionRopeRepository;
    private final RopePlaces ropePlaces;
    private final OperationsDirectionRepository directionRepository;
    private final FlightOpsService flightOps;
    private final FlightOpsChannels flightOpsChannels;
    private final WinchIncidentTypeRepository typeRepository;
    private final WinchDayRepository dayRepository;
    private final WinchRopeDayRepository ropeDayRepository;
    private final WinchLaunchCountRepository launchRepository;
    private final WinchIncidentRepository incidentRepository;
    private final WinchPhotoRepository photoRepository;
    private final WinchPhotoContentRepository contentRepository;
    private final MaintenanceAccess access;
    private final WinchBookSettingRepository settingRepository;
    private final MaintenanceAircraftRepository aircraftRepository;
    private final ClubClock clock;
    private final AchievementService achievements;
    private final WinchLogbook logbook;
    private final MaintenanceInventoryItemRepository itemRepository;
    private final MaintenanceInventoryService inventoryService;
    private final WinchTrainingRepository trainingRepository;
    private final WinchTrainingRoles trainingRoles;
    private final ParticipantRepository participantRepository;
    private final ServiceRepository serviceRepository;
    private final WinchLogbookTexts logbookTexts;
    private final WinchRopeRetirementRepository retirementRepository;
    private final ModuleAccess modules;

    public WinchBookService(WinchRopeRepository ropeRepository, WinchIncidentTypeRepository typeRepository, WinchDayRepository dayRepository,
            WinchRopeDayRepository ropeDayRepository, WinchLaunchCountRepository launchRepository, WinchIncidentRepository incidentRepository, WinchPhotoRepository photoRepository,
            WinchPhotoContentRepository contentRepository, MaintenanceAccess access,
            WinchBookSettingRepository settingRepository, MaintenanceAircraftRepository aircraftRepository,
            ClubClock clock, AchievementService achievements, WinchLogbook logbook,
            MaintenanceInventoryItemRepository itemRepository, MaintenanceInventoryService inventoryService, WinchTrainingRepository trainingRepository,
            WinchTrainingRoles trainingRoles, ParticipantRepository participantRepository, ServiceRepository serviceRepository,
            WinchLogbookTexts logbookTexts, WinchRopeRetirementRepository retirementRepository,
            ModuleAccess modules, OperationsDirectionRopeRepository directionRopeRepository, RopePlaces ropePlaces,
            OperationsDirectionRepository directionRepository, FlightOpsService flightOps, FlightOpsChannels flightOpsChannels) {
        this.directionRepository = directionRepository;
        this.flightOps = flightOps;
        this.flightOpsChannels = flightOpsChannels;
        this.directionRopeRepository = directionRopeRepository;
        this.ropePlaces = ropePlaces;
        this.ropeRepository = ropeRepository;
        this.typeRepository = typeRepository;
        this.dayRepository = dayRepository;
        this.ropeDayRepository = ropeDayRepository;
        this.launchRepository = launchRepository;
        this.incidentRepository = incidentRepository;
        this.photoRepository = photoRepository;
        this.contentRepository = contentRepository;
        this.access = access;
        this.settingRepository = settingRepository;
        this.aircraftRepository = aircraftRepository;
        this.clock = clock;
        this.achievements = achievements;
        this.logbook = logbook;
        this.itemRepository = itemRepository;
        this.inventoryService = inventoryService;
        this.trainingRepository = trainingRepository;
        this.trainingRoles = trainingRoles;
        this.participantRepository = participantRepository;
        this.serviceRepository = serviceRepository;
        this.retirementRepository = retirementRepository;
        this.logbookTexts = logbookTexts;
        this.modules = modules;
    }

    /** The day of the club, see {@link ClubClock}. */
    public LocalDate today() {
        return clock.today();
    }

    // --- settings

    /** The repository and rules of one list of options; ropes and incident types are handled alike. */
    private record Options<T extends WinchOption>(JpaRepository<T, String> repository, Supplier<List<T>> all, Supplier<T> create,
            Predicate<T> used, Supplier<Set<String>> usedIds, String what) {
    }

    private Options<? extends WinchOption> options(WinchOptionKind kind) {
        return switch (kind) {
            // retired ropes are no option any more: not listed, not renamed, their names free again
            case ROPES -> new Options<>(ropeRepository, ropeRepository::findInUse, this::newRope,
                    rope -> incidentRepository.existsByRope(rope) || photoRepository.existsByRope(rope) || ropeDayRepository.existsByRope(rope)
                            || launchRepository.existsByRope(rope),
                    () -> Stream.of(incidentRepository.findUsedRopeIds(), photoRepository.findUsedRopeIds(), ropeDayRepository.findUsedRopeIds(),
                            launchRepository.findUsedRopeIds())
                            .flatMap(List::stream).collect(Collectors.toSet()),
                    "Rope");
            case INCIDENT_TYPES -> new Options<>(typeRepository, typeRepository::findAllByOrderByPositionAscNameAsc, WinchIncidentType::new,
                    incidentRepository::existsByType, () -> new HashSet<>(incidentRepository.findUsedTypeIds()), "Incident type");
        };
    }

    /** A rope put into service today. */
    private WinchRope newRope() {
        WinchRope rope = new WinchRope();
        rope.setInServiceSince(today());
        return rope;
    }

    @Transactional(readOnly = true)
    public SettingsResponse getSettings() {
        Map<String, Long> totals = launchTotals();
        // the counter belongs to the position, the name may be another one today
        Map<String, String> positions = ropePlaces.countedPositions();
        Map<String, Integer> offsets = ropeRepository.findAll().stream().collect(Collectors.toMap(WinchRope::getId, WinchRope::getLaunchOffset));
        List<OptionResponse> ropes = toOptions(options(WinchOptionKind.ROPES)).stream()
                .map(rope -> {
                    long total = offsets.getOrDefault(rope.id(), 0) + totals.getOrDefault(rope.id(), 0L);
                    return new OptionResponse(rope.id(), rope.name(), rope.position(), rope.active(), rope.used(), total, null, null, positions.get(rope.id()));
                })
                .toList();
        List<WinchIncidentType> allTypes = typeRepository.findAll();
        Map<String, List<QuestionResponse>> questions = allTypes.stream()
                .collect(Collectors.toMap(WinchIncidentType::getId, type -> questions(type)));
        Map<String, List<ItemRef>> materials = allTypes.stream()
                .collect(Collectors.toMap(WinchIncidentType::getId, type -> type.getMaterials().stream()
                        .map(material -> new ItemRef(material.getItem().getId(), material.getItem().getName()))
                        .sorted(Comparator.comparing(ItemRef::name, String.CASE_INSENSITIVE_ORDER)).toList()));
        List<OptionResponse> types = toOptions(options(WinchOptionKind.INCIDENT_TYPES)).stream()
                .map(type -> new OptionResponse(type.id(), type.name(), type.position(), type.active(), type.used(), null,
                        questions.getOrDefault(type.id(), List.of()), materials.getOrDefault(type.id(), List.of()), null))
                .toList();
        de.ct.manager.schedule.service.Service driverService = settingRepository.findCurrent().map(WinchBookSetting::getWinchDriverService).orElse(null);
        List<ServiceRef> services = serviceRepository.findAll().stream().map(WinchBookService::serviceRef)
                .sorted(Comparator.comparing(ServiceRef::name, String.CASE_INSENSITIVE_ORDER)).toList();
        Map<WinchLogbookText, String> templates = logbookTexts.templates();
        List<LogbookTextResponse> texts = Arrays.stream(WinchLogbookText.values())
                .map(key -> new LogbookTextResponse(key, templates.getOrDefault(key, ""), key.required(), key.optional(), key.numbers()))
                .toList();
        return new SettingsResponse(ropes, types, defectAircraft(), driverService == null ? null : serviceRef(driverService), services, texts);
    }

    private static ServiceRef serviceRef(de.ct.manager.schedule.service.Service service) {
        return new ServiceRef(service.getId(), service.getServicename());
    }

    /** Chooses the service of the winch drivers, which winch instructors need (null: none); winch book administrators only. */
    @Transactional
    public SettingsResponse setWinchDriverService(String serviceId, UserDetailsImpl currentUser) {
        access.requireManageWinch(currentUser);
        de.ct.manager.schedule.service.Service service = serviceId == null || serviceId.isBlank() ? null
                : serviceRepository.findById(serviceId).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown service"));
        WinchBookSetting setting = settingRepository.findCurrent().orElseGet(WinchBookSetting::new);
        setting.setWinchDriverService(service);
        settingRepository.saveAndFlush(setting);
        log.info("User {} chose {} as service of the winch drivers", currentUser.getUsername(), service == null ? "nothing" : service.getServicename());
        return getSettings();
    }

    /**
     * Replaces the templates of the logbook texts (winch book administrators, every key, each valid, else {@code 400});
     * the logbook entries of all days are written again with them.
     */
    @Transactional
    public SettingsResponse setLogbookTexts(Map<WinchLogbookText, String> texts, UserDetailsImpl currentUser) {
        access.requireManageWinch(currentUser);
        if (logbookTexts.save(texts)) {
            logbook.rewriteTexts();
            log.info("User {} changed the logbook texts of the winch book", currentUser.getUsername());
        }
        return getSettings();
    }

    private static List<QuestionResponse> questions(WinchIncidentType type) {
        return type.getQuestions().stream()
                .map(question -> new QuestionResponse(question.getId(), question.getQuestion(), question.getAnswerType(), question.optionList(),
                        question.isRequired()))
                .toList();
    }

    /**
     * Replaces the questions of an incident type (winch book administrators). Questions sent with their id are kept and
     * changed, the others removed; answers already given keep their text.
     */
    @Transactional
    public SettingsResponse setQuestions(String typeId, List<QuestionRequest> requests, UserDetailsImpl currentUser) {
        access.requireManageWinch(currentUser);
        WinchIncidentType type = typeRepository.findById(typeId).orElseThrow(() -> MaintenanceAccess.notFound("Incident type"));
        Map<String, WinchIncidentQuestion> existing = type.getQuestions().stream()
                .collect(Collectors.toMap(WinchIncidentQuestion::getId, Function.identity()));
        List<WinchIncidentQuestion> result = new ArrayList<>();
        for (QuestionRequest request : requests) {
            WinchIncidentQuestion question;
            if (request.id() != null) {
                question = existing.remove(request.id());
                if (question == null) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown question");
                }
            } else {
                question = new WinchIncidentQuestion();
                question.setType(type);
            }
            List<String> options = request.options() == null ? List.of()
                    : request.options().stream().map(String::strip).filter(option -> !option.isEmpty()).distinct().toList();
            if (request.answerType() == WinchAnswerType.CHOICE && options.size() < 2) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A choice needs at least two options");
            }
            if (options.stream().anyMatch(option -> option.contains("\n"))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Options are single lines");
            }
            String joined = request.answerType() == WinchAnswerType.CHOICE ? String.join("\n", options) : null;
            if (joined != null && joined.length() > 2000) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Too many options");
            }
            question.setQuestion(request.question().strip());
            question.setAnswerType(request.answerType());
            question.setOptions(joined);
            question.setRequired(request.required());
            question.setPosition(result.size());
            result.add(question);
        }
        // replace the content, Hibernate tracks the collection instance; positions are unique per type only by convention
        type.getQuestions().clear();
        type.getQuestions().addAll(result);
        typeRepository.saveAndFlush(type);
        log.info("User {} set {} questions for the incident type '{}'", currentUser.getUsername(), result.size(), type.getName());
        return getSettings();
    }

    /**
     * Sets the items of the inventory that may be used to fix an incident of the type (winch book administrators); none =
     * every item. Incidents recorded before keep their material. Unknown items {@code 400}.
     */
    @Transactional
    public SettingsResponse setTypeMaterials(String typeId, List<String> itemIds, UserDetailsImpl currentUser) {
        access.requireManageWinch(currentUser);
        WinchIncidentType type = typeRepository.findById(typeId).orElseThrow(() -> MaintenanceAccess.notFound("Incident type"));
        Set<String> wanted = new LinkedHashSet<>(itemIds);
        Map<String, MaintenanceInventoryItem> items = itemRepository.findAllById(wanted).stream()
                .collect(Collectors.toMap(MaintenanceInventoryItem::getId, Function.identity()));
        if (items.size() != wanted.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown inventory item");
        }
        // kept rows stay, so the unique (type, item) never sees a row deleted and inserted again in one flush
        type.getMaterials().removeIf(material -> !wanted.contains(material.getItem().getId()));
        Set<String> kept = type.getMaterials().stream().map(material -> material.getItem().getId()).collect(Collectors.toSet());
        wanted.stream().filter(id -> !kept.contains(id)).forEach(id -> {
            WinchIncidentTypeMaterial material = new WinchIncidentTypeMaterial();
            material.setType(type);
            material.setItem(items.get(id));
            type.getMaterials().add(material);
        });
        typeRepository.saveAndFlush(type);
        log.info("User {} set {} items of material for the incident type '{}'", currentUser.getUsername(), wanted.size(), type.getName());
        return getSettings();
    }

    /** The launches of every rope over all days, without the offset of the rope. */
    private Map<String, Long> launchTotals() {
        return launchRepository.sumByRope().stream()
                .collect(Collectors.toMap(WinchLaunchCountRepository.Total::getId, WinchLaunchCountRepository.Total::getTotal));
    }

    /**
     * Sets the total of a rope (e.g. 0 to reset it after the rope was replaced); winch book administrators only. The
     * launches of the days stay in the book, the correction is kept as offset, so counting goes on from the new total.
     */
    @Transactional
    public SettingsResponse setLaunchTotal(String ropeId, int launchTotal, UserDetailsImpl currentUser) {
        access.requireManageWinch(currentUser);
        WinchRope rope = findRope(ropeId);
        requireNotRetired(rope);
        rope.setLaunchOffset(Math.toIntExact(launchTotal - launchRepository.sumOfRope(rope)));
        ropeRepository.save(rope);
        log.info("User {} set the launch total of '{}' to {}", currentUser.getUsername(), rope.getName(), launchTotal);
        return getSettings();
    }

    /**
     * Retires a rope ("Seil ausbuchen", winch book administrators): keeps its totals (launches incl. the offset, days and
     * incidents by type, in service from – to) for the statistics, takes it out of use and puts a new rope with the same
     * name and position in its place, without launches and incidents. The old rope stays with its entries in the book.
     * While the winch book is linked to equipment, a logbook entry of the winch records the retirement.
     * A retired rope or one not in the list {@code 404}.
     */
    @Transactional
    public SettingsResponse retireRope(String ropeId, String comment, UserDetailsImpl currentUser) {
        access.requireManageWinch(currentUser);
        WinchRope rope = ropeRepository.findInUse().stream().filter(candidate -> candidate.getId().equals(ropeId)).findFirst()
                .orElseThrow(() -> MaintenanceAccess.notFound("Rope"));
        LocalDate today = today();
        java.util.TreeSet<LocalDate> dates = new java.util.TreeSet<>(launchRepository.findDatesOfRope(rope));
        dates.addAll(incidentRepository.findDatesOfRope(rope));
        Map<String, Integer> positions = typeRepository.findAllByOrderByPositionAscNameAsc().stream()
                .collect(Collectors.toMap(WinchIncidentType::getId, WinchIncidentType::getPosition));

        WinchRopeRetirement retirement = new WinchRopeRetirement();
        retirement.setRope(rope);
        String label = ropePlaces.label(rope);
        retirement.setRopeName(label.length() <= MAX_ROPE_NAME ? label : label.substring(0, MAX_ROPE_NAME - 1) + "…");
        LocalDate first = dates.isEmpty() ? null : dates.first();
        retirement.setUsedFrom(rope.getInServiceSince() != null && (first == null || !rope.getInServiceSince().isAfter(first)) ? rope.getInServiceSince() : first);
        retirement.setUsedTo(today);
        retirement.setDays(dates.size());
        retirement.setLaunches(Math.toIntExact(Math.max(0, rope.getLaunchOffset() + launchRepository.sumOfRope(rope))));
        retirement.setComment(blankToNull(comment));
        retirement.setRetiredBy(access.currentUser(currentUser));
        incidentRepository.countByTypeOfRope(rope).stream()
                .map(row -> new WinchRetiredIncidents((WinchIncidentType) row[0], ((WinchIncidentType) row[0]).getName(), Math.toIntExact((Long) row[1])))
                .sorted(Comparator.comparing((WinchRetiredIncidents row) -> positions.getOrDefault(row.getType().getId(), Integer.MAX_VALUE))
                        .thenComparing(WinchRetiredIncidents::getTypeName))
                .forEach(retirement.getIncidents()::add);

        // the old rope frees its name before the new one takes it
        rope.setRetirementKey(rope.getId());
        rope.setActive(false);
        ropeRepository.saveAndFlush(rope);
        WinchRope successor = newRope();
        successor.setName(rope.getName());
        successor.setPosition(rope.getPosition());
        // it lies where the retired rope lay
        successor.setRopePosition(rope.getRopePosition());
        ropeRepository.saveAndFlush(successor);
        directionRopeRepository.handOver(rope, successor);
        retirement.setSuccessor(successor);
        retirementRepository.saveAndFlush(retirement);
        logbook.retired(retirement, retirement.getRetiredBy());
        log.info("User {} retired the rope '{}' after {} launches on {} days, new rope {}", currentUser.getUsername(), rope.getName(),
                retirement.getLaunches(), retirement.getDays(), successor.getId());
        return getSettings();
    }

    /** The equipment of the defect book that is the winch, or null. */
    private AircraftRef defectAircraft() {
        return Optional.ofNullable(logbook.winch()).map(WinchBookService::aircraftRef).orElse(null);
    }

    private static AircraftRef aircraftRef(MaintenanceAircraft aircraft) {
        return new AircraftRef(aircraft.getId(), aircraft.getRegistration() + " · " + aircraft.getType());
    }

    /** Links the winch book to an equipment of the defect book (null unlinks it); winch book administrators only. */
    @Transactional
    public SettingsResponse setDefectAircraft(String aircraftId, UserDetailsImpl currentUser) {
        access.requireManageWinch(currentUser);
        MaintenanceAircraft aircraft = aircraftId == null || aircraftId.isBlank() ? null
                : aircraftRepository.findById(aircraftId).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown aircraft"));
        WinchBookSetting setting = settingRepository.findCurrent().orElseGet(WinchBookSetting::new);
        String before = setting.getDefectAircraft() == null ? null : setting.getDefectAircraft().getId();
        setting.setDefectAircraft(aircraft);
        settingRepository.saveAndFlush(setting);
        if (!Objects.equals(before, aircraft == null ? null : aircraft.getId())) {
            // the days move into the logbook of the newly linked equipment
            logbook.rewriteAll();
        }
        log.info("User {} linked the winch book to {}", currentUser.getUsername(), aircraft == null ? "nothing" : aircraft.getRegistration());
        return getSettings();
    }

    private static <T extends WinchOption> List<OptionResponse> toOptions(Options<T> options) {
        Set<String> used = options.usedIds().get();
        return options.all().get().stream()
                .map(option -> new OptionResponse(option.getId(), option.getName(), option.getPosition(), option.isActive(), used.contains(option.getId()),
                        null, null, null, null))
                .toList();
    }

    @Transactional
    public SettingsResponse createOption(WinchOptionKind kind, String name, UserDetailsImpl currentUser) {
        access.requireManageWinch(currentUser);
        createOption(options(kind), name);
        log.info("User {} added {} '{}' to the winch book", currentUser.getUsername(), kind, name.strip());
        return getSettings();
    }

    private static <T extends WinchOption> void createOption(Options<T> options, String name) {
        List<T> all = options.all().get();
        String stripped = requireUniqueName(all, name, null);
        T option = options.create().get();
        option.setName(stripped);
        option.setPosition(all.stream().mapToInt(WinchOption::getPosition).max().orElse(-1) + 1);
        options.repository().save(option);
    }

    /** Renames, deactivates or reactivates an option. */
    @Transactional
    public SettingsResponse updateOption(WinchOptionKind kind, String id, String name, boolean active, UserDetailsImpl currentUser) {
        access.requireManageWinch(currentUser);
        updateOption(options(kind), id, name, active);
        return getSettings();
    }

    /** An option of the list (a retired rope is none). */
    private static <T extends WinchOption> T findOption(Options<T> options, String id) {
        return options.all().get().stream().filter(option -> option.getId().equals(id)).findFirst()
                .orElseThrow(() -> MaintenanceAccess.notFound(options.what()));
    }

    private static <T extends WinchOption> void updateOption(Options<T> options, String id, String name, boolean active) {
        T option = findOption(options, id);
        option.setName(requireUniqueName(options.all().get(), name, id));
        option.setActive(active);
        options.repository().save(option);
    }

    /** Deletes an option nothing refers to; one referenced by entries is deactivated instead and stays in the book. */
    @Transactional
    public SettingsResponse removeOption(WinchOptionKind kind, String id, UserDetailsImpl currentUser) {
        access.requireManageWinch(currentUser);
        boolean deleted = removeOption(options(kind), id);
        log.info("User {} {} the {} {} of the winch book", currentUser.getUsername(), deleted ? "deleted" : "deactivated", kind, id);
        return getSettings();
    }

    private static <T extends WinchOption> boolean removeOption(Options<T> options, String id) {
        T option = findOption(options, id);
        if (options.used().test(option)) {
            option.setActive(false);
            options.repository().save(option);
            return false;
        }
        options.repository().delete(option);
        return true;
    }

    /** Puts the options in the given order; ids has to name every option of the list exactly once. */
    @Transactional
    public SettingsResponse reorder(WinchOptionKind kind, List<String> ids, UserDetailsImpl currentUser) {
        access.requireManageWinch(currentUser);
        reorder(options(kind), ids);
        return getSettings();
    }

    private static <T extends WinchOption> void reorder(Options<T> options, List<String> ids) {
        Map<String, T> all = options.all().get().stream().collect(Collectors.toMap(WinchOption::getId, Function.identity()));
        if (ids.size() != all.size() || !all.keySet().equals(new HashSet<>(ids))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The order has to contain every entry exactly once");
        }
        for (int position = 0; position < ids.size(); position++) {
            all.get(ids.get(position)).setPosition(position);
        }
        options.repository().saveAll(all.values());
    }

    private static String requireUniqueName(List<? extends WinchOption> all, String name, String ownId) {
        String stripped = name == null ? "" : name.strip();
        if (stripped.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A name is required");
        }
        if (all.stream().anyMatch(option -> !option.getId().equals(ownId) && option.getName().equalsIgnoreCase(stripped))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The name is already used");
        }
        return stripped;
    }

    // --- the page of a day

    @Transactional(readOnly = true)
    public DayDetail getDay(LocalDate date, UserDetailsImpl currentUser) {
        Optional<WinchDay> day = dayRepository.findByDate(date);
        if (day.isEmpty() && !date.equals(today())) {
            throw MaintenanceAccess.notFound("Winch book entry");
        }
        return toDetail(date, day, currentUser);
    }

    /** Records an incident of a rope for today, with the caller as winch driver. */
    @Transactional
    public DayDetail addIncident(IncidentRequest request, UserDetailsImpl currentUser) {
        WinchRope rope = findRope(request.ropeId());
        WinchIncidentType type = typeRepository.findById(request.typeId()).orElseThrow(() -> MaintenanceAccess.notFound("Incident type"));
        requireActive(rope);
        requireActive(type);
        User driver = access.currentUser(currentUser);
        WinchIncident incident = new WinchIncident();
        incident.setRope(rope);
        incident.setType(type);
        incident.setDriver(driver);
        incident.setComment(blankToNull(request.comment()));
        incident.setRopePositionName(Optional.ofNullable(ropePlaces.on(today()).get(rope.getId())).map(RopePlace::position).orElse(null));
        applyAnswers(incident, type, request.answers() == null ? List.of() : request.answers());
        List<MaintenanceInventoryItem> items = materialItems(type, request.materials() == null ? List.of() : request.materials());
        WinchDay day = todayForWriting(driver);
        incident.setDay(day);
        incidentRepository.save(incident);
        applyMaterials(incident, request.materials() == null ? List.of() : request.materials(), items, driver);
        achievements.award(driver, Achievements.WINCH_INCIDENT_REPORTED);
        if (incidentRepository.countByDayAndDriver(day, driver) >= Achievements.INCIDENTS_A_DAY) {
            achievements.award(driver, Achievements.WINCH_TEN_INCIDENTS_A_DAY);
        }
        log.info("User {} recorded '{}' on '{}' in the winch book", currentUser.getUsername(), type.getName(), rope.getName());
        return changed(day, currentUser);
    }

    /** The answers to the questions of the type; required ones must be answered, every answer must fit its question. */
    private static void applyAnswers(WinchIncident incident, WinchIncidentType type, List<AnswerRequest> requests) {
        Map<String, String> given = new LinkedHashMap<>();
        for (AnswerRequest request : requests) {
            if (given.put(request.questionId(), blankToNull(request.answer())) != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A question can be answered only once");
            }
        }
        Set<String> known = type.getQuestions().stream().map(WinchIncidentQuestion::getId).collect(Collectors.toSet());
        if (!known.containsAll(given.keySet())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown question");
        }
        for (WinchIncidentQuestion question : type.getQuestions()) {
            String answer = given.get(question.getId());
            if (answer == null) {
                if (question.isRequired()) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "'" + question.getQuestion() + "' has to be answered");
                }
                continue;
            }
            WinchIncidentAnswer stored = new WinchIncidentAnswer();
            stored.setIncident(incident);
            stored.setQuestionRef(question);
            stored.setQuestion(question.getQuestion());
            stored.setAnswerType(question.getAnswerType());
            stored.setAnswer(checkedAnswer(question, answer));
            stored.setPosition(incident.getAnswers().size());
            incident.getAnswers().add(stored);
        }
    }

    private static String checkedAnswer(WinchIncidentQuestion question, String answer) {
        boolean valid = switch (question.getAnswerType()) {
            case TEXT -> true;
            case YES_NO -> answer.equals("YES") || answer.equals("NO");
            case NUMBER -> isNumber(answer);
            case CHOICE -> question.optionList().contains(answer);
        };
        if (!valid) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The answer to '" + question.getQuestion() + "' is not valid");
        }
        return answer;
    }

    private static boolean isNumber(String answer) {
        try {
            new BigDecimal(answer.replace(',', '.'));
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /**
     * The items of the material lines, checked before anything is written: they exist, are material of the type (if it
     * names any, else every item may be used) and items of a category fit the winch.
     */
    private List<MaintenanceInventoryItem> materialItems(WinchIncidentType type, List<MaterialRequest> requests) {
        if (!requests.isEmpty()) {
            modules.requireForReference(ClubModule.INVENTORY);
        }
        MaintenanceAircraft winch = requests.isEmpty() ? null : logbook.winch();
        Set<String> allowed = type.getMaterials().stream().map(material -> material.getItem().getId()).collect(Collectors.toSet());
        List<MaintenanceInventoryItem> items = new ArrayList<>();
        for (MaterialRequest request : requests) {
            MaintenanceInventoryItem item = itemRepository.findById(request.itemId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown inventory item"));
            if (!allowed.isEmpty() && !allowed.contains(item.getId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, item.getName() + " is not material of " + type.getName());
            }
            if (item.getCategory() != null && (winch == null || !item.fits(winch))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The item does not fit the winch");
            }
            if (item.getCounting() == InventoryCounting.COUNT && request.quantity() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The quantity of " + item.getName() + " is missing");
            }
            items.add(item);
        }
        return items;
    }

    /**
     * Material lines of a new incident; items counted in units are booked out of the stock. Compound material that does
     * not work with another line is marked (recorded anyway, the UI warned before).
     */
    private void applyMaterials(WinchIncident incident, List<MaterialRequest> requests, List<MaintenanceInventoryItem> items, User actor) {
        Set<String> incompatible = inventoryService.incompatible(items.stream().map(MaintenanceInventoryItem::getId).toList());
        if (!incompatible.isEmpty()) {
            log.warn("User {} used material that does not work together for an incident: {}", actor.getUsername(),
                    items.stream().filter(item -> incompatible.contains(item.getId())).map(MaintenanceInventoryItem::getName).distinct().toList());
        }
        for (int index = 0; index < requests.size(); index++) {
            MaintenanceInventoryItem item = items.get(index);
            boolean counted = item.getCounting() == InventoryCounting.COUNT;
            WinchIncidentMaterial material = new WinchIncidentMaterial();
            material.setIncident(incident);
            material.setItem(item);
            material.setItemName(item.getName());
            material.setUnit(counted ? item.getUnit() : null);
            material.setQuantity(counted ? requests.get(index).quantity() : null);
            material.setPosition(index);
            material.setIncompatible(incompatible.contains(item.getId()));
            incident.getMaterials().add(material);
            inventoryService.book(item, material.booked(), actor, InventoryHistoryAction.WINCH_CONSUMED, InventoryHistoryAction.WINCH_RETURNED);
            achievements.award(actor, Achievements.INVENTORY_USED);
        }
        if (!requests.isEmpty()) {
            incidentRepository.save(incident);
        }
    }

    @Transactional
    public DayDetail deleteIncident(String id, UserDetailsImpl currentUser) {
        WinchIncident incident = incidentRepository.findById(id).orElseThrow(() -> MaintenanceAccess.notFound("Incident"));
        WinchDay day = incident.getDay();
        if (!isDeletable(day, incident.getDriver(), currentUser)) {
            throw new AccessDeniedException("Only own entries of today, or winch book administrators");
        }
        requireNotRetired(incident.getRope());
        // the material goes back into the stock
        User actor = access.currentUser(currentUser);
        incident.getMaterials().forEach(material -> inventoryService.book(material.getItem(), -material.booked(), actor,
                InventoryHistoryAction.WINCH_CONSUMED, InventoryHistoryAction.WINCH_RETURNED));
        incidentRepository.delete(incident);
        incidentRepository.flush();
        log.info("User {} deleted the incident {} of {} from the winch book", currentUser.getUsername(), id, day.getDate());
        return afterRemoval(day, currentUser);
    }

    /** The general remark of a day; blank removes it. */
    @Transactional
    public DayDetail saveDayRemark(LocalDate date, RemarkRequest request, UserDetailsImpl currentUser) {
        String text = blankToNull(request.text());
        Optional<WinchDay> existing = dayForRemark(date, currentUser);
        if (existing.isPresent()) {
            requireCurrent(existing.get().getRemark(), existing.get().getVersion(), request.version());
        } else if (text == null) {
            return toDetail(date, existing, currentUser);
        }
        User actor = access.currentUser(currentUser);
        WinchDay day = existing.orElseGet(() -> todayForWriting(actor));
        if (date.equals(today())) {
            day.getDrivers().add(actor);
        }
        if (!Objects.equals(day.getRemark(), text)) {
            day.setRemark(text);
            day.setRemarkUpdatedBy(text == null ? null : actor);
            day.setRemarkUpdatedAt(text == null ? null : Instant.now());
        }
        day = dayRepository.saveAndFlush(day);
        return afterRemoval(day, currentUser);
    }

    /**
     * The operating direction the winch driver sets for today, whether or not flight operations run; for the positions of
     * the ropes (their names there) it goes before the one of the flight director. Null takes it back.
     */
    @Transactional
    public DayDetail setDirection(String directionId, UserDetailsImpl currentUser) {
        OperationsDirection direction = blankToNull(directionId) == null ? null : directionRepository.findById(directionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown direction"));
        if (direction == null && dayRepository.findByDate(today()).isEmpty()) {
            return toDetail(today(), Optional.empty(), currentUser);
        }
        User actor = access.currentUser(currentUser);
        WinchDay day = todayForWriting(actor);
        day.setDirection(direction);
        day.setDirectionName(direction == null ? null : direction.getName());
        day.setDirectionSetBy(direction == null ? null : actor);
        day.setDirectionSetAt(direction == null ? null : Instant.now());
        day = dayRepository.saveAndFlush(day);
        log.info("User {} set the direction {} in the winch book", currentUser.getUsername(), day.getDirectionName());
        // the page of the flight operations shows where the ropes lie
        flightOpsChannels.changed();
        return afterRemoval(day, currentUser);
    }

    /** The remark of a rope on a day; blank removes it. */
    @Transactional
    public DayDetail saveRopeRemark(LocalDate date, String ropeId, RemarkRequest request, UserDetailsImpl currentUser) {
        WinchRope rope = findRope(ropeId);
        String text = blankToNull(request.text());
        Optional<WinchDay> existing = dayForRemark(date, currentUser);
        Optional<WinchRopeDay> ropeDay = existing.flatMap(day -> ropeDayRepository.findByDayAndRope(day, rope));
        if (ropeDay.isPresent()) {
            requireCurrent(ropeDay.get().getRemark(), ropeDay.get().getVersion(), request.version());
        } else if (text == null) {
            return toDetail(date, existing, currentUser);
        }
        if (ropeDay.isEmpty() && !rope.isActive() && !date.equals(today())) {
            // an earlier day only shows the ropes it has entries of
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The rope has no entries on that day");
        }
        User actor = access.currentUser(currentUser);
        WinchDay day = existing.orElseGet(() -> todayForWriting(actor));
        if (date.equals(today())) {
            day.getDrivers().add(actor);
        }
        if (text == null) {
            ropeDayRepository.delete(ropeDay.get());
            ropeDayRepository.flush();
        } else {
            WinchRopeDay remark = ropeDay.orElseGet(() -> {
                WinchRopeDay created = new WinchRopeDay();
                created.setDay(day);
                created.setRope(rope);
                return created;
            });
            if (!text.equals(remark.getRemark())) {
                remark.setRemark(text);
                remark.setUpdatedBy(actor);
                remark.setUpdatedAt(Instant.now());
            }
            ropeDayRepository.saveAndFlush(remark);
        }
        return afterRemoval(dayRepository.save(day), currentUser);
    }

    // --- launches

    /** Counts one more launch of a rope today; the caller becomes a winch driver of the day. */
    @Transactional
    public DayDetail countLaunch(String ropeId, UserDetailsImpl currentUser) {
        WinchRope rope = findRope(ropeId);
        requireActive(rope);
        User actor = access.currentUser(currentUser);
        WinchDay day = todayForWriting(actor);
        WinchLaunchCount count = launchRepository.findForUpdate(day, rope).orElseGet(() -> newLaunchCount(day, rope));
        if (count.getLaunches() >= WinchDtos.MAX_LAUNCHES_PER_DAY) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Too many launches for one day");
        }
        count.setLaunches(count.getLaunches() + 1);
        saveLaunchCount(count, actor);
        achievements.award(actor, Achievements.WINCH_LAUNCH_COUNTED);
        return changed(day, currentUser);
    }

    /**
     * Sets the launches of a rope on a day, entered by hand; 0 removes the count. Today everybody (who becomes a winch
     * driver), earlier days only winch book administrators. The last one saving wins.
     */
    @Transactional
    public DayDetail setLaunches(LocalDate date, String ropeId, int launches, UserDetailsImpl currentUser) {
        WinchRope rope = findRope(ropeId);
        requireNotRetired(rope);
        Optional<WinchDay> existing = dayForRemark(date, currentUser);
        Optional<WinchLaunchCount> count = existing.flatMap(day -> launchRepository.findForUpdate(day, rope));
        if (count.isEmpty() && launches == 0) {
            return toDetail(date, existing, currentUser);
        }
        if (count.isEmpty() && !rope.isActive()) {
            // a rope no longer in use is only shown with the counts it already has
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "'" + rope.getName() + "' is no longer in use");
        }
        User actor = access.currentUser(currentUser);
        WinchDay day = existing.orElseGet(() -> todayForWriting(actor));
        if (date.equals(today())) {
            day.getDrivers().add(actor);
            day = dayRepository.save(day);
        }
        if (launches == 0) {
            launchRepository.delete(count.get());
            launchRepository.flush();
            log.info("User {} removed the launches of '{}' on {}", currentUser.getUsername(), rope.getName(), date);
            return afterRemoval(day, currentUser);
        }
        WinchDay page = day;
        WinchLaunchCount changed = count.orElseGet(() -> newLaunchCount(page, rope));
        if (changed.getLaunches() != launches) {
            if (launches > changed.getLaunches()) {
                achievements.award(actor, Achievements.WINCH_LAUNCH_COUNTED);
            }
            changed.setLaunches(launches);
            saveLaunchCount(changed, actor);
            log.info("User {} set the launches of '{}' on {} to {}", currentUser.getUsername(), rope.getName(), date, launches);
        }
        return changed(day, currentUser);
    }

    private static WinchLaunchCount newLaunchCount(WinchDay day, WinchRope rope) {
        WinchLaunchCount count = new WinchLaunchCount();
        count.setDay(day);
        count.setRope(rope);
        return count;
    }

    private void saveLaunchCount(WinchLaunchCount count, User actor) {
        count.setUpdatedBy(actor);
        count.setUpdatedAt(Instant.now());
        try {
            launchRepository.saveAndFlush(count);
        } catch (DataIntegrityViolationException e) {
            // somebody else counted the first launch of the rope today at the same moment
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The winch book was changed at the same time, please try again");
        }
    }

    /** Adds a photo of a rope to the page of today. */
    @Transactional
    public DayDetail addPhoto(String ropeId, MultipartFile file, UserDetailsImpl currentUser) {
        WinchRope rope = findRope(ropeId);
        requireActive(rope);
        PhotoUpload upload = PhotoUpload.of(file);
        User uploader = access.currentUser(currentUser);
        WinchDay day = todayForWriting(uploader);
        WinchPhoto photo = new WinchPhoto();
        photo.setDay(day);
        photo.setRope(rope);
        photo.setUploadedBy(uploader);
        achievements.award(uploader, Achievements.PHOTO_UPLOADED);
        photo.setFilename(upload.filename());
        photo.setContentType(upload.contentType());
        photo.setSize(upload.data().length);
        photo = photoRepository.save(photo);
        WinchPhotoContent content = new WinchPhotoContent();
        content.setPhoto(photo);
        content.setData(upload.data());
        contentRepository.save(content);
        log.info("User {} added a photo of '{}' to the winch book", currentUser.getUsername(), rope.getName());
        return changed(day, currentUser);
    }

    /** The image of a photo with its content type. */
    public record PhotoData(String contentType, String filename, byte[] data) {
    }

    @Transactional(readOnly = true)
    public PhotoData getPhoto(String id) {
        WinchPhoto photo = photoRepository.findById(id).orElseThrow(() -> MaintenanceAccess.notFound("Photo"));
        WinchPhotoContent content = contentRepository.findByPhoto(photo).orElseThrow(() -> MaintenanceAccess.notFound("Photo"));
        return new PhotoData(photo.getContentType(), photo.getFilename(), content.getData());
    }

    @Transactional
    public DayDetail deletePhoto(String id, UserDetailsImpl currentUser) {
        WinchPhoto photo = photoRepository.findById(id).orElseThrow(() -> MaintenanceAccess.notFound("Photo"));
        WinchDay day = photo.getDay();
        if (!isDeletable(day, photo.getUploadedBy(), currentUser)) {
            throw new AccessDeniedException("Only own entries of today, or winch book administrators");
        }
        photoRepository.delete(photo);
        photoRepository.flush();
        log.info("User {} deleted the photo {} of {} from the winch book", currentUser.getUsername(), id, day.getDate());
        return afterRemoval(day, currentUser);
    }

    // --- helpers

    private WinchRope findRope(String id) {
        return ropeRepository.findById(id).orElseThrow(() -> MaintenanceAccess.notFound("Rope"));
    }

    /** The launches and incidents of a retired rope are closed: its totals were kept at the retirement. */
    private static void requireNotRetired(WinchRope rope) {
        if (rope.isRetired()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "'" + rope.getName() + "' is retired");
        }
    }

    private static void requireActive(WinchOption option) {
        if (!option.isActive()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "'" + option.getName() + "' is no longer in use");
        }
    }

    /** The page of today, created with its first entry; the writer becomes a winch driver of the day. */
    private WinchDay todayForWriting(User writer) {
        LocalDate today = today();
        WinchDay day = dayRepository.findByDate(today).orElseGet(() -> {
            WinchDay created = new WinchDay();
            created.setDate(today);
            return created;
        });
        if (writer != null) {
            day.getDrivers().add(writer);
        }
        try {
            return dayRepository.saveAndFlush(day);
        } catch (DataIntegrityViolationException e) {
            // somebody else started the page of today at the same moment
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The winch book was changed at the same time, please try again");
        }
    }

    /**
     * Remarks and launch counts of today are written by everybody, those of earlier days only corrected by maintenance
     * administrators.
     */
    private Optional<WinchDay> dayForRemark(LocalDate date, UserDetailsImpl currentUser) {
        LocalDate today = today();
        if (date.isAfter(today)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only today can be written");
        }
        Optional<WinchDay> day = dayRepository.findByDate(date);
        if (!date.equals(today)) {
            access.requireManageWinch(currentUser);
            if (day.isEmpty()) {
                throw MaintenanceAccess.notFound("Winch book entry");
            }
        }
        return day;
    }

    /**
     * Somebody else changed the remark since the caller loaded it (version is the one the caller saw, null if there was
     * none). There is only something to overwrite if the remark has a text.
     */
    private static void requireCurrent(String remark, Integer currentVersion, Integer loadedVersion) {
        if (remark != null && !Objects.equals(currentVersion, loadedVersion)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The remark was changed by somebody else in the meantime");
        }
    }

    private boolean isDeletable(WinchDay day, User author, UserDetailsImpl currentUser) {
        return access.canManageWinch(currentUser) || (day.getDate().equals(today()) && MaintenanceAccess.isSameUser(author, currentUser));
    }

    /**
     * Removes the page of a day once nothing is left on it (with its logbook entry), otherwise writes the change into
     * the logbook; answers the (possibly empty) page.
     */
    private DayDetail afterRemoval(WinchDay day, UserDetailsImpl currentUser) {
        if (removeIfEmpty(day)) {
            return toDetail(day.getDate(), Optional.empty(), currentUser);
        }
        return changed(day, currentUser);
    }

    /** Removes the page of a day (with its logbook entry) if nothing is left on it. */
    private boolean removeIfEmpty(WinchDay day) {
        if (day.getRemark() == null && day.getDirectionName() == null && !incidentRepository.existsByDay(day) && !photoRepository.existsByDay(day) && !ropeDayRepository.existsByDay(day)
                && !launchRepository.existsByDay(day) && !trainingRepository.existsByDay(day)) {
            logbook.remove(day);
            dayRepository.delete(day);
            dayRepository.flush();
            return true;
        }
        return false;
    }

    /** After entries of several days were removed elsewhere (e.g. the trainings of a student): remove or rewrite them. */
    @Transactional
    public void refreshDays(Iterable<WinchDay> days, UserDetailsImpl currentUser) {
        User actor = access.currentUser(currentUser);
        for (WinchDay day : days) {
            WinchDay current = dayRepository.findById(day.getId()).orElse(null);
            if (current != null && !removeIfEmpty(current)) {
                logbook.sync(current, actor);
            }
        }
    }

    /** After a change of a day: its logbook entry follows, then the page is answered. */
    private DayDetail changed(WinchDay day, UserDetailsImpl currentUser) {
        logbook.sync(day, access.currentUser(currentUser));
        return toDetail(day.getDate(), Optional.of(day), currentUser);
    }

    private DayDetail toDetail(LocalDate date, Optional<WinchDay> day, UserDetailsImpl currentUser) {
        boolean isToday = date.equals(today());
        boolean canManage = access.canManageWinch(currentUser);
        List<WinchIncident> incidents = day.map(incidentRepository::findAllByDayOrderByCreatedAt).orElse(List.of());
        List<WinchPhoto> photos = day.map(photoRepository::findAllByDayOrderByUploadedAt).orElse(List.of());
        List<WinchRopeDay> remarks = day.map(ropeDayRepository::findAllByDay).orElse(List.of());
        Map<String, WinchLaunchCount> launches = day.map(launchRepository::findAllByDay).orElse(List.of()).stream()
                .collect(Collectors.toMap(count -> count.getRope().getId(), Function.identity()));
        Map<String, Long> launchTotals = launchTotals();

        List<User> people = new ArrayList<>();
        day.ifPresent(found -> {
            people.add(found.getRemarkUpdatedBy());
            people.add(found.getDirectionSetBy());
            people.addAll(found.getDrivers());
        });
        incidents.forEach(incident -> people.add(incident.getDriver()));
        photos.forEach(photo -> people.add(photo.getUploadedBy()));
        remarks.forEach(remark -> people.add(remark.getUpdatedBy()));
        launches.values().forEach(count -> people.add(count.getUpdatedBy()));
        Names names = access.names(people);

        // today every rope in use, plus those with entries; an earlier day only the ropes it has entries of
        Map<String, WinchRope> ropes = new LinkedHashMap<>();
        Stream.concat(isToday ? ropeRepository.findInUse().stream().filter(WinchOption::isActive) : Stream.empty(),
                Stream.of(incidents.stream().map(WinchIncident::getRope), photos.stream().map(WinchPhoto::getRope), remarks.stream().map(WinchRopeDay::getRope),
                        launches.values().stream().map(WinchLaunchCount::getRope))
                        .flatMap(Function.identity()))
                .forEach(rope -> ropes.putIfAbsent(rope.getId(), rope));
        Map<String, RopePlace> places = ropePlaces.on(date);
        // a retired rope after the new one with its name
        List<RopeEntries> ropeEntries = ropes.values().stream()
                .sorted(Comparator.comparingInt(WinchRope::getPosition).thenComparing(WinchRope::getName).thenComparing(WinchRope::isRetired))
                .map(rope -> new RopeEntries(new OptionRef(rope.getId(), places.containsKey(rope.getId()) ? places.get(rope.getId()).rope() : rope.getName(), rope.isActive()),
                        remarks.stream().filter(remark -> remark.getRope().getId().equals(rope.getId())).findFirst()
                                .map(remark -> new RemarkResponse(remark.getRemark(), remark.getVersion(), names.of(remark.getUpdatedBy()), remark.getUpdatedAt()))
                                .orElse(new RemarkResponse(null, null, null, null)),
                        incidents.stream().filter(incident -> incident.getRope().getId().equals(rope.getId()))
                                .map(incident -> new IncidentResponse(incident.getId(), ref(incident.getType()), names.of(incident.getDriver()),
                                        incident.getCreatedAt(), incident.getComment(),
                                        incident.getAnswers().stream()
                                                .map(answer -> new AnswerResponse(answer.getQuestion(), answer.getAnswerType(), answer.getAnswer())).toList(),
                                        incident.getMaterials().stream()
                                                .map(material -> new MaterialResponse(material.getId(), material.getItem() == null ? null : material.getItem().getId(),
                                                        material.getItemName(), material.getUnit(), material.getQuantity(), material.isIncompatible()))
                                                .toList(),
                                        canManage || (isToday && MaintenanceAccess.isSameUser(incident.getDriver(), currentUser)), incident.getRopePositionName()))
                                .toList(),
                        photos.stream().filter(photo -> photo.getRope().getId().equals(rope.getId()))
                                .map(photo -> new PhotoResponse(photo.getId(), photo.getFilename(), photo.getContentType(), photo.getSize(),
                                        names.of(photo.getUploadedBy()), photo.getUploadedAt(),
                                        canManage || (isToday && MaintenanceAccess.isSameUser(photo.getUploadedBy(), currentUser))))
                                .toList(),
                        Optional.ofNullable(launches.get(rope.getId())).map(WinchLaunchCount::getLaunches).orElse(0),
                        rope.getLaunchOffset() + launchTotals.getOrDefault(rope.getId(), 0L),
                        Optional.ofNullable(launches.get(rope.getId())).map(count -> names.of(count.getUpdatedBy())).orElse(null),
                        Optional.ofNullable(launches.get(rope.getId())).map(WinchLaunchCount::getUpdatedAt).orElse(null),
                        rope.isRetired() ? retirementRepository.findByRope(rope).map(WinchRopeRetirement::getUsedTo).orElse(null) : null,
                        places.containsKey(rope.getId()) ? places.get(rope.getId()).position() : null))
                .toList();

        RemarkResponse remark = day.map(found -> new RemarkResponse(found.getRemark(), found.getVersion(), names.of(found.getRemarkUpdatedBy()),
                found.getRemarkUpdatedAt())).orElse(new RemarkResponse(null, null, null, null));
        List<IncidentTypeRef> types = isToday
                ? typeRepository.findAllByOrderByPositionAscNameAsc().stream().filter(WinchOption::isActive)
                        .map(type -> new IncidentTypeRef(type.getId(), type.getName(), questions(type),
                                type.getMaterials().stream().map(material -> material.getItem().getId()).toList()))
                        .toList()
                : List.of();
        AircraftRef winch = Optional.ofNullable(logbook.winch()).map(WinchBookService::aircraftRef).orElse(null);
        return new DayDetail(date, isToday, day.isPresent(), remark, sortedPeople(day.map(WinchDay::getDrivers).orElse(Set.of()), names),
                ropeEntries, types, isToday, isToday || (canManage && day.isPresent()), winch, day.map(logbook::entryId).orElse(null),
                training(date, day, currentUser), direction(day, isToday, names));
    }

    private DirectionResponse direction(Optional<WinchDay> day, boolean isToday, Names names) {
        // today a direction removed from the settings no longer counts, an earlier day keeps its name
        WinchDay set = day.filter(found -> isToday ? found.getDirection() != null : found.getDirectionName() != null).orElse(null);
        return new DirectionResponse(set == null || set.getDirection() == null ? null : set.getDirection().getId(), set == null ? null : set.getDirectionName(),
                set == null ? null : names.of(set.getDirectionSetBy()), set == null ? null : set.getDirectionSetAt(),
                isToday ? flightOps.directionNameToday() : null,
                isToday ? directionRepository.findAllByOrderByPositionAsc().stream().map(option -> new DirectionRef(option.getId(), option.getName())).toList() : List.of());
    }

    // --- winch students at the side of an instructor

    private static Person member(Participant participant) {
        return new Person(participant.getId(), participant.getFullname());
    }

    private TrainingSection training(LocalDate date, Optional<WinchDay> day, UserDetailsImpl currentUser) {
        boolean isToday = date.equals(today());
        boolean canManage = access.canManageWinch(currentUser);
        Participant caller = trainingRoles.memberOf(currentUser).orElse(null);
        boolean callerInstructs = caller != null && trainingRoles.isInstructor(caller);
        List<TrainingResponse> trainings = day.map(trainingRepository::findAllByDayOrderByCreatedAt).orElse(List.of()).stream()
                .map(training -> new TrainingResponse(training.getId(),
                        new Person(training.getInstructor() == null ? null : training.getInstructor().getId(),
                                training.getInstructor() == null ? training.getInstructorName() : training.getInstructor().getFullname()),
                        member(training.getStudent()), training.getLaunches(), isTrainingEditable(training, caller, canManage)))
                .toList();
        boolean addable = (isToday && (callerInstructs || canManage)) || (canManage && day.isPresent());
        if (!addable) {
            return new TrainingSection(trainings, false, List.of(), List.of());
        }
        Comparator<Person> byName = Comparator.comparing(Person::name, String.CASE_INSENSITIVE_ORDER);
        List<Person> instructors = canManage
                ? participantRepository.findAll().stream().filter(trainingRoles::isInstructor).map(WinchBookService::member).sorted(byName).toList()
                : List.of(member(caller));
        List<Person> students = participantRepository.findAll().stream().filter(trainingRoles::isStudent).map(WinchBookService::member).sorted(byName).toList();
        return new TrainingSection(trainings, !instructors.isEmpty() && !students.isEmpty(), instructors, students);
    }

    /** Winch book administrators on every day, the instructor of the entry today. */
    private boolean isTrainingEditable(WinchTraining training, Participant caller, boolean canManage) {
        return canManage || (training.getDay().getDate().equals(today()) && caller != null && training.getInstructor() != null
                && caller.getId().equals(training.getInstructor().getId()));
    }

    /**
     * Enters a winch student at the side of an instructor with the launches the student made. Today an instructor
     * enters for themselves (and becomes a winch driver of the day); winch book administrators enter for every
     * instructor, also on earlier days of the book. The student must be a winch student, the instructor an instructor
     * with the service of the winch drivers ({@code 400}); the same student twice for the same instructor and day is {@code 409}.
     */
    @Transactional
    public DayDetail addTraining(LocalDate date, TrainingRequest request, UserDetailsImpl currentUser) {
        LocalDate today = today();
        if (date.isAfter(today)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only today or earlier days can be written");
        }
        boolean canManage = access.canManageWinch(currentUser);
        Participant caller = trainingRoles.memberOf(currentUser).orElse(null);
        boolean forThemselves = request.instructorId() == null || (caller != null && request.instructorId().equals(caller.getId()));
        Participant instructor;
        if (forThemselves) {
            if (caller == null || !trainingRoles.isInstructor(caller)) {
                throw new AccessDeniedException("Winch instructors only");
            }
            instructor = caller;
        } else {
            if (!canManage) {
                throw new AccessDeniedException("Only winch book administrators enter students for other instructors");
            }
            instructor = participantRepository.findById(request.instructorId()).orElseThrow(() -> MaintenanceAccess.notFound("Instructor"));
            if (!trainingRoles.isInstructor(instructor)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Not a winch instructor");
            }
        }
        if (!date.equals(today) && !canManage) {
            throw new AccessDeniedException("Earlier days are corrected by winch book administrators only");
        }
        Participant student = participantRepository.findById(request.studentId()).orElseThrow(() -> MaintenanceAccess.notFound("Student"));
        if (!trainingRoles.isStudent(student)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Not a winch student");
        }
        if (student.getId().equals(instructor.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An instructor cannot train themselves");
        }
        User actor = access.currentUser(currentUser);
        WinchDay day = date.equals(today)
                ? todayForWriting(forThemselves ? actor : null)
                : dayRepository.findByDate(date).orElseThrow(() -> MaintenanceAccess.notFound("Winch book entry"));
        if (trainingRepository.existsByDayAndInstructorAndStudent(day, instructor, student)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The student is already entered for this instructor");
        }
        WinchTraining training = new WinchTraining();
        training.setDay(day);
        training.setInstructor(instructor);
        training.setInstructorName(instructor.getFullname());
        training.setStudent(student);
        training.setLaunches(request.launches());
        training.setCreatedBy(actor);
        try {
            trainingRepository.saveAndFlush(training);
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The student is already entered for this instructor");
        }
        log.info("User {} entered {} launches of student {} with instructor {} on {}", currentUser.getUsername(), request.launches(),
                student.getId(), instructor.getId(), date);
        return changed(day, currentUser);
    }

    private WinchTraining editableTraining(String id, UserDetailsImpl currentUser) {
        WinchTraining training = trainingRepository.findById(id).orElseThrow(() -> MaintenanceAccess.notFound("Training"));
        if (!isTrainingEditable(training, trainingRoles.memberOf(currentUser).orElse(null), access.canManageWinch(currentUser))) {
            throw new AccessDeniedException("Only the instructor (today) or winch book administrators change this entry");
        }
        return training;
    }

    /** Changes the launches of a student; the instructor today, winch book administrators on every day. */
    @Transactional
    public DayDetail setTrainingLaunches(String id, int launches, UserDetailsImpl currentUser) {
        WinchTraining training = editableTraining(id, currentUser);
        training.setLaunches(launches);
        training.setUpdatedBy(access.currentUser(currentUser));
        training.setUpdatedAt(Instant.now());
        trainingRepository.saveAndFlush(training);
        return changed(training.getDay(), currentUser);
    }

    /** Removes a student from a day; the instructor today, winch book administrators on every day. */
    @Transactional
    public DayDetail deleteTraining(String id, UserDetailsImpl currentUser) {
        WinchTraining training = editableTraining(id, currentUser);
        WinchDay day = training.getDay();
        trainingRepository.delete(training);
        trainingRepository.flush();
        return afterRemoval(day, currentUser);
    }

    private static List<Person> sortedPeople(Set<User> users, Names names) {
        return users.stream().map(names::of).sorted(Comparator.comparing(Person::name, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    private static OptionRef ref(WinchOption option) {
        return new OptionRef(option.getId(), option.getName(), option.isActive());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
