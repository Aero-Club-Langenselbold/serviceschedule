package de.ct.manager.schedule.logbook;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.achievement.AchievementService;
import de.ct.manager.schedule.achievement.Achievements;
import de.ct.manager.schedule.logbook.LogbookDtos.ChangeResponse;
import de.ct.manager.schedule.logbook.LogbookDtos.LinkedDefect;
import de.ct.manager.schedule.logbook.LogbookDtos.LogbookEntryRequest;
import de.ct.manager.schedule.logbook.LogbookDtos.LogbookEntryResponse;
import de.ct.manager.schedule.logbook.LogbookDtos.MaterialRequest;
import de.ct.manager.schedule.logbook.LogbookDtos.MaterialResponse;
import de.ct.manager.schedule.logbook.LogbookDtos.PhotoResponse;
import de.ct.manager.schedule.maintenance.InventoryCounting;
import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.maintenance.MaintenanceAccess.Names;
import de.ct.manager.schedule.maintenance.MaintenanceAircraft;
import de.ct.manager.schedule.maintenance.MaintenanceAircraftRepository;
import de.ct.manager.schedule.maintenance.MaintenanceDefect;
import de.ct.manager.schedule.maintenance.MaintenanceDefectRepository;
import de.ct.manager.schedule.maintenance.MaintenanceDefectService;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import de.ct.manager.schedule.maintenance.MaintenanceInventoryItem;
import de.ct.manager.schedule.maintenance.MaintenanceInventoryItemRepository;
import de.ct.manager.schedule.maintenance.MaintenanceInventoryService;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.ModuleAccess;
import de.ct.manager.schedule.user.MembershipService;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRepository;
import de.ct.manager.schedule.util.AbstractPersistentEntity;
import de.ct.manager.schedule.util.ClubClock;
import de.ct.manager.schedule.util.PhotoUpload;
import lombok.extern.slf4j.Slf4j;

/**
 * The logbook of every aircraft and other equipment, and of what happened without equipment (incidents).
 * <ul>
 * <li>Every signed in user (kiosk sessions too) reads the logbook and writes entries; past days may be filled in, future
 * ones not.</li>
 * <li>The creator, the people who did the work and maintenance administrators edit and delete an entry and its photos.</li>
 * <li>Linked defects belong to the same aircraft; linking and unlinking is written to the activity log of the defect,
 * signed off defects can be linked too. On request the linked open defects are reported as done.</li>
 * <li>Material of items counted as COUNT is booked out of the inventory and back in when the entry uses less or is
 * deleted.</li>
 * </ul>
 */
@Service
@Slf4j
public class LogbookService {

    private final LogbookEntryRepository entryRepository;
    private final LogbookPhotoRepository photoRepository;
    private final LogbookPhotoContentRepository contentRepository;
    private final MaintenanceAircraftRepository aircraftRepository;
    private final MaintenanceDefectRepository defectRepository;
    private final MaintenanceInventoryItemRepository itemRepository;
    private final MaintenanceDefectService defectService;
    private final MaintenanceInventoryService inventoryService;
    private final UserRepository userRepository;
    private final MembershipService memberships;
    private final MaintenanceAccess access;
    private final ClubClock clock;
    private final AchievementService achievements;
    private final ModuleAccess modules;

    public LogbookService(LogbookEntryRepository entryRepository, LogbookPhotoRepository photoRepository, LogbookPhotoContentRepository contentRepository,
            MaintenanceAircraftRepository aircraftRepository, MaintenanceDefectRepository defectRepository, MaintenanceInventoryItemRepository itemRepository,
            MaintenanceDefectService defectService, MaintenanceInventoryService inventoryService, UserRepository userRepository, MembershipService memberships, MaintenanceAccess access,
            ClubClock clock, AchievementService achievements,
            ModuleAccess modules) {
        this.entryRepository = entryRepository;
        this.photoRepository = photoRepository;
        this.contentRepository = contentRepository;
        this.aircraftRepository = aircraftRepository;
        this.defectRepository = defectRepository;
        this.itemRepository = itemRepository;
        this.defectService = defectService;
        this.inventoryService = inventoryService;
        this.userRepository = userRepository;
        this.memberships = memberships;
        this.access = access;
        this.clock = clock;
        this.achievements = achievements;
        this.modules = modules;
    }

    /** The filter {@code aircraftId} for the entries without equipment. */
    public static final String NO_AIRCRAFT = "none";

