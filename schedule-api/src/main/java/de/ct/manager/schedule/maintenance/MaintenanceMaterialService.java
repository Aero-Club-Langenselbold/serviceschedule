package de.ct.manager.schedule.maintenance;

import java.time.Instant;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.achievement.AchievementService;
import de.ct.manager.schedule.achievement.Achievements;
import de.ct.manager.schedule.maintenance.MaintenanceAccess.Names;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.MaterialUsageResponse;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;

/**
 * Material of the inventory used for tasks and defects. Every member records material on what they work on; the
 * person who recorded a line and maintenance administrators change its quantity or remove it. Items counted as COUNT
 * are booked out of the stock (and back in when a line uses less or is removed), items counted as LEVEL are only noted.
 * Spare parts must fit the aircraft type. The callers ({@link MaintenanceTaskService}, {@link MaintenanceDefectService})
 * check that the task or defect is not locked and write their activity log; they run the methods in their transaction.
 */
@Service
public class MaintenanceMaterialService {

    private final MaintenanceMaterialUsageRepository usageRepository;
    private final MaintenanceInventoryItemRepository itemRepository;
    private final MaintenanceInventoryService inventoryService;
    private final MaintenanceAccess access;
    private final AchievementService achievements;

    public MaintenanceMaterialService(MaintenanceMaterialUsageRepository usageRepository, MaintenanceInventoryItemRepository itemRepository,
            MaintenanceInventoryService inventoryService, MaintenanceAccess access, AchievementService achievements) {
        this.usageRepository = usageRepository;
        this.itemRepository = itemRepository;
        this.inventoryService = inventoryService;
        this.access = access;
        this.achievements = achievements;
    }

    /** What the material is recorded on: a task or a defect. */
    public record Target(MaintenanceTask task, MaintenanceDefect defect) {

        public static Target of(MaintenanceTask task) {
            return new Target(task, null);
        }

        public static Target of(MaintenanceDefect defect) {
            return new Target(null, defect);
        }

        MaintenanceAircraft aircraft() {
            return task != null ? task.getAircraft() : defect.getAircraft();
        }

        InventoryHistoryAction consumed() {
            return task != null ? InventoryHistoryAction.TASK_CONSUMED : InventoryHistoryAction.DEFECT_CONSUMED;
        }

        InventoryHistoryAction returned() {
            return task != null ? InventoryHistoryAction.TASK_RETURNED : InventoryHistoryAction.DEFECT_RETURNED;
        }

        boolean owns(MaintenanceMaterialUsage usage) {
            return task != null
                    ? usage.getTask() != null && usage.getTask().getId().equals(task.getId())
                    : usage.getDefect() != null && usage.getDefect().getId().equals(defect.getId());
        }
    }

    public List<MaintenanceMaterialUsage> lines(Target target) {
        return target.task() != null
                ? usageRepository.findAllByTaskOrderByUsedAtAscIdAsc(target.task())
                : usageRepository.findAllByDefectOrderByUsedAtAscIdAsc(target.defect());
    }

    /** Records an item; the same item may be recorded several times (e.g. by different people). */
    public MaintenanceMaterialUsage add(Target target, String itemId, Integer quantity, User actor) {
        MaintenanceInventoryItem item = itemRepository.findById(itemId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown inventory item"));
        String type = target.aircraft().getType();
        if (item.getKind() == InventoryKind.SPARE_PART && !item.getAircraftTypes().isEmpty() && !item.getAircraftTypes().contains(type)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Spare part does not fit the aircraft type");
        }
        boolean counted = item.getCounting() == InventoryCounting.COUNT;
        if (counted && quantity == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantity required");
        }
        MaintenanceMaterialUsage usage = new MaintenanceMaterialUsage();
        usage.setTask(target.task());
        usage.setDefect(target.defect());
        usage.setItem(item);
        usage.setItemName(item.getName());
        usage.setUnit(counted ? item.getUnit() : null);
        usage.setQuantity(counted ? quantity : null);
        usage.setUsedBy(actor);
        usage.setUsedAt(Instant.now());
        MaintenanceMaterialUsage saved = usageRepository.save(usage);
        inventoryService.book(item, saved.booked(), actor, target.consumed(), target.returned());
        achievements.award(actor, Achievements.INVENTORY_USED);
        return saved;
    }

    /** Changes the quantity of a line of an item counted as COUNT and books the difference. */
    public MaintenanceMaterialUsage changeQuantity(Target target, String usageId, int quantity, UserDetailsImpl currentUser, User actor) {
        MaintenanceMaterialUsage usage = findEditable(target, usageId, currentUser);
        if (usage.getQuantity() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Material is not counted in units");
        }
        int before = usage.booked();
        usage.setQuantity(quantity);
        inventoryService.book(usage.getItem(), usage.booked() - before, actor, target.consumed(), target.returned());
        return usageRepository.save(usage);
    }

    /** Removes a line and books it back into the stock. */
    public MaintenanceMaterialUsage remove(Target target, String usageId, UserDetailsImpl currentUser, User actor) {
        MaintenanceMaterialUsage usage = findEditable(target, usageId, currentUser);
        inventoryService.book(usage.getItem(), -usage.booked(), actor, target.consumed(), target.returned());
        usageRepository.delete(usage);
        return usage;
    }

    /** Before a task or defect is deleted: its material goes back into the stock. */
    public void removeAll(Target target, User actor) {
        List<MaintenanceMaterialUsage> usages = lines(target);
        usages.forEach(usage -> inventoryService.book(usage.getItem(), -usage.booked(), actor, target.consumed(), target.returned()));
        usageRepository.deleteAll(usages);
    }

    public boolean isEditable(MaintenanceMaterialUsage usage, UserDetailsImpl currentUser) {
        return MaintenanceAccess.isSameUser(usage.getUsedBy(), currentUser) || access.canManage(currentUser);
    }

    /** locked: the task or defect is signed off, nothing can be changed. */
    public List<MaterialUsageResponse> responses(List<MaintenanceMaterialUsage> usages, Names names, UserDetailsImpl currentUser, boolean locked) {
        return usages.stream()
                .map(usage -> new MaterialUsageResponse(usage.getId(), usage.getItem() == null ? null : usage.getItem().getId(), usage.getItemName(),
                        usage.getUnit(), usage.getItem() == null ? null : usage.getItem().getCounting(), usage.getQuantity(),
                        names.of(usage.getUsedBy()), usage.getUsedAt(), !locked && isEditable(usage, currentUser)))
                .toList();
    }

    private MaintenanceMaterialUsage findEditable(Target target, String usageId, UserDetailsImpl currentUser) {
        MaintenanceMaterialUsage usage = usageRepository.findById(usageId).filter(target::owns)
                .orElseThrow(() -> MaintenanceAccess.notFound("Material"));
        if (!isEditable(usage, currentUser)) {
            throw new AccessDeniedException("Material was recorded by another user");
        }
        return usage;
    }
}
