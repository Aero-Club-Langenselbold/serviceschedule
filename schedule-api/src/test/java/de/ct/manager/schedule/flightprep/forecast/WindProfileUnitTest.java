package de.ct.manager.schedule.flightprep.forecast;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import de.ct.manager.schedule.flightprep.aviation.AviationData.Box;
import de.ct.manager.schedule.flightprep.aviation.RouteAirspaces;
import de.ct.manager.schedule.flightprep.forecast.ForecastDtos.WindLeg;
import de.ct.manager.schedule.flightprep.forecast.ForecastSource.Hour;
import de.ct.manager.schedule.flightprep.forecast.ForecastSource.Level;
import de.ct.manager.schedule.flightprep.forecast.ForecastSource.PlaceForecast;
import de.ct.manager.schedule.flightprep.forecast.ForecastSource.Position;
import de.ct.manager.schedule.flightprep.forecast.WindProfile.Wind;

class WindProfileUnitTest {

    private static final double NONE = Double.NaN;
    private static final Instant NOON = Instant.parse("2026-12-30T12:00:00Z");

    private static Level level(double height, double from, double speed) {
        return new Level(height, -speed * Math.sin(Math.toRadians(from)), -speed * Math.cos(Math.toRadians(from)), 0, 0);
    }

    private static Hour hour(double from, double speed, Level... levels) {
        Level ground = level(0, from, speed);
        return new Hour(NOON, ground.u(), ground.v(), NONE, NONE, NONE, NONE, NONE, NONE, NONE, NONE, NONE, List.of(levels));
    }

    @Test
    void testBetweenTwoLevels() {
        Hour hour = hour(270, 5, level(900, 270, 10), level(1500, 270, 16));
        assertThat(WindProfile.at(hour, 200, 1200).from()).isEqualTo(270);
        assertThat(WindProfile.at(hour, 200, 1200).knots()).isCloseTo(13 * 3600 / 1852.0, within(1e-9));
        assertThat(WindProfile.at(hour, 200, 900).knots()).isCloseTo(10 * 3600 / 1852.0, within(1e-9));
        // between the wind near the ground (at 210 m) and the lowest level
        assertThat(WindProfile.at(hour, 200, 555).knots()).isCloseTo(7.5 * 3600 / 1852.0, within(1e-9));
    }

    @Test
    void testDirectionsAreNotAveragedAsNumbers() {
        Wind wind = WindProfile.at(hour(350, 10, level(1000, 350, 10), level(2000, 10, 10)), 0, 1500);
        assertThat(wind.from()).isZero();
    }

    @Test
    void testNothingIsGuessed() {
        Hour hour = hour(270, 5, level(900, 270, 10), level(1500, 270, 16));
        assertThat(WindProfile.at(hour, 200, 1501)).as("above the levels").isNull();
        assertThat(WindProfile.at(hour, 200, 199)).as("in the ground").isNull();
        assertThat(WindProfile.at(hour, 200, 205).knots()).as("just above it").isCloseTo(5 * 3600 / 1852.0, within(1e-9));
        assertThat(WindProfile.at(hour(270, 5, level(900, NONE, 10), level(1500, 270, 16)), 200, 1200)).as("a level without value").isNull();
        assertThat(WindProfile.at(hour(NONE, 5, level(900, 270, 10)), 200, 800)).isNull();
    }

    @Test
    void testLevelsBelowTheGroundDoNotCount() {
        // in the mountains the lowest pressure levels lie in the rock
        Hour hour = hour(180, 4, level(110, 90, 50), level(780, 90, 50), level(1500, 180, 12));
        assertThat(WindProfile.levels(hour, 990)).hasSize(1);
        assertThat(WindProfile.at(hour, 990, 1250).from()).isEqualTo(180);
        assertThat(WindProfile.at(hour, 990, 1250).knots()).isCloseTo(8 * 3600 / 1852.0, within(1e-9));
    }

    @Test
    void testTheSeriesOfTheMapHoldsEveryHeight() {
        WindSeries series = WindSeries.of(new PlaceForecast(1200, List.of(hour(270, 5, level(1500, 270, 10), level(3100, 270, 20)))));
        assertThat(series.at(NOON, 0).from()).isEqualTo(270);
        assertThat(series.at(NOON, 1)).as("1000 m lie in the ground").isNull();
        assertThat(series.at(NOON, 2).knots()).isCloseTo(10 * 3600 / 1852.0, within(1e-4));
        assertThat(series.at(NOON, 4)).isNotNull();
        assertThat(series.at(NOON.plusSeconds(3600), 0)).isNull();
        assertThat(series.at(NOON.minusSeconds(3600), 0)).isNull();
    }

    @Test
    void testTheGridStaysInPlaceAndNeverGetsTooDense() {
        List<Position> near = ForecastService.grid(new Box(8, 49, 11, 51));
        List<Position> moved = ForecastService.grid(new Box(8.1, 49.1, 11.1, 51.1));
        assertThat(moved.stream().filter(near::contains).count()).isGreaterThan(near.size() / 2);
        assertThat(ForecastService.grid(new Box(-180, -90, 180, 90))).hasSizeBetween(40, 130);
        assertThat(ForecastService.grid(new Box(100, 10, 110, 20))).as("elsewhere").isEmpty();
        for (double width = 0.5; width < 25; width += 0.5) {
            assertThat(ForecastService.grid(new Box(5, 47, 5 + width, 47 + width / 2)).size()).isLessThanOrEqualTo(130);
        }
    }

    @Test
    void testSamplesOfALeg() {
        Instant at = NOON;
        assertThat(ForecastService.samples(new WindLeg(new RouteAirspaces.Position(9, 50), new RouteAirspaces.Position(9, 50.3), 1000, at))).containsExactly(new Position(9, 50.15));
        List<Position> longer = ForecastService.samples(new WindLeg(new RouteAirspaces.Position(9, 50), new RouteAirspaces.Position(9, 52), 1000, at));
        assertThat(longer).hasSize(4);
        assertThat(ForecastService.samples(new WindLeg(new RouteAirspaces.Position(0, 45), new RouteAirspaces.Position(20, 55), 1000, at))).hasSize(5);
    }
}
