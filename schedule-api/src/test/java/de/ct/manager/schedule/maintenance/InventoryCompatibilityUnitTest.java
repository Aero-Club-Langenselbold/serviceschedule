package de.ct.manager.schedule.maintenance;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

/** The rules of compound material: symmetric, not transitive, pairwise; items without links fit everything. */
class InventoryCompatibilityUnitTest {

    private record Pair(String getItemId, String getOtherItemId) implements MaintenanceInventoryCompatibilityRepository.Pair {
    }

    /** Nut A works with bolt B, bolt B with washer C; A and C were never linked. Tape has no links at all. */
    private static final Map<String, Set<String>> LINKS = InventoryCompatibility.both(List.of(new Pair("A", "B"), new Pair("B", "C")));

    @Test
    void testALinkCountsForBothItems() {
        Assertions.assertThat(LINKS.get("A")).containsExactly("B");
        Assertions.assertThat(LINKS.get("B")).containsExactlyInAnyOrder("A", "C");
        Assertions.assertThat(LINKS.get("C")).containsExactly("B");
        Assertions.assertThat(InventoryCompatibility.incompatible(List.of("A", "B"), LINKS)).isEmpty();
        Assertions.assertThat(InventoryCompatibility.incompatible(List.of("B", "A"), LINKS)).isEmpty();
    }

    @Test
    void testLinksAreNotTransitive() {
        Assertions.assertThat(InventoryCompatibility.incompatible(List.of("A", "C"), LINKS)).containsExactlyInAnyOrder("A", "C");
        // B fits both, but A and C do not fit each other
        Assertions.assertThat(InventoryCompatibility.incompatible(List.of("A", "B", "C"), LINKS)).containsExactlyInAnyOrder("A", "C");
    }

    @Test
    void testEveryPairHasToBeLinked() {
        Map<String, Set<String>> triangle = InventoryCompatibility.both(List.of(new Pair("A", "B"), new Pair("B", "C"), new Pair("A", "C")));
        Assertions.assertThat(InventoryCompatibility.incompatible(List.of("A", "B", "C"), triangle)).isEmpty();
    }

    @Test
    void testItemsWithoutLinksAreNoCompoundMaterial() {
        Assertions.assertThat(InventoryCompatibility.incompatible(List.of("A", "B", "Tape"), LINKS)).isEmpty();
        Assertions.assertThat(InventoryCompatibility.incompatible(List.of("Tape", "Oil"), LINKS)).isEmpty();
        Assertions.assertThat(InventoryCompatibility.incompatible(List.of("A", "Tape", "C"), LINKS)).containsExactlyInAnyOrder("A", "C");
    }

    @Test
    void testTheSameItemTwiceFitsItself() {
        Assertions.assertThat(InventoryCompatibility.incompatible(List.of("A", "A"), LINKS)).isEmpty();
        Assertions.assertThat(InventoryCompatibility.incompatible(List.of(), LINKS)).isEmpty();
    }

    @Test
    void testALinkIsStoredWithTheSmallerIdFirst() {
        Assertions.assertThat(InventoryCompatibility.link("b", "a")).containsExactly("a", "b");
        Assertions.assertThat(InventoryCompatibility.link("a", "b")).containsExactly("a", "b");
    }
}
