package de.ct.manager.schedule.maintenance;

import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.util.WebAddress;
import de.ct.manager.schedule.achievement.AchievementService;
import de.ct.manager.schedule.achievement.Achievements;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.InventoryHistoryResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.InventoryItemRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.InventoryItemResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.InventoryStockRequest;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.InventoryStockResponse;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.StocktakingCount;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.StocktakingResponse;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import lombok.extern.slf4j.Slf4j;

/**
 * Workshop stock. Every signed in user books goods receipts, maintenance administrators manage the items
 * (enforced by {@link MaintenanceInventoryController}).
 */
@Service
@Slf4j
public class MaintenanceInventoryService {

    /** The highest stock of an item counted in units (as the item form allows). */
    static final int MAX_STOCK = 1_000_000;

    private final MaintenanceInventoryItemRepository itemRepository;
    private final MaintenanceInventoryHistoryRepository historyRepository;
    private final MaintenanceAccess access;
    private final AchievementService achievements;
    private final MaintenanceInventoryCompatibilityRepository compatibilityRepository;
    private final InventoryPhotoService photoService;

    public MaintenanceInventoryService(MaintenanceInventoryItemRepository itemRepository, MaintenanceInventoryHistoryRepository historyRepository,
            MaintenanceAccess access, AchievementService achievements, MaintenanceInventoryCompatibilityRepository compatibilityRepository,
            InventoryPhotoService photoService) {
        this.itemRepository = itemRepository;
        this.historyRepository = historyRepository;
        this.access = access;
        this.achievements = achievements;
        this.compatibilityRepository = compatibilityRepository;
        this.photoService = photoService;
    }

    @Transactional(readOnly = true)
    public List<InventoryItemResponse> getItems() {
        Map<String, Set<String>> links = compatibility();
        Map<String, String> photoIds = photoService.photoIds();
        return itemRepository.findAllByOrderByNameAsc().stream().map(item -> toResponse(item, links, photoIds)).toList();
    }

    /** One item as the list shows it (after its photo changed). */
    @Transactional(readOnly = true)
    public InventoryItemResponse getItem(String id) {
        return toResponse(find(id));
    }

    /** Compound material: every linked item with the items it works with, both directions. */
    @Transactional(readOnly = true)
    public Map<String, Set<String>> compatibility() {
        return InventoryCompatibility.both(compatibilityRepository.findAllPairs());
    }

    /** The items of the used ones that do not work with another used one (see {@link InventoryCompatibility#incompatible}). */
    @Transactional(readOnly = true)
    public Set<String> incompatible(Collection<String> usedIds) {
        return usedIds.size() < 2 ? Set.of() : InventoryCompatibility.incompatible(usedIds, compatibility());
    }

    private InventoryItemResponse toResponse(MaintenanceInventoryItem item) {
        return toResponse(item, compatibility(), photoService.photoIds());
    }