    public LocalDate today() {
        return clock.today();
    }

    // --- reading

    /** The logbook, latest day first; every filter is optional. */
    @Transactional(readOnly = true)
    public Page<LogbookEntryResponse> search(String aircraftId, LogbookKind kind, LocalDate from, LocalDate to, String defectId, Pageable pageable,
            UserDetailsImpl currentUser) {
        String aircraft = blankToNull(aircraftId);
        boolean withoutAircraft = NO_AIRCRAFT.equals(aircraft);
        Page<LogbookEntry> page = entryRepository.search(withoutAircraft ? null : aircraft, withoutAircraft, kind, from, to, blankToNull(defectId), pageable);
        Map<String, LogbookEntryResponse> responses = toResponses(page.getContent(), currentUser).stream()
                .collect(Collectors.toMap(LogbookEntryResponse::id, response -> response));
        return page.map(entry -> responses.get(entry.getId()));
    }

    @Transactional(readOnly = true)
    public LogbookEntryResponse getEntry(String id, UserDetailsImpl currentUser) {
        return toResponse(find(id), currentUser);
    }

    /** Everybody who can be named as having done the work: all users that are not deleted, by name. */
    @Transactional(readOnly = true)
    public List<Person> getPeople() {
        List<User> users = userRepository.findAllMembers();
        Names names = access.names(users);
        return users.stream().map(names::of)
                .sorted(Comparator.comparing(person -> Objects.requireNonNullElse(person.name(), ""), String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    // --- writing

    @Transactional
    public LogbookEntryResponse create(LogbookEntryRequest request, UserDetailsImpl currentUser) {
        User actor = access.currentUser(currentUser);
        LogbookEntry entry = new LogbookEntry();
        entry.setCreatedBy(actor);
        apply(entry, request, actor);
        LogbookEntry saved = entryRepository.saveAndFlush(entry);
        achievements.award(actor, Achievements.LOGBOOK_ENTRY_WRITTEN);
        log.info("User {} wrote logbook entry '{}' for {}", currentUser.getUsername(), saved.getSummary(), label(saved));
        return toResponse(saved, currentUser);
    }

    @Transactional
    public LogbookEntryResponse update(String id, LogbookEntryRequest request, UserDetailsImpl currentUser) {
        LogbookEntry entry = find(id);
        requireEditable(entry, currentUser);
        if (request.version() != null && !request.version().equals(entry.getVersion())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The entry was changed by somebody else in the meantime");
        }
        User actor = access.currentUser(currentUser);
        apply(entry, request, actor);
        entry.setUpdatedBy(actor);
        entry.setUpdatedAt(Instant.now());
        LogbookEntry saved = entryRepository.saveAndFlush(entry);
        log.info("User {} updated logbook entry '{}' of {}", currentUser.getUsername(), saved.getSummary(), label(saved));
        return toResponse(saved, currentUser);
    }

    /** Books the material back into the stock and notes in the activity log of the linked defects that the entry is gone. */
    @Transactional
    public void delete(String id, UserDetailsImpl currentUser) {
        LogbookEntry entry = find(id);
        requireEditable(entry, currentUser);
        User actor = access.currentUser(currentUser);
        entry.getMaterials().forEach(material -> book(material.getItem(), -booked(material), actor));
        entry.getDefects().forEach(defect -> defectService.logbookLinked(defect, actor, entry.getSummary(), false));
        entryRepository.delete(entry);
        log.info("User {} deleted logbook entry '{}' of {}", currentUser.getUsername(), entry.getSummary(), label(entry));
    }

    // --- photos

    @Transactional
    public LogbookEntryResponse addPhoto(String entryId, MultipartFile file, UserDetailsImpl currentUser) {
        LogbookEntry entry = find(entryId);
        requireEditable(entry, currentUser);
        PhotoUpload upload = PhotoUpload.of(file);
        LogbookPhoto photo = new LogbookPhoto();
        photo.setEntry(entry);
        photo.setUploadedBy(access.currentUser(currentUser));
        achievements.award(photo.getUploadedBy(), Achievements.PHOTO_UPLOADED);
        photo.setFilename(upload.filename());
        photo.setContentType(upload.contentType());
        photo.setSize(upload.data().length);
        photo = photoRepository.save(photo);
        LogbookPhotoContent content = new LogbookPhotoContent();
        content.setPhoto(photo);
        content.setData(upload.data());
        contentRepository.save(content);
        log.info("User {} added a photo to logbook entry '{}'", currentUser.getUsername(), entry.getSummary());
        return toResponse(entry, currentUser);
    }

    public record PhotoData(String contentType, String filename, byte[] data) {
    }

    @Transactional(readOnly = true)
    public PhotoData getPhoto(String id) {
        LogbookPhoto photo = photoRepository.findById(id).orElseThrow(() -> MaintenanceAccess.notFound("Photo"));
        LogbookPhotoContent content = contentRepository.findByPhoto(photo).orElseThrow(() -> MaintenanceAccess.notFound("Photo"));
        return new PhotoData(photo.getContentType(), photo.getFilename(), content.getData());
    }

    @Transactional
    public LogbookEntryResponse deletePhoto(String id, UserDetailsImpl currentUser) {
        LogbookPhoto photo = photoRepository.findById(id).orElseThrow(() -> MaintenanceAccess.notFound("Photo"));
        LogbookEntry entry = photo.getEntry();
        requireEditable(entry, currentUser);
        photoRepository.delete(photo);
        photoRepository.flush();
        log.info("User {} deleted the photo {} of logbook entry '{}'", currentUser.getUsername(), id, entry.getSummary());
        return toResponse(entry, currentUser);
    }

    // --- applying a request

    private void apply(LogbookEntry entry, LogbookEntryRequest request, User actor) {
        String aircraftId = blankToNull(request.aircraftId());
        MaintenanceAircraft aircraft = aircraftId == null ? null : aircraftRepository.findById(aircraftId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown aircraft"));
        if (request.date().isAfter(today())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Logbook entries cannot be dated in the future");
        }
        if (request.kind() == LogbookKind.WINCH_BOOK) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Entries of the winch book are written in the winch book");
        }
        if (request.kind() == LogbookKind.CHANGE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Records of changes are written by the application");
        }
        if (request.kind() == LogbookKind.FLIGHT_OPS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The days of the flight operations are written by the flight operations");
        }
        if (aircraft == null && !request.kind().allowsNoEquipment()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only incidents can be written without equipment");
        }
        entry.setAircraft(aircraft);
        entry.setDate(request.date());
        entry.setKind(request.kind());
        entry.setSummary(request.summary().strip());
        entry.setDetails(blankToNull(request.details()));
        applyPerformers(entry, request.performerIds());
        applyMaterials(entry, request.materials() == null ? List.of() : request.materials(), aircraft, actor);
        applyDefects(entry, request.defectIds() == null ? Set.of() : request.defectIds(), aircraft, actor, request.markDefectsDone());
    }

    /** Deleted users may stay on an entry (it keeps its history), but cannot be added anew. */
    private void applyPerformers(LogbookEntry entry, Set<String> performerIds) {
        List<User> wanted = userRepository.findAllById(performerIds);
        Set<String> members = memberships.memberIds(wanted);
        Set<String> before = ids(entry.getPerformers());
        if (wanted.size() != performerIds.size() || wanted.stream().anyMatch(user -> !members.contains(user.getId()) && !before.contains(user.getId()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown user");
        }
        // replace the content, Hibernate tracks the collection instance
        entry.getPerformers().clear();
        entry.getPerformers().addAll(wanted);
    }

    private void applyDefects(LogbookEntry entry, Set<String> defectIds, MaintenanceAircraft aircraft, User actor, boolean markDone) {
        List<MaintenanceDefect> wanted = defectRepository.findAllById(defectIds);
        if (wanted.size() != defectIds.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown defect");
        }
        if (wanted.stream().anyMatch(defect -> aircraft == null || !defect.getAircraft().getId().equals(aircraft.getId()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Defects must belong to the aircraft of the entry");
        }
        Set<String> before = ids(entry.getDefects());
        if (markDone && !wanted.isEmpty() || !before.containsAll(defectIds)) {
            modules.requireForReference(ClubModule.DEFECTS);
        }
        Set<String> after = wanted.stream().map(MaintenanceDefect::getId).collect(Collectors.toSet());
        entry.getDefects().stream().filter(defect -> !after.contains(defect.getId())).sorted(Comparator.comparing(MaintenanceDefect::getTitle))
                .forEach(removed -> defectService.logbookLinked(removed, actor, entry.getSummary(), false));
        wanted.stream().filter(defect -> !before.contains(defect.getId())).sorted(Comparator.comparing(MaintenanceDefect::getTitle))
                .forEach(added -> defectService.logbookLinked(added, actor, entry.getSummary(), true));
        // before they go into the set: marking done changes the status, which is part of the hash code
        if (markDone) {
            wanted.forEach(defect -> defectService.markDoneFromLogbook(defect, actor));
        }
        entry.getDefects().clear();
        entry.getDefects().addAll(wanted);
    }

    /**
     * Lines with an id are kept (their item may be gone meanwhile), lines with an item id are added; every other line is
     * removed. The stock follows the difference of every line.
     */
    private void applyMaterials(LogbookEntry entry, List<MaterialRequest> requests, MaintenanceAircraft aircraft, User actor) {
        Map<String, LogbookMaterial> existing = entry.getMaterials().stream().collect(Collectors.toMap(LogbookMaterial::getId, material -> material));
        Set<String> newItemIds = requests.stream().filter(request -> request.id() == null).map(MaterialRequest::itemId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        if (!newItemIds.isEmpty()) {
            // lines from before the inventory was switched off stay
            modules.requireForReference(ClubModule.INVENTORY);
        }
        Map<String, MaintenanceInventoryItem> newItems = itemRepository.findAllById(newItemIds).stream()
                .collect(Collectors.toMap(MaintenanceInventoryItem::getId, item -> item));

        // entities compare by their (changing) fields, so the lines are tracked by identity
        List<LogbookMaterial> result = new ArrayList<>();
        Set<LogbookMaterial> kept = Collections.newSetFromMap(new IdentityHashMap<>());
        Map<LogbookMaterial, Integer> bookedBefore = new IdentityHashMap<>();
        Set<String> usedItems = new HashSet<>();
        for (MaterialRequest request : requests) {
            LogbookMaterial material;
            if (request.id() != null) {
                material = existing.get(request.id());
                if (material == null || !kept.add(material)) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown material line");
                }
                bookedBefore.put(material, booked(material));
            } else {
                MaintenanceInventoryItem item = request.itemId() == null ? null : newItems.get(request.itemId());
                if (item == null) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown inventory item");
                }
                if (!item.fits(aircraft)) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The item does not fit the aircraft");
                }
                material = new LogbookMaterial();
                material.setEntry(entry);
                material.setItem(item);
                bookedBefore.put(material, 0);
                // material from the inventory noted in the logbook
                achievements.award(actor, Achievements.INVENTORY_USED);
            }
            MaintenanceInventoryItem item = material.getItem();
            if (item != null) {
                if (!usedItems.add(item.getId())) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An item can be listed only once");
                }
                boolean counted = item.getCounting() == InventoryCounting.COUNT;
                if (counted && request.quantity() == null) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The quantity of " + item.getName() + " is missing");
                }
                material.setItemName(item.getName());
                material.setUnit(counted ? item.getUnit() : null);
                material.setQuantity(counted ? request.quantity() : null);
            }
            material.setPosition(result.size());
            result.add(material);
        }

        // removed lines go back into the stock, kept and new ones book their difference
        entry.getMaterials().stream().filter(material -> !kept.contains(material))
                .forEach(material -> book(material.getItem(), -booked(material), actor));
        result.forEach(material -> book(material.getItem(), booked(material) - bookedBefore.get(material), actor));
        entry.getMaterials().clear();
        entry.getMaterials().addAll(result);
    }

    /** What a line has taken out of the stock: its quantity, as long as the item still exists and is counted in units. */
    private static int booked(LogbookMaterial material) {
        MaintenanceInventoryItem item = material.getItem();
        return item != null && item.getCounting() == InventoryCounting.COUNT && material.getQuantity() != null ? material.getQuantity() : 0;
    }

    private void book(MaintenanceInventoryItem item, int amount, User actor) {
        if (item != null) {
            inventoryService.bookForLogbook(item, amount, actor);
        }
    }

    // --- access

    private LogbookEntry find(String id) {
        return entryRepository.findById(id).orElseThrow(() -> MaintenanceAccess.notFound("Logbook entry"));
    }

    /**
     * The creator, the people who did the work and maintenance administrators; nobody changes a day of the winch book
     * here, nor a record of a change.
     */
    private boolean isEditable(LogbookEntry entry, UserDetailsImpl currentUser) {
        return !entry.isFromWinchBook() && !entry.isFromFlightOps() && !entry.isChangeRecord() && (access.canManage(currentUser) || MaintenanceAccess.isSameUser(entry.getCreatedBy(), currentUser)
                || entry.getPerformers().stream().anyMatch(user -> MaintenanceAccess.isSameUser(user, currentUser)));
    }

    private void requireEditable(LogbookEntry entry, UserDetailsImpl currentUser) {
        if (entry.isFromWinchBook()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The entry follows the winch book, change the day there");
        }
        if (entry.isFromFlightOps()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The entry follows the flight operations, which are recorded there");
        }
        if (entry.isChangeRecord()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A record of a change is kept as it was written");
        }
        if (!isEditable(entry, currentUser)) {
            throw new AccessDeniedException("Only the creator, the people who did the work and maintenance administrators change an entry");
        }
    }

    // --- responses

    private LogbookEntryResponse toResponse(LogbookEntry entry, UserDetailsImpl currentUser) {
        return toResponses(List.of(entry), currentUser).get(0);
    }

    /** Responses of several entries with one query for the photos and one for the names. */
    private List<LogbookEntryResponse> toResponses(List<LogbookEntry> entries, UserDetailsImpl currentUser) {
        if (entries.isEmpty()) {
            return List.of();
        }
        Map<String, List<LogbookPhoto>> photos = photoRepository.findAllByEntryInOrderByUploadedAtAsc(entries).stream()
                .collect(Collectors.groupingBy(photo -> photo.getEntry().getId()));
        Names names = access.names(Stream.concat(entries.stream()
                .flatMap(entry -> Stream.concat(Stream.of(entry.getCreatedBy(), entry.getUpdatedBy()), entry.getPerformers().stream())),
                photos.values().stream().flatMap(List::stream).map(LogbookPhoto::getUploadedBy)).toList());
        List<LogbookEntryResponse> result = new ArrayList<>();
        for (LogbookEntry entry : entries) {
            result.add(toResponse(entry, photos.getOrDefault(entry.getId(), List.of()), names, isEditable(entry, currentUser)));
        }
        return result;
    }

    private static LogbookEntryResponse toResponse(LogbookEntry entry, List<LogbookPhoto> photos, Names names, boolean editable) {
        MaintenanceAircraft aircraft = entry.getAircraft();
        List<Person> performers = entry.getPerformers().stream().map(names::of)
                .sorted(Comparator.comparing(person -> Objects.requireNonNullElse(person.name(), ""), String.CASE_INSENSITIVE_ORDER)).toList();
        List<MaterialResponse> materials = entry.getMaterials().stream()
                .map(material -> new MaterialResponse(material.getId(), material.getItem() == null ? null : material.getItem().getId(), material.getItemName(),
                        material.getUnit(), material.getItem() == null ? null : material.getItem().getCounting(), material.getQuantity()))
                .toList();
        List<LinkedDefect> defects = entry.getDefects().stream()
                .sorted(Comparator.comparing(MaintenanceDefect::getReportedAt))
                .map(defect -> new LinkedDefect(defect.getId(), defect.getTitle(), defect.getStatus(), defect.getSignedAt() != null))
                .toList();
        List<PhotoResponse> photoResponses = photos.stream()
                .map(photo -> new PhotoResponse(photo.getId(), photo.getFilename(), photo.getContentType(), photo.getSize(), names.of(photo.getUploadedBy()),
                        photo.getUploadedAt(), editable))
                .toList();
        return new LogbookEntryResponse(entry.getId(), entry.getVersion(), aircraft == null ? null : aircraft.getId(),
                aircraft == null ? null : aircraft.getRegistration() + " · " + aircraft.getType(),
                entry.getDate(), entry.getKind(), entry.getSummary(), entry.getDetails(), performers, materials, defects, photoResponses,
                names.of(entry.getCreatedBy()), entry.getCreatedAt(), names.of(entry.getUpdatedBy()), entry.getUpdatedAt(), editable, editable,
                entry.isFromWinchBook(), entry.isIncompatibleMaterial(),
                entry.isChangeRecord() ? new ChangeResponse(entry.getChangeAction(), LogbookChanges.lines(entry)) : null,
                entry.isFromFlightOps() ? entry.getFlightOpsDay().getDate() : null);
    }

    /** For the log: the registration of the equipment, or that there is none. */
    private static String label(LogbookEntry entry) {
        return entry.getAircraft() == null ? "no equipment" : entry.getAircraft().getRegistration();
    }

    private static Set<String> ids(Collection<? extends AbstractPersistentEntity> entities) {
        return entities.stream().map(AbstractPersistentEntity::getId).collect(Collectors.toSet());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
