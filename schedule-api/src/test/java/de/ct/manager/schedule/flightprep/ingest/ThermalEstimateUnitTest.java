package de.ct.manager.schedule.flightprep.ingest;

import static java.lang.Double.NaN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import de.ct.manager.schedule.flightprep.forecast.ThermalValue.CloudSource;
import de.ct.manager.schedule.flightprep.forecast.ThermalValue.ThermalHint;
import de.ct.manager.schedule.flightprep.ingest.ThermalEstimate.Conditions;
import de.ct.manager.schedule.flightprep.ingest.ThermalEstimate.Thermals;

class ThermalEstimateUnitTest {

    private static final double KELVIN = 273.15;

    /** A good day in summer over 200 m of terrain: 250 W/m², thermals up to 2000 m, no clouds of the model, nothing that spoils it. */
    private static Conditions summer(double temperature, double dewPoint, double base) {
        return new Conditions(200, 250, 2000, temperature + KELVIN, dewPoint + KELVIN, base, 20, 0, NaN, 0);
    }

    @Test
    void testVelocityScale() {
        // by hand: density 101325 / (287.05 x 298.15) = 1.18393; 9.81 / 298.15 x 1800 x 250 / (1.18393 x 1005) = 12.4439; cube root
        assertThat(ThermalEstimate.velocityScale(250, 1800, 298.15, 0)).isCloseTo(2.3174, within(0.0005));
        // eight times the heat, twice the speed
        assertThat(ThermalEstimate.velocityScale(2000, 1800, 298.15, 0)).isCloseTo(2 * 2.3174, within(0.001));
        assertThat(ThermalEstimate.velocityScale(-20, 1800, 298.15, 0)).isZero();
        assertThat(ThermalEstimate.velocityScale(250, -1, 298.15, 0)).isZero();
        assertThat(ThermalEstimate.velocityScale(NaN, 1800, 298.15, 0)).isNaN();
    }

    @Test
    void testClimbIsWithoutTheOwnSink() {
        Thermals thermals = ThermalEstimate.of(summer(25, 5, NaN));
        assertThat(thermals.climb()).isCloseTo(ThermalEstimate.velocityScale(250, 1800, 25 + KELVIN, 200) - 1.0, within(1e-9)).isBetween(1.2, 1.5);
        // enough to rise, not enough for a glider
        Thermals weak = ThermalEstimate.of(new Conditions(200, 10, 500, 293, 270, NaN, 0, 0, NaN, 0));
        assertThat(weak.climb()).isZero();
        assertThat(weak.top()).isEqualTo(500);
        assertThat(weak.ceiling()).isNaN();
        assertThat(weak.cloudSource()).isEqualTo(CloudSource.NONE);
        // a grey day in winter: the clouds are shown, but they are not of thermals
        Thermals grey = ThermalEstimate.of(new Conditions(200, 10, 500, 278, 276, 450, 100, 0, NaN, 0));
        assertThat(grey.cloudBase()).isEqualTo(450);
        assertThat(grey.cloudSource()).isEqualTo(CloudSource.OTHER);
        assertThat(grey.ceiling()).isNaN();
        assertThat(grey.hint()).isEqualTo(ThermalHint.NONE);
    }

    @Test
    void testCondensationLevelByTheRuleOfThumb() {
        // the example of the plan: 16 and 8 °C = 1000 m above the ground
        assertThat(ThermalEstimate.of(summer(16, 8, NaN)).condensation()).isCloseTo(1200, within(0.001));
        assertThat(ThermalEstimate.of(summer(8, 8.2, NaN)).condensation()).isEqualTo(200);
    }

    @Test
    void testBlueThermalsEndBelowTheCondensationLevel() {
        Thermals thermals = ThermalEstimate.of(summer(28, 8, NaN)); // 2700 m
        assertThat(thermals.cloudSource()).isEqualTo(CloudSource.BLUE);
        assertThat(thermals.cloudBase()).isNaN();
        assertThat(thermals.ceiling()).isEqualTo(2000);
    }

