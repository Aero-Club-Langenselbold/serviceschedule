package de.ct.manager.schedule.operations;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.maintenance.MaintenanceAccess.Names;
import de.ct.manager.schedule.operations.OperationsDocuments.Download;
import de.ct.manager.schedule.operations.OperationsDocuments.Upload;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.ContactItem;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.ContactView;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.ContactsRequest;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.DirectionItem;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.DirectionRopes;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.DirectionView;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.DirectionsRequest;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.DocumentView;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.NamedView;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.OperationsAccess;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.OperationsSettings;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.RopeAssignment;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.RopeAssignmentRequest;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.RopePlace;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.RopePositionItem;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.RopePositionsRequest;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.RopeView;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.SectorItem;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.SectorView;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.SectorsRequest;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.RoleSettings;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.RolesRequest;
import de.ct.manager.schedule.operations.OperationsSettingsDtos.ServiceRef;
import de.ct.manager.schedule.service.ServiceRepository;
import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.winch.WinchRope;
import de.ct.manager.schedule.winch.WinchRopePosition;
import de.ct.manager.schedule.winch.WinchRopePositionRepository;
import de.ct.manager.schedule.winch.WinchRopeRepository;
import lombok.extern.slf4j.Slf4j;

/**
 * The operations settings ("Betriebseinstellungen"), kept by operations administrators: which services give the roles
 * of the operations ({@link OperationsRoles}), the operating directions, sectors, contacts and documents of the flight
 * operations and where the ropes of the winch lie. Lists are replaced as a whole: entries with an id are kept (unknown
 * ids {@code 400}), without one they are new, missing ones go; names are unique ignoring case ({@code 400}). What the
 * flight operations recorded keeps its names, so removing an entry changes nothing that was recorded.
 */
@Service
@Slf4j
public class OperationsSettingsService {

    private final OperationsRoleServiceRepository roleServiceRepository;
    private final ServiceRepository serviceRepository;
    private final OperationsRoles roles;
    private final MaintenanceAccess access;
    private final OperationsSettingRepository settingRepository;
    private final OperationsDirectionRepository directionRepository;
    private final OperationsSectorRepository sectorRepository;
    private final OperationsContactRepository contactRepository;
    private final OperationsDocumentRepository documentRepository;
    private final OperationsDocumentContentRepository contentRepository;
    private final OperationsDirectionRopeRepository directionRopeRepository;
    private final WinchRopePositionRepository positionRepository;
    private final WinchRopeRepository ropeRepository;

    public OperationsSettingsService(OperationsRoleServiceRepository roleServiceRepository, ServiceRepository serviceRepository, OperationsRoles roles,
            MaintenanceAccess access, OperationsSettingRepository settingRepository, OperationsDirectionRepository directionRepository,
            OperationsSectorRepository sectorRepository, OperationsContactRepository contactRepository, OperationsDocumentRepository documentRepository,
            OperationsDocumentContentRepository contentRepository, OperationsDirectionRopeRepository directionRopeRepository,
            WinchRopePositionRepository positionRepository, WinchRopeRepository ropeRepository) {
        this.roleServiceRepository = roleServiceRepository;
        this.serviceRepository = serviceRepository;
        this.roles = roles;
        this.access = access;
        this.settingRepository = settingRepository;
        this.directionRepository = directionRepository;
        this.sectorRepository = sectorRepository;
        this.contactRepository = contactRepository;
        this.documentRepository = documentRepository;
        this.contentRepository = contentRepository;
        this.directionRopeRepository = directionRopeRepository;
        this.positionRepository = positionRepository;
        this.ropeRepository = ropeRepository;
    }

    /** Operations administrators (administrators through the role hierarchy). */
    public void requireSettings(UserDetailsImpl currentUser) {
        if (!access.canManageOperations(currentUser)) {
            throw new AccessDeniedException("Operations administrators only");
        }
    }

    @Transactional(readOnly = true)
    public OperationsAccess access(UserDetailsImpl currentUser) {
        return new OperationsAccess(roles.canRunFlightOperations(currentUser), roles.canApproveChecklists(currentUser), access.canManageOperations(currentUser),
                roles.has(currentUser, OperationsRole.FLIGHT_DIRECTOR), roles.has(currentUser, OperationsRole.FLIGHT_INSTRUCTOR));
    }