    /**
     * Sets the items an item works with: links to the others are added, links not listed removed, wherever they were set
     * (the link belongs to both items). Unknown items or the item itself {@code 400}.
     */
    private void setCompatible(MaintenanceInventoryItem item, Set<String> otherIds) {
        Set<String> wanted = new HashSet<>(otherIds);
        if (wanted.contains(item.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An item cannot be linked with itself");
        }
        Map<String, MaintenanceInventoryItem> others = itemRepository.findAllById(wanted).stream()
                .collect(Collectors.toMap(MaintenanceInventoryItem::getId, Function.identity()));
        if (others.size() != wanted.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown inventory item");
        }
        List<MaintenanceInventoryCompatibility> existing = compatibilityRepository.findAllOf(item.getId());
        Set<String> kept = new HashSet<>();
        for (MaintenanceInventoryCompatibility link : existing) {
            String other = link.getItem().getId().equals(item.getId()) ? link.getOtherItem().getId() : link.getItem().getId();
            if (wanted.contains(other)) {
                kept.add(other);
            } else {
                compatibilityRepository.delete(link);
            }
        }
        compatibilityRepository.flush();
        for (String otherId : wanted) {
            if (kept.contains(otherId)) {
                continue;
            }
            MaintenanceInventoryItem other = others.get(otherId);
            boolean first = item.getId().compareTo(otherId) < 0;
            MaintenanceInventoryCompatibility link = new MaintenanceInventoryCompatibility();
            link.setItem(first ? item : other);
            link.setOtherItem(first ? other : item);
            compatibilityRepository.save(link);
        }
        compatibilityRepository.flush();
    }

    @Transactional(readOnly = true)
    public List<InventoryHistoryResponse> getHistory(String id) {
        List<MaintenanceInventoryHistory> history = historyRepository.findAllByItemOrderByCreatedAtDesc(find(id));
        var names = access.names(history.stream().map(MaintenanceInventoryHistory::getActor).toList());
        return history.stream()
                .map(entry -> new InventoryHistoryResponse(entry.getId(), entry.getAction(), entry.getQuantity(), entry.getQuantityChange(),
                        names.of(entry.getActor()), entry.getCreatedAt()))
                .toList();
    }

    @Transactional
    public InventoryItemResponse create(InventoryItemRequest request, UserDetailsImpl currentUser) {
        MaintenanceInventoryItem item = new MaintenanceInventoryItem();
        apply(item, request);
        MaintenanceInventoryItem saved = itemRepository.saveAndFlush(item);
        if (request.compatibleItemIds() != null) {
            setCompatible(saved, request.compatibleItemIds());
        }
        addHistory(saved, InventoryHistoryAction.CREATED, null, access.currentUser(currentUser));
        log.info("User {} added inventory item {}", currentUser.getUsername(), saved.getName());
        return toResponse(saved);
    }

    /**
     * A new item with everything of the original (kind, locations, counting, unit, minimum, comment, master data, category, types and
     * the compound material it works with, the photo) except the stock: nothing of the copy has been counted yet, so it starts empty. The history starts anew.
     */
    @Transactional
    public InventoryItemResponse duplicate(String id, String name, UserDetailsImpl currentUser) {
        MaintenanceInventoryItem original = find(id);
        MaintenanceInventoryItem copy = new MaintenanceInventoryItem();
        copy.setName(name == null ? original.getName() : name);
        copy.setKind(original.getKind());
        // the same locations, nothing in them yet
        original.getStocks().forEach(stock -> copy.getStocks().add(new InventoryStock(stock.getLocation(), 0)));
        copy.setCounting(original.getCounting());
        copy.setQuantity(0);
        copy.setMinQuantity(original.getMinQuantity());
        copy.setUnit(original.getUnit());
        copy.setComment(original.getComment());
        copy.setSupplier(original.getSupplier());
        copy.setSupplierPhone(original.getSupplierPhone());
        copy.setSupplierWebsite(original.getSupplierWebsite());
        copy.setArticleNumber(original.getArticleNumber());
        copy.setPrice(original.getPrice());
        copy.setCategory(original.getCategory());
        copy.getAircraftTypes().addAll(original.getAircraftTypes());
        MaintenanceInventoryItem saved = itemRepository.saveAndFlush(copy);
        // a variant of the original works with the same compound material
        setCompatible(saved, compatibility().getOrDefault(original.getId(), Set.of()));
        photoService.copy(original, saved);
        addHistory(saved, InventoryHistoryAction.CREATED, null, access.currentUser(currentUser));
        log.info("User {} duplicated inventory item {} as {}", currentUser.getUsername(), original.getName(), saved.getName());
        return toResponse(saved);
    }

    @Transactional
    public InventoryItemResponse update(String id, InventoryItemRequest request, UserDetailsImpl currentUser) {
        MaintenanceInventoryItem item = find(id);
        int before = item.getQuantity();
        InventoryCounting countingBefore = item.getCounting();
        apply(item, request);
        MaintenanceInventoryItem saved = itemRepository.saveAndFlush(item);
        if (request.compatibleItemIds() != null) {
            setCompatible(saved, request.compatibleItemIds());
        }
        // a change of the way it is counted makes the difference meaningless
        Integer change = countingBefore == saved.getCounting() ? saved.getQuantity() - before : null;
        addHistory(saved, InventoryHistoryAction.UPDATED, change, access.currentUser(currentUser));
        log.info("User {} updated inventory item {}", currentUser.getUsername(), saved.getName());
        return toResponse(saved);
    }

    @Transactional
    public void delete(String id, UserDetailsImpl currentUser) {
        MaintenanceInventoryItem item = find(id);
        photoService.remove(item);
        itemRepository.delete(item);
        log.info("User {} deleted inventory item {}", currentUser.getUsername(), item.getName());
    }

    /**
     * A goods receipt: for items counted in units the amount received, added to the stock; for fill levels the level
     * after the receipt, which has to be higher than the one now. The stock is changed nowhere else in the list.
     * Items with locations put it into the given one (null = the first; unknown {@code 400}).
     */
    @Transactional
    public InventoryItemResponse receive(String id, int quantity, String location, UserDetailsImpl currentUser) {
        MaintenanceInventoryItem item = find(id);
        int before = item.getQuantity();
        int after;
        if (item.getCounting() == InventoryCounting.LEVEL) {
            if (quantity <= before || quantity > InventoryCounting.LEVEL_FULL) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A receipt has to raise the level");
            }
            after = quantity;
        } else {
            if (quantity <= 0 || (long) before + quantity > MAX_STOCK) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid quantity");
            }
            after = before + quantity;
            if (item.hasLocatedStock()) {
                InventoryStock target = location == null || location.isBlank() ? item.getStocks().getFirst() : item.stockAt(location);
                if (target == null) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown storage location");
                }
                setStock(item, item.getStocks().indexOf(target), target.getQuantity() + quantity);
            } else if (location != null && !location.isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown storage location");
            }
        }
        item.setQuantity(after);
        MaintenanceInventoryItem saved = itemRepository.saveAndFlush(item);
        addHistory(saved, InventoryHistoryAction.RECEIVED, after - before, access.currentUser(currentUser));
        log.info("User {} received {} of inventory item {}", currentUser.getUsername(), after - before, saved.getName());
        return toResponse(saved);
    }

    /**
     * A stocktaking of a maintenance administrator: the stock really found for each listed item. Every counted item
     * gets a history entry (with the correction, 0 if the stock was right); items not listed stay as they are.
     */
    @Transactional
    public StocktakingResponse stocktaking(List<StocktakingCount> counts, UserDetailsImpl currentUser) {
        Map<String, List<StocktakingCount>> byItem = new LinkedHashMap<>();
        counts.forEach(count -> byItem.computeIfAbsent(count.itemId(), id -> new ArrayList<>()).add(count));
        Map<String, MaintenanceInventoryItem> items = itemRepository.findAllById(byItem.keySet()).stream()
                .collect(Collectors.toMap(MaintenanceInventoryItem::getId, Function.identity()));
        if (items.size() != byItem.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown inventory item");
        }
        User actor = access.currentUser(currentUser);
        int corrected = 0;
        for (Map.Entry<String, List<StocktakingCount>> entry : byItem.entrySet()) {
            MaintenanceInventoryItem item = items.get(entry.getKey());
            int before = item.getQuantity();
            boolean changed = item.hasLocatedStock() ? countLocations(item, entry.getValue()) : countWhole(item, entry.getValue());
            if (changed) {
                corrected++;
                itemRepository.save(item);
            }
            addHistory(item, InventoryHistoryAction.STOCKTAKEN, item.getQuantity() - before, actor);
        }
        itemRepository.flush();
        log.info("User {} took stock of {} inventory items, {} corrected", currentUser.getUsername(), byItem.size(), corrected);
        return new StocktakingResponse(byItem.size(), corrected, getItems());
    }

    /** One count for an item without locations (or a fill level); whether the stock changed. */
    private static boolean countWhole(MaintenanceInventoryItem item, List<StocktakingCount> counts) {
        if (counts.size() > 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An item can be counted only once");
        }
        StocktakingCount count = counts.getFirst();
        if (count.location() != null && !count.location().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown storage location");
        }
        checkQuantity(item.getCounting(), count.quantity());
        boolean changed = count.quantity() != item.getQuantity();
        item.setQuantity(count.quantity());
        return changed;
    }

    /** Counts per location of an item counted in units; locations not counted keep their stock. Whether any changed. */
    private static boolean countLocations(MaintenanceInventoryItem item, List<StocktakingCount> counts) {
        Set<Integer> counted = new HashSet<>();
        boolean changed = false;
        for (StocktakingCount count : counts) {
            InventoryStock stock = item.stockAt(count.location());
            if (stock == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown storage location");
            }
            int index = item.getStocks().indexOf(stock);
            if (!counted.add(index)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A storage location can be counted only once");
            }
            checkQuantity(item.getCounting(), count.quantity());
            if (count.quantity() != stock.getQuantity()) {
                changed = true;
                setStock(item, index, count.quantity());
            }
        }
        item.sumUpStocks();
        return changed;
    }

    /**
     * Books material of a logbook entry: a positive amount out of the stock (never below zero, the count may have been
     * off), a negative one back into it. Only items counted as COUNT have a stock to book.
     */
    public void bookForLogbook(MaintenanceInventoryItem item, int amount, User actor) {
        book(item, amount, actor, InventoryHistoryAction.LOGBOOK_CONSUMED, InventoryHistoryAction.LOGBOOK_RETURNED);
    }

    /** Books material of a task, a defect or an incident of the winch book, like {@link #bookForLogbook}, with the given history actions. */
    public void book(MaintenanceInventoryItem item, int amount, User actor, InventoryHistoryAction consumed, InventoryHistoryAction returned) {
        if (item == null || amount == 0 || item.getCounting() != InventoryCounting.COUNT) {
            return;
        }
        int before = item.getQuantity();
        if (item.hasLocatedStock()) {
            bookLocations(item, amount);
        } else {
            item.setQuantity(Math.max(0, before - amount));
        }
        MaintenanceInventoryItem saved = itemRepository.save(item);
        // what really left the stock: the count may have been off, the stock never goes below zero
        addHistory(saved, amount > 0 ? consumed : returned, amount > 0 ? saved.getQuantity() - before : -amount, actor);
    }

    /** Takes out of the locations in their order (each never below zero), books back into the first one. */
    private static void bookLocations(MaintenanceInventoryItem item, int amount) {
        if (amount < 0) {
            setStock(item, 0, item.getStocks().getFirst().getQuantity() - amount);
        } else {
            int missing = amount;
            for (int index = 0; index < item.getStocks().size() && missing > 0; index++) {
                int taken = Math.min(missing, item.getStocks().get(index).getQuantity());
                if (taken > 0) {
                    setStock(item, index, item.getStocks().get(index).getQuantity() - taken);
                    missing -= taken;
                }
            }
        }
        item.sumUpStocks();
    }

    private MaintenanceInventoryItem find(String id) {
        return itemRepository.findById(id).orElseThrow(() -> MaintenanceAccess.notFound("Inventory item"));
    }

    private void addHistory(MaintenanceInventoryItem item, InventoryHistoryAction action, Integer change, User actor) {
        MaintenanceInventoryHistory entry = new MaintenanceInventoryHistory();
        entry.setItem(item);
        entry.setActor(actor);
        entry.setAction(action);
        entry.setQuantity(item.getQuantity());
        entry.setQuantityChange(change);
        historyRepository.save(entry);
    }

    private static void checkQuantity(InventoryCounting counting, int quantity) {
        if (quantity < 0 || counting == InventoryCounting.LEVEL && quantity > InventoryCounting.LEVEL_FULL) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid quantity");
        }
    }

    private static void apply(MaintenanceInventoryItem item, InventoryItemRequest request) {
        boolean level = request.counting() == InventoryCounting.LEVEL;
        int quantity = request.quantity() == null ? (level ? InventoryCounting.LEVEL_FULL : 0) : request.quantity();
        checkQuantity(request.counting(), quantity);

        item.setName(request.name().strip());
        item.setKind(request.kind());
        item.setCounting(request.counting());
        item.setQuantity(quantity);
        setStocks(item, request.stocks());
        // a fill level has neither a unit nor a minimum
        item.setMinQuantity(level ? null : request.minQuantity());
        item.setUnit(level ? null : blankToNull(request.unit()));
        item.setComment(blankToNull(request.comment()));
        item.setSupplier(blankToNull(request.supplier()));
        item.setSupplierPhone(blankToNull(request.supplierPhone()));
        item.setSupplierWebsite(website(request.supplierWebsite()));
        item.setArticleNumber(blankToNull(request.articleNumber()));
        item.setPrice(request.price() == null ? null : request.price().setScale(2, RoundingMode.HALF_UP));

        // spare parts fit a category (and types of it), consumables may (none = everything); types only within a category.
        // Replace the content, Hibernate tracks the collection instance
        if (request.kind() == InventoryKind.SPARE_PART && request.category() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A spare part needs a category");
        }
        item.setCategory(request.category());
        Set<String> types = request.category() != null && request.aircraftTypes() != null
                ? request.aircraftTypes().stream().map(String::strip).collect(Collectors.toSet())
                : Set.of();
        item.getAircraftTypes().clear();
        item.getAircraftTypes().addAll(types);
    }

    /**
     * Replaces the storage locations (names unique ignoring case, else {@code 400}). Items counted in units with
     * locations take the sum of them as stock; fill levels keep only the names.
     */
    private static void setStocks(MaintenanceInventoryItem item, List<InventoryStockRequest> requested) {
        boolean count = item.getCounting() == InventoryCounting.COUNT;
        List<InventoryStock> stocks = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (InventoryStockRequest stock : requested == null ? List.<InventoryStockRequest>of() : requested) {
            String location = stock.location().strip();
            if (!names.add(location.toLowerCase(Locale.ROOT))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A storage location can be given only once");
            }
            stocks.add(new InventoryStock(location, count && stock.quantity() != null ? stock.quantity() : 0));
        }
        // replace the content, Hibernate tracks the collection instance
        item.getStocks().clear();
        item.getStocks().addAll(stocks);
        item.sumUpStocks();
        if (item.getQuantity() > MAX_STOCK) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid quantity");
        }
    }

    /** Sets the stock of the location at that index, replacing the element so Hibernate sees the change. */
    private static void setStock(MaintenanceInventoryItem item, int index, int quantity) {
        item.getStocks().set(index, new InventoryStock(item.getStocks().get(index).getLocation(), quantity));
    }

    /** A website as http(s) URL ("www.example.com" gets https://), so it can be linked safely; anything else {@code 400}. */
    static String website(String value) {
        return WebAddress.check(value);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static InventoryItemResponse toResponse(MaintenanceInventoryItem item, Map<String, Set<String>> links, Map<String, String> photoIds) {
        return new InventoryItemResponse(item.getId(), item.getName(), item.getKind(),
                item.getStocks().stream().map(stock -> new InventoryStockResponse(stock.getLocation(), stock.getQuantity())).toList(), item.getCounting(),
                item.getQuantity(), item.getMinQuantity(), item.getUnit(), item.getComment(),
                item.getCategory(), item.getAircraftTypes().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList(), item.getStatus(),
                links.getOrDefault(item.getId(), Set.of()).stream().sorted().toList(),
                item.getSupplier(), item.getSupplierPhone(), item.getSupplierWebsite(), item.getArticleNumber(), item.getPrice(),
                photoIds.get(item.getId()));
    }
}