    @Test
    void testCloudsLimitTheHeight() {
        Thermals model = ThermalEstimate.of(summer(25, 12, 1700));
        assertThat(model.cloudSource()).isEqualTo(CloudSource.MODEL);
        assertThat(model.cloudBase()).isEqualTo(1700);
        assertThat(model.ceiling()).isEqualTo(1700);
        // the model has none, but the thermals reach 1700 m
        Thermals rule = ThermalEstimate.of(summer(22, 10, NaN));
        assertThat(rule.cloudSource()).isEqualTo(CloudSource.RULE);
        assertThat(rule.cloudBase()).isCloseTo(1700, within(0.001));
        assertThat(rule.ceiling()).isCloseTo(1700, within(0.001));
    }

    @Test
    void testConvectionFarAboveIsNoCloudOfTheThermals() {
        Thermals thermals = ThermalEstimate.of(summer(28, 8, 4500));
        assertThat(thermals.cloudSource()).isEqualTo(CloudSource.BLUE);
        assertThat(thermals.cloudBase()).isNaN();
        // a little above the top is within the precision of the model
        assertThat(ThermalEstimate.of(summer(28, 8, 2250)).ceiling()).isEqualTo(2000);
        assertThat(ThermalEstimate.of(summer(28, 8, 2250)).cloudBase()).isEqualTo(2250);
    }

    @Test
    void testNoThermalsAtNight() {
        Thermals night = ThermalEstimate.of(new Conditions(200, -30, 1500, 285, 284, 900, 100, 0, NaN, 0));
        assertThat(night.climb()).isZero();
        assertThat(night.top()).isNaN();
        assertThat(night.ceiling()).isNaN();
        assertThat(night.cloudBase()).isEqualTo(900);
        assertThat(night.cloudSource()).isEqualTo(CloudSource.OTHER);
        assertThat(night.hint()).isEqualTo(ThermalHint.NONE);
    }

    @Test
    void testUnknownStaysUnknown() {
        Thermals edge = ThermalEstimate.of(new Conditions(NaN, NaN, NaN, NaN, NaN, NaN, NaN, NaN, NaN, NaN));
        assertThat(edge.climb()).isNaN();
        assertThat(edge.ceiling()).isNaN();
        assertThat(edge.cloudSource()).isEqualTo(CloudSource.NONE);
    }

    @ParameterizedTest
    @CsvSource({
            // base, low cover, cape, inhibition, rain
            "1700, 40, 50, 0, 0, NONE",
            "1700, 80, 50, 0, 0, SPREADING",
            // much low cloud without clouds of thermals is just an overcast day
            "NaN, 80, 50, 0, 0, NONE",
            "1700, 80, 150, 0, 0, SHOWERS",
            "1700, 40, 150, 80, 0, NONE",
            "NaN, 0, 0, NaN, 0.3, SHOWERS",
            "1700, 40, 900, 10, 0, THUNDERSTORMS",
            "1700, 40, 900, 200, 0, NONE",
            "1700, 40, 900, NaN, 0, NONE" })
    void testHints(double base, double lowCover, double cape, double inhibition, double rain, ThermalHint expected) {
        assertThat(ThermalEstimate.of(new Conditions(200, 250, 2000, 28 + KELVIN, 8 + KELVIN, base, lowCover, cape, inhibition, rain)).hint()).isEqualTo(expected);
    }

    @Test
    void testMeanBetweenTwoMeansSinceTheStart() {
        // 10 after 12 hours, 14 after 13: the 13th hour alone had 14 x 13 - 10 x 12
        assertThat(ThermalEstimate.meanBetween(10, 12, 14, 13)).isEqualTo(62);
        assertThat(ThermalEstimate.meanBetween(NaN, 0, 14, 1)).isEqualTo(14);
        assertThat(ThermalEstimate.meanBetween(10, 78, 13, 81)).isCloseTo(91, within(1e-9));
    }
}