    @Transactional(readOnly = true)
    public RoleSettings getRoles(UserDetailsImpl currentUser) {
        requireSettings(currentUser);
        return roleSettings();
    }

    @Transactional
    public RoleSettings saveRoles(RolesRequest request, UserDetailsImpl currentUser) {
        requireSettings(currentUser);
        replace(OperationsRole.FLIGHT_DIRECTOR, request.flightDirectorServiceIds());
        replace(OperationsRole.FLIGHT_INSTRUCTOR, request.flightInstructorServiceIds());
        log.info("User {} set the services of the operations roles", currentUser.getUsername());
        return roleSettings();
    }

    private void replace(OperationsRole role, Set<String> serviceIds) {
        List<de.ct.manager.schedule.service.Service> services = serviceRepository.findAllById(serviceIds);
        if (services.size() != serviceIds.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown service");
        }
        List<OperationsRoleService> existing = roleServiceRepository.findAllByRole(role);
        roleServiceRepository.deleteAll(existing.stream().filter(assignment -> !serviceIds.contains(assignment.getService().getId())).toList());
        roleServiceRepository.flush();
        Set<String> kept = existing.stream().map(assignment -> assignment.getService().getId()).collect(java.util.stream.Collectors.toSet());
        services.stream().filter(service -> !kept.contains(service.getId())).forEach(service -> {
            OperationsRoleService assignment = new OperationsRoleService();
            assignment.setRole(role);
            assignment.setService(service);
            roleServiceRepository.save(assignment);
        });
        roleServiceRepository.flush();
    }

    private RoleSettings roleSettings() {
        List<ServiceRef> services = serviceRepository.findAll().stream().map(OperationsSettingsService::ref)
                .sorted(Comparator.comparing(ServiceRef::name, String.CASE_INSENSITIVE_ORDER)).toList();
        return new RoleSettings(refs(OperationsRole.FLIGHT_DIRECTOR), refs(OperationsRole.FLIGHT_INSTRUCTOR), services);
    }

