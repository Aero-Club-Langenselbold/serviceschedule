package de.ct.manager.schedule.maintenance;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The rules of compound material. Two items work together when somebody linked them, in either of the two items (the
 * link is symmetric); it is not transitive: A–B and B–C says nothing about A–C. Material used together has to be
 * linked pairwise; items without any link are no compound material and fit everything.
 */
public final class InventoryCompatibility {

    private InventoryCompatibility() {
    }

    /** The two ids of a link in the order it is stored: the smaller one first. */
    public static List<String> link(String itemId, String otherItemId) {
        return itemId.compareTo(otherItemId) < 0 ? List.of(itemId, otherItemId) : List.of(otherItemId, itemId);
    }

    /** The links as a map from every linked item to the items it works with, both directions. */
    public static Map<String, Set<String>> both(Collection<MaintenanceInventoryCompatibilityRepository.Pair> pairs) {
        Map<String, Set<String>> links = new HashMap<>();
        for (MaintenanceInventoryCompatibilityRepository.Pair pair : pairs) {
            links.computeIfAbsent(pair.getItemId(), ignored -> new LinkedHashSet<>()).add(pair.getOtherItemId());
            links.computeIfAbsent(pair.getOtherItemId(), ignored -> new LinkedHashSet<>()).add(pair.getItemId());
        }
        return links;
    }

    /**
     * The items of the used ones that do not work with another used one: of every pair of different compound items
     * (items with at least one link) that is not linked, both. Empty when everything fits together. The same item used
     * twice fits itself.
     */
    public static Set<String> incompatible(Collection<String> usedIds, Map<String, Set<String>> links) {
        List<String> compound = usedIds.stream().distinct().filter(id -> !links.getOrDefault(id, Set.of()).isEmpty()).toList();
        Set<String> result = new LinkedHashSet<>();
        for (int i = 0; i < compound.size(); i++) {
            for (int j = i + 1; j < compound.size(); j++) {
                String one = compound.get(i);
                String other = compound.get(j);
                if (!links.get(one).contains(other)) {
                    result.add(one);
                    result.add(other);
                }
            }
        }
        return result;
    }
}
