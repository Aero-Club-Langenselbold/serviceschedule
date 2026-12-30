package de.ct.manager.schedule.flightprep.forecast;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import de.ct.manager.schedule.flightprep.aviation.AviationData.Box;
import de.ct.manager.schedule.flightprep.aviation.AviationWeatherClient;
import de.ct.manager.schedule.flightprep.forecast.ForecastSource.Detail;
import de.ct.manager.schedule.flightprep.forecast.ForecastSource.Hour;
import de.ct.manager.schedule.flightprep.forecast.ForecastSource.PlaceForecast;
import de.ct.manager.schedule.flightprep.forecast.ForecastSource.Position;
import de.ct.manager.schedule.flightprep.settings.InterfaceError;
import de.ct.manager.schedule.flightprep.settings.InterfaceException;
import de.ct.manager.schedule.flightprep.settings.InterfaceKind;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings.Connection;
import de.ct.manager.schedule.flightprep.settings.OutboundHttp;

/** Whether Open-Meteo and the Aviation Weather Center still answer as expected: {@code ./mvnw test -Pdwd}, needs the internet. */
@Tag("dwd")
class WeatherSourcesTest {

    private final OutboundHttp http = new OutboundHttp();
    private final OpenMeteoSource source = new OpenMeteoSource(http);

    private static Connection connection(InterfaceKind kind) {
        return new Connection(kind.defaultAddress(), Optional.empty());
    }

    @ParameterizedTest
    @EnumSource(WeatherModel.class)
    void testForecasts(WeatherModel model) throws InterfaceException {
        Connection openMeteo = connection(InterfaceKind.OPEN_METEO);
        Instant now = Instant.now().truncatedTo(ChronoUnit.HOURS);
        Instant run = source.run(openMeteo, model);
        assertThat(run).isBetween(now.minus(Duration.ofHours(15)), now);
        for (Detail detail : Detail.values()) {
            List<PlaceForecast> places = source.load(openMeteo, model, detail, List.of(new Position(9.5, 51.3), new Position(11, 47.5)), now, 24);
            assertThat(places).hasSize(2);
            for (PlaceForecast place : places) {
                for (Hour hour : place.hours()) {
                    assertThat(hour.isMissing()).isFalse();
                    assertThat(WindProfile.at(hour, place.elevation(), 3000)).as("%s %s", detail, hour).isNotNull();
                    assertThat(hour.levels()).isSortedAccordingTo((one, other) -> Double.compare(one.height(), other.height()));
                    assertThat(Double.isNaN(hour.temperature())).isEqualTo(!detail.weather());
                }
            }
        }
    }

    @Test
    void testAPlaceOutsideOfTheFinerModelIsRefused() {
        InterfaceException refused = catchThrowableOfType(InterfaceException.class,
                () -> source.load(connection(InterfaceKind.OPEN_METEO), WeatherModel.ICON_D2, Detail.WIND_MAP, List.of(new Position(9.5, 51.3), new Position(20, 58)), Instant.now().truncatedTo(ChronoUnit.HOURS), 24));
        assertThat(refused.error()).isEqualTo(InterfaceError.INVALID);
    }

    @Test
    void testReportsOfTheAirports() throws InterfaceException {
        AviationWeatherClient client = new AviationWeatherClient(http);
        Connection connection = connection(InterfaceKind.AVIATION_WEATHER);
        assertThat(client.metars(connection, Box.AREA)).hasSizeGreaterThan(50)
                .anySatisfy(metar -> assertThat(metar.report()).startsWith("METAR EDDF"));
        assertThat(client.tafs(connection, Box.AREA)).hasSizeGreaterThan(20);
    }
}