    private List<ServiceRef> refs(OperationsRole role) {
        return roleServiceRepository.findAllByRole(role).stream().map(assignment -> ref(assignment.getService()))
                .sorted(Comparator.comparing(ServiceRef::name, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    private static ServiceRef ref(de.ct.manager.schedule.service.Service service) {
        return new ServiceRef(service.getId(), service.getServicename());
    }

    // --- the settings of the flight operations

    @Transactional
    public OperationsSettings getSettings(UserDetailsImpl currentUser) {
        requireSettings(currentUser);
        return settings();
    }

    @Transactional
    public OperationsSettings saveDirections(DirectionsRequest request, UserDetailsImpl currentUser) {
        requireSettings(currentUser);
        unique(request.directions().stream().map(DirectionItem::name).toList());
        replace(directionRepository.findAllByOrderByPositionAsc(), request.directions(), DirectionItem::id, OperationsDirection::new, directionRepository,
                (direction, item, position) -> {
                    direction.setName(item.name().strip());
                    direction.setPosition(position);
                }, direction -> direction.setName(direction.getId().substring(0, 20)));
        log.info("User {} saved the operating directions", currentUser.getUsername());
        return settings();
    }

    @Transactional
    public OperationsSettings saveSectors(SectorsRequest request, UserDetailsImpl currentUser) {
        requireSettings(currentUser);
        unique(request.sectors().stream().map(SectorItem::name).toList());
        replace(sectorRepository.findAllByOrderByPositionAsc(), request.sectors(), SectorItem::id, OperationsSector::new, sectorRepository,
                (sector, item, position) -> {
                    sector.setName(item.name().strip());
                    sector.setDescription(blankToNull(item.description()));
                    sector.setPosition(position);
                }, sector -> sector.setName(sector.getId()));
        log.info("User {} saved the sectors", currentUser.getUsername());
        return settings();
    }

    @Transactional
    public OperationsSettings saveContacts(ContactsRequest request, UserDetailsImpl currentUser) {
        requireSettings(currentUser);
        replace(contactRepository.findAllByOrderByPositionAsc(), request.contacts(), ContactItem::id, OperationsContact::new, contactRepository,
                (contact, item, position) -> {
                    contact.setKind(item.kind());
                    contact.setName(item.name().strip());
                    contact.setPhone(blankToNull(item.phone()));
                    contact.setNote(blankToNull(item.note()));
                    contact.setPosition(position);
                });
        log.info("User {} saved the contacts of the operations", currentUser.getUsername());
        return settings();
    }

    @Transactional
    public OperationsSettings saveRopePositions(RopePositionsRequest request, UserDetailsImpl currentUser) {
        requireSettings(currentUser);
        unique(request.positions().stream().map(RopePositionItem::name).toList());
        // ropes in a removed position lie nowhere (the database does the same, but the ropes are loaded already)
        Set<String> kept = request.positions().stream().map(RopePositionItem::id).filter(id -> id != null).collect(Collectors.toSet());
        directionRopeRepository.deleteAll(directionRopeRepository.findAllBy().stream().filter(row -> !kept.contains(row.getRopePosition().getId())).toList());
        List<WinchRope> freed = ropeRepository.findAll().stream().filter(rope -> rope.getRopePosition() != null && !kept.contains(rope.getRopePosition().getId())).toList();
        freed.forEach(rope -> rope.setRopePosition(null));
        ropeRepository.saveAll(freed);
        replace(positionRepository.findAllByOrderByPositionAsc(), request.positions(), RopePositionItem::id, WinchRopePosition::new, positionRepository,
                (ropePosition, item, position) -> {
                    ropePosition.setName(item.name().strip());
                    ropePosition.setPosition(position);
                }, ropePosition -> ropePosition.setName(ropePosition.getId()));
        log.info("User {} saved the positions of the ropes", currentUser.getUsername());
        return settings();
    }

    /**
     * Where the ropes in use lie: the fixed positions (what is counted for a rope belongs to it) and which rope gives a
     * position its name in every direction; a position holds one rope at a time
     * per direction ({@code 400}), unknown ropes, positions or directions {@code 400}. Ropes left out keep no position.
     */
    @Transactional
    public OperationsSettings saveRopeAssignment(RopeAssignmentRequest request, UserDetailsImpl currentUser) {
        requireSettings(currentUser);
        Map<String, WinchRope> ropes = ropeRepository.findInUse().stream().collect(Collectors.toMap(WinchRope::getId, Function.identity()));
        Map<String, WinchRopePosition> positions = positionRepository.findAll().stream().collect(Collectors.toMap(WinchRopePosition::getId, Function.identity()));
        Map<String, OperationsDirection> directions = directionRepository.findAll().stream().collect(Collectors.toMap(OperationsDirection::getId, Function.identity()));
        Map<String, WinchRopePosition> fixed = resolve(request.fixed(), ropes, positions);
        Map<OperationsDirection, Map<String, WinchRopePosition>> perDirection = new HashMap<>();
        for (DirectionRopes item : request.directions()) {
            OperationsDirection direction = directions.get(item.directionId());
            if (direction == null || perDirection.containsKey(direction)) {
                throw badRequest("Unknown direction");
            }
            perDirection.put(direction, resolve(item.ropes(), ropes, positions));
        }

        if (request.followDirection() && fixed.isEmpty()) {
            // what is counted needs a place of its own: without any it is the one of the first direction with ropes
            directionRepository.findAllByOrderByPositionAsc().stream().map(perDirection::get).filter(assigned -> assigned != null && !assigned.isEmpty())
                    .findFirst().ifPresent(fixed::putAll);
        }
        ropes.values().forEach(rope -> rope.setRopePosition(fixed.get(rope.getId())));
        ropeRepository.saveAll(ropes.values());
        directionRopeRepository.deleteAll(directionRopeRepository.findAllBy());
        directionRopeRepository.flush();
        perDirection.forEach((direction, assignment) -> assignment.forEach((ropeId, position) -> {
            OperationsDirectionRope row = new OperationsDirectionRope();
            row.setDirection(direction);
            row.setRope(ropes.get(ropeId));
            row.setRopePosition(position);
            directionRopeRepository.save(row);
        }));
        OperationsSetting setting = settingRepository.current();
        setting.setRopePositionsFollowDirection(request.followDirection());
        settingRepository.save(setting);
        log.info("User {} saved where the ropes lie", currentUser.getUsername());
        return settings();
    }

    /** Rope → position of a list; ropes without position are left out, a position used twice is {@code 400}. */
    private static Map<String, WinchRopePosition> resolve(List<RopeAssignment> assignments, Map<String, WinchRope> ropes, Map<String, WinchRopePosition> positions) {
        Map<String, WinchRopePosition> result = new HashMap<>();
        Set<String> usedPositions = new HashSet<>();
        for (RopeAssignment assignment : assignments) {
            if (!ropes.containsKey(assignment.ropeId()) || result.containsKey(assignment.ropeId())) {
                throw badRequest("Unknown rope");
            }
            if (assignment.positionId() == null) {
                continue;
            }
            WinchRopePosition position = positions.get(assignment.positionId());
            if (position == null) {
                throw badRequest("Unknown position");
            }
            if (!usedPositions.add(position.getId())) {
                throw badRequest("Two ropes cannot lie in the same position");
            }
            result.put(assignment.ropeId(), position);
        }
        return result;
    }

    // --- documents

    @Transactional
    public OperationsSettings uploadDocument(String title, MultipartFile file, UserDetailsImpl currentUser) {
        requireSettings(currentUser);
        if (title == null || title.isBlank() || title.strip().length() > 200) {
            throw badRequest("The title is required (at most 200 characters)");
        }
        Upload upload = Upload.of(file);
        List<OperationsDocument> documents = documentRepository.findAllByOrderByPositionAsc();
        OperationsDocument document = new OperationsDocument();
        document.setTitle(title.strip());
        document.setFileName(upload.fileName());
        document.setContentType(upload.contentType());
        document.setSizeBytes(upload.data().length);
        document.setPosition(documents.isEmpty() ? 0 : documents.get(documents.size() - 1).getPosition() + 1);
        document.setUploadedBy(access.currentUser(currentUser));
        documentRepository.save(document);
        OperationsDocumentContent content = new OperationsDocumentContent();
        content.setDocument(document);
        content.setData(upload.data());
        contentRepository.save(content);
        log.info("User {} uploaded the document '{}' of the operations", currentUser.getUsername(), document.getTitle());
        return settings();
    }

    @Transactional
    public OperationsSettings renameDocument(String id, String title, UserDetailsImpl currentUser) {
        requireSettings(currentUser);
        OperationsDocument document = document(id);
        document.setTitle(title.strip());
        documentRepository.save(document);
        return settings();
    }

    /** Every document exactly once in the new order, else {@code 400}. */
    @Transactional
    public OperationsSettings orderDocuments(List<String> ids, UserDetailsImpl currentUser) {
        requireSettings(currentUser);
        List<OperationsDocument> documents = documentRepository.findAllByOrderByPositionAsc();
        if (ids.size() != documents.size() || !new HashSet<>(ids).equals(documents.stream().map(OperationsDocument::getId).collect(Collectors.toSet()))) {
            throw badRequest("Every document has to be listed exactly once");
        }
        documents.forEach(document -> document.setPosition(ids.indexOf(document.getId())));
        documentRepository.saveAll(documents);
        return settings();
    }

    @Transactional
    public OperationsSettings deleteDocument(String id, UserDetailsImpl currentUser) {
        requireSettings(currentUser);
        OperationsDocument document = document(id);
        contentRepository.findByDocument(document).ifPresent(contentRepository::delete);
        documentRepository.delete(document);
        log.info("User {} deleted the document '{}' of the operations", currentUser.getUsername(), document.getTitle());
        return settings();
    }

    /** For flight directors and operations administrators ({@code 403} for others, {@code 404} unknown). */
    @Transactional(readOnly = true)
    public Download download(String id, UserDetailsImpl currentUser) {
        if (!roles.canRunFlightOperations(currentUser)) {
            throw new AccessDeniedException("Flight directors and operations administrators only");
        }
        OperationsDocument document = document(id);
        byte[] data = contentRepository.findByDocument(document).map(OperationsDocumentContent::getData)
                .orElseThrow(() -> MaintenanceAccess.notFound("Document"));
        return new Download(OperationsDocuments.downloadName(document), document.getContentType(), data);
    }

    private OperationsDocument document(String id) {
        return documentRepository.findById(id).orElseThrow(() -> MaintenanceAccess.notFound("Document"));
    }

    // --- read by the flight operations

    /**
     * Where the ropes in use lie and what they are called. The position of a rope is always its fixed one, so what is
     * counted for it stays with the position. While the names follow the direction, the rope at a position is called like
     * the rope assigned to that position in the operating direction {@code directionId}; without direction by its own name.
     */
    @Transactional(readOnly = true)
    public List<RopePlace> ropePlaces(String directionId) {
        List<WinchRope> ropes = ropeRepository.findInUse();
        Map<String, String> names = ropeNames(ropes, directionId);
        return ropes.stream().map(rope -> new RopePlace(rope.getId(), names.get(rope.getId()), positionName(rope))).toList();
    }

    /** Rope id → name shown in the direction. Every name is used once: ropes at a position without assignment take what is left, their own name first. */
    private Map<String, String> ropeNames(List<WinchRope> ropes, String directionId) {
        Map<String, WinchRope> assigned = new HashMap<>();
        if (directionId != null && ropeNamesFollowDirection()) {
            directionRopeRepository.findAllBy().stream().filter(row -> row.getDirection().getId().equals(directionId))
                    .forEach(row -> assigned.put(row.getRopePosition().getId(), row.getRope()));
        }
        Map<String, String> left = new LinkedHashMap<>();
        ropes.forEach(rope -> left.put(rope.getId(), rope.getName()));
        Map<String, String> names = new HashMap<>();
        ropes.stream().filter(rope -> rope.getRopePosition() != null && assigned.containsKey(rope.getRopePosition().getId())).forEach(rope -> {
            WinchRope namesake = assigned.get(rope.getRopePosition().getId());
            names.put(rope.getId(), namesake.getName());
            left.remove(namesake.getId());
        });
        ropes.stream().filter(rope -> !names.containsKey(rope.getId()) && left.containsKey(rope.getId()))
                .forEach(rope -> names.put(rope.getId(), left.remove(rope.getId())));
        ropes.stream().filter(rope -> !names.containsKey(rope.getId()))
                .forEach(rope -> names.put(rope.getId(), left.remove(left.keySet().iterator().next())));
        return names;
    }

    @Transactional(readOnly = true)
    public boolean ropeNamesFollowDirection() {
        return settingRepository.current().isRopePositionsFollowDirection();
    }

    /** Rope id → place as {@link #ropePlaces}; while the names follow the direction also retired ropes, called like the one now lying there. */
    @Transactional(readOnly = true)
    public Map<String, RopePlace> ropePlacesById(String directionId) {
        Map<String, RopePlace> places = new HashMap<>();
        Map<String, String> nameAt = new HashMap<>();
        ropePlaces(directionId).forEach(place -> {
            places.put(place.ropeId(), place);
            if (place.position() != null) {
                nameAt.put(place.position(), place.rope());
            }
        });
        if (ropeNamesFollowDirection()) {
            ropeRepository.findAll().stream().filter(WinchRope::isRetired).forEach(rope -> {
                String position = positionName(rope);
                places.put(rope.getId(), new RopePlace(rope.getId(), nameAt.getOrDefault(position, rope.getName()), position));
            });
        }
        return places;
    }

    /**
     * Rope id → label for evaluations over several days: the name, while the names follow the direction the position with
     * every name used there, "links (Stoffseil / Stahlseil)". Retired ropes included.
     */
    @Transactional(readOnly = true)
    public Map<String, String> ropeLabels() {
        List<WinchRope> ropes = ropeRepository.findAll();
        Map<String, Set<String>> names = new HashMap<>();
        ropes.forEach(rope -> names.put(rope.getId(), new LinkedHashSet<>()));
        if (ropeNamesFollowDirection()) {
            directionRepository.findAllByOrderByPositionAsc()
                    .forEach(direction -> ropePlacesById(direction.getId()).values().forEach(place -> names.get(place.ropeId()).add(place.rope())));
        }
        return ropes.stream().collect(Collectors.toMap(WinchRope::getId, rope -> {
            Set<String> used = names.get(rope.getId());
            return used.isEmpty() ? rope.getName() : ropeLabel(positionName(rope), String.join(" / ", used));
        }));
    }

    /** "links (Stoffseil)", without position only the name. */
    public static String ropeLabel(String position, String name) {
        return position == null ? name : position + " (" + name + ")";
    }

    private static String positionName(WinchRope rope) {
        return rope.getRopePosition() == null ? null : rope.getRopePosition().getName();
    }

    /** The contacts and emergency numbers in their order. */
    public List<ContactView> contacts() {
        return contactRepository.findAllByOrderByPositionAsc().stream()
                .map(contact -> new ContactView(contact.getId(), contact.getKind(), contact.getName(), contact.getPhone(), contact.getNote())).toList();
    }

    /** The documents in their order. */
    public List<DocumentView> documents() {
        List<OperationsDocument> documents = documentRepository.findAllByOrderByPositionAsc();
        Names names = access.names(documents.stream().map(OperationsDocument::getUploadedBy).toList());
        return documents.stream().map(document -> new DocumentView(document.getId(), document.getTitle(), document.getFileName(), document.getContentType(),
                document.getSizeBytes(), names.of(document.getUploadedBy()), document.getUploadedAt())).toList();
    }

    private OperationsSettings settings() {
        Map<String, List<RopeAssignment>> ropesByDirection = directionRopeRepository.findAllBy().stream()
                .sorted(Comparator.comparing((OperationsDirectionRope row) -> row.getRopePosition().getPosition()))
                .collect(Collectors.groupingBy(row -> row.getDirection().getId(),
                        Collectors.mapping(row -> new RopeAssignment(row.getRope().getId(), row.getRopePosition().getId()), Collectors.toList())));
        List<DirectionView> directions = directionRepository.findAllByOrderByPositionAsc().stream()
                .map(direction -> new DirectionView(direction.getId(), direction.getName(), ropesByDirection.getOrDefault(direction.getId(), List.of()))).toList();
        List<SectorView> sectors = sectorRepository.findAllByOrderByPositionAsc().stream()
                .map(sector -> new SectorView(sector.getId(), sector.getName(), sector.getDescription())).toList();
        List<NamedView> positions = positionRepository.findAllByOrderByPositionAsc().stream()
                .map(position -> new NamedView(position.getId(), position.getName())).toList();
        List<RopeView> ropes = ropeRepository.findInUse().stream()
                .map(rope -> new RopeView(rope.getId(), rope.getName(), rope.getRopePosition() == null ? null : rope.getRopePosition().getId())).toList();
        return new OperationsSettings(settingRepository.current().isRopePositionsFollowDirection(), directions, sectors, contacts(), documents(), positions, ropes);
    }

    // --- helpers

    @FunctionalInterface
    private interface Apply<E, I> {
        void apply(E entity, I item, int position);
    }

    /**
     * Replaces the entries of a list: items with the id of an entry keep it, items without one are new, the entries not
     * named are deleted; the position is the index of the item.
     */
    private static <E extends AbstractTenantEntity, I> void replace(List<E> existing, List<I> items, Function<I, String> idOf, Supplier<E> create,
            JpaRepository<E, String> repository, Apply<E, I> apply) {
        replace(existing, items, idOf, create, repository, apply, null);
    }

    /** {@code park} gives a kept entry a name nobody uses (its id), so that the names may swap without breaking the unique constraint. */
    private static <E extends AbstractTenantEntity, I> void replace(List<E> existing, List<I> items, Function<I, String> idOf, Supplier<E> create,
            JpaRepository<E, String> repository, Apply<E, I> apply, Consumer<E> park) {
        Map<String, E> byId = existing.stream().collect(Collectors.toMap(AbstractTenantEntity::getId, Function.identity()));
        Set<String> named = new HashSet<>();
        for (I item : items) {
            String id = idOf.apply(item);
            if (id != null && (!byId.containsKey(id) || !named.add(id))) {
                throw badRequest("Unknown entry");
            }
        }
        repository.deleteAll(existing.stream().filter(entity -> !named.contains(entity.getId())).toList());
        repository.flush();
        if (park != null) {
            List<E> kept = existing.stream().filter(entity -> named.contains(entity.getId())).toList();
            kept.forEach(park);
            repository.saveAll(kept);
            repository.flush();
        }
        List<E> saved = new ArrayList<>();
        for (int position = 0; position < items.size(); position++) {
            I item = items.get(position);
            String id = idOf.apply(item);
            E entity = id == null ? create.get() : byId.get(id);
            apply.apply(entity, item, position);
            saved.add(entity);
        }
        repository.saveAll(saved);
        repository.flush();
    }

    /** Names are unique ignoring case and surrounding spaces. */
    private static void unique(List<String> names) {
        Set<String> seen = new HashSet<>();
        for (String name : names) {
            if (name != null && !seen.add(name.strip().toLowerCase(Locale.ROOT))) {
                throw badRequest("A name is used twice: " + name.strip());
            }
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
