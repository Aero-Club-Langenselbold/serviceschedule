package de.ct.manager.schedule.achievement;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RarityUnitTest {

    @ParameterizedTest
    @CsvSource({
        "100, COMMON", "50.1, COMMON",
        "50, UNCOMMON", "20, UNCOMMON",
        "19.9, RARE", "5, RARE",
        "4.9, ULTRA_RARE", "0, ULTRA_RARE"
    })
    void testClassifiesByShareOfUsers(double percent, Rarity expected) {
        Assertions.assertThat(Rarity.of(percent)).isEqualTo(expected);
    }

    @Test
    void testRarerAchievementsCountMore() {
        Assertions.assertThat(Rarity.COMMON.getPoints()).isEqualTo(10);
        Assertions.assertThat(Rarity.UNCOMMON.getPoints()).isEqualTo(20);
        Assertions.assertThat(Rarity.RARE.getPoints()).isEqualTo(50);
        Assertions.assertThat(Rarity.ULTRA_RARE.getPoints()).isEqualTo(100);
    }

    @Test
    void testComputesTheShareOfUsers() {
        Assertions.assertThat(Rarity.percent(1, 4)).isEqualTo(25.0);
        Assertions.assertThat(Rarity.percent(0, 4)).isZero();
        // nobody to compare with
        Assertions.assertThat(Rarity.percent(0, 0)).isZero();
    }

    @Test
    void testRoundsToOneDecimal() {
        Assertions.assertThat(AchievementService.round(100.0 / 3)).isEqualTo(33.3);
        Assertions.assertThat(AchievementService.round(200.0 / 3)).isEqualTo(66.7);
    }
}
