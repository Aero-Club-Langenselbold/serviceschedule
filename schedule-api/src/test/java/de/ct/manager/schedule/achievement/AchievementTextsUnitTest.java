package de.ct.manager.schedule.achievement;

import java.util.List;
import java.util.Map;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

class AchievementTextsUnitTest {

    private static final AchievementCatalog CATALOG = new AchievementCatalog(List.of(
            new AchievementDefinition("FIRST", AchievementCategory.GENERAL, "i-lucide-star"),
            new AchievementDefinition("SECOND", AchievementCategory.GENERAL, "i-lucide-star"),
            new AchievementDefinition("THIRD", AchievementCategory.GENERAL, "i-lucide-star")));

    private static final AchievementTexts TEXTS = new AchievementTexts(Map.of(
            "de", Map.of("FIRST", new AchievementText("Erster", "Bedingung")),
            "en", Map.of("FIRST", new AchievementText("First", "Condition"), "SECOND", new AchievementText("Second", "Condition 2"))),
            CATALOG);

    @Test
    void testPicksTheFirstLanguageOfTheHeaderThatHasTexts() {
        Assertions.assertThat(TEXTS.language("de")).isEqualTo("de");
        Assertions.assertThat(TEXTS.language("de-DE")).isEqualTo("de");
        Assertions.assertThat(TEXTS.language("DE")).isEqualTo("de");
        Assertions.assertThat(TEXTS.language("en-US,en;q=0.9,de;q=0.8")).isEqualTo("en");
        Assertions.assertThat(TEXTS.language("fr-FR,fr;q=0.9,de;q=0.8")).isEqualTo("de");
        // q=0 means "not acceptable"
        Assertions.assertThat(TEXTS.language("de;q=0, fr")).isEqualTo("en");
    }

    @Test
    void testFallsBackToEnglish() {
        Assertions.assertThat(TEXTS.language("fr")).isEqualTo("en");
        Assertions.assertThat(TEXTS.language(null)).isEqualTo("en");
        Assertions.assertThat(TEXTS.language(" ")).isEqualTo("en");
        Assertions.assertThat(TEXTS.language("%%%;q=x")).isEqualTo("en");
        Assertions.assertThat(TEXTS.language("*")).isEqualTo("en");
    }

    @Test
    void testTextsFallBackToEnglishPerAchievement() {
        Assertions.assertThat(TEXTS.of("FIRST", "de")).isEqualTo(new AchievementText("Erster", "Bedingung"));
        Assertions.assertThat(TEXTS.of("SECOND", "de")).isEqualTo(new AchievementText("Second", "Condition 2"));
        Assertions.assertThat(TEXTS.of("FIRST", "fr")).isEqualTo(new AchievementText("First", "Condition"));
    }

    @Test
    void testAnAchievementWithoutAnyTextShowsItsKey() {
        Assertions.assertThat(TEXTS.of("THIRD", "de")).isEqualTo(new AchievementText("THIRD", ""));
        Assertions.assertThat(TEXTS.missingFallback()).containsExactly("THIRD");
        Assertions.assertThat(TEXTS.languages()).containsExactlyInAnyOrder("de", "en");
    }
}
