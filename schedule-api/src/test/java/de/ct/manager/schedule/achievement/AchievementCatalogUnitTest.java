package de.ct.manager.schedule.achievement;

import java.util.List;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

class AchievementCatalogUnitTest {

    private static AchievementDefinition definition(String key) {
        return new AchievementDefinition(key, AchievementCategory.GENERAL, "i-lucide-star");
    }

    @Test
    void testTheCatalogOfTheApplicationIsValid() {
        Assertions.assertThatCode(() -> new AchievementCatalog()).doesNotThrowAnyException();
        Assertions.assertThat(new AchievementCatalog().all()).isEqualTo(Achievements.ALL);
    }

    @Test
    void testLooksUpAchievementsByKeyAndKeepsTheOrder() {
        AchievementCatalog catalog = new AchievementCatalog(List.of(definition("FIRST"), definition("SECOND")));

        Assertions.assertThat(catalog.all()).extracting(AchievementDefinition::key).containsExactly("FIRST", "SECOND");
        Assertions.assertThat(catalog.find("SECOND")).map(AchievementDefinition::key).contains("SECOND");
        Assertions.assertThat(catalog.find("THIRD")).isEmpty();
        Assertions.assertThat(catalog.find(null)).isEmpty();
        Assertions.assertThat(catalog.contains("FIRST")).isTrue();
        Assertions.assertThat(catalog.contains(null)).isFalse();
        Assertions.assertThat(catalog.position("SECOND")).isEqualTo(1);
        Assertions.assertThat(catalog.position("THIRD")).isEqualTo(-1);
    }

    @Test
    void testRefusesDuplicateKeys() {
        Assertions.assertThatThrownBy(() -> new AchievementCatalog(List.of(definition("FIRST"), definition("FIRST"))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("FIRST");
    }

    @Test
    void testKeysAreUpperSnakeCaseAndFitTheColumn() {
        Assertions.assertThatThrownBy(() -> definition("first")).isInstanceOf(IllegalArgumentException.class);
        Assertions.assertThatThrownBy(() -> definition("WITH SPACE")).isInstanceOf(IllegalArgumentException.class);
        Assertions.assertThatThrownBy(() -> definition("A".repeat(61))).isInstanceOf(IllegalArgumentException.class);
        Assertions.assertThatThrownBy(() -> definition(null)).isInstanceOf(IllegalArgumentException.class);
        Assertions.assertThat(definition("A".repeat(60)).key()).hasSize(60);
        Assertions.assertThat(definition("WINCH_100_LAUNCHES").key()).isEqualTo("WINCH_100_LAUNCHES");
    }

    @Test
    void testCategoryAndIconAreNeeded() {
        Assertions.assertThatThrownBy(() -> new AchievementDefinition("KEY", null, "i-lucide-star")).isInstanceOf(NullPointerException.class);
        Assertions.assertThatThrownBy(() -> new AchievementDefinition("KEY", AchievementCategory.GENERAL, null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void testTextsNeedNameAndDescription() {
        Assertions.assertThatThrownBy(() -> new AchievementText("Name", null)).isInstanceOf(NullPointerException.class);
        Assertions.assertThatThrownBy(() -> new AchievementText(null, "Beschreibung")).isInstanceOf(NullPointerException.class);
    }
}
