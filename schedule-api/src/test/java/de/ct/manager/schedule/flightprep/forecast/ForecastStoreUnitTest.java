package de.ct.manager.schedule.flightprep.forecast;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import de.ct.manager.schedule.flightprep.forecast.ForecastSource.Hour;
import de.ct.manager.schedule.flightprep.forecast.ForecastSource.PlaceForecast;
import de.ct.manager.schedule.flightprep.forecast.ForecastSource.Position;
import de.ct.manager.schedule.flightprep.settings.InterfaceException;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings.Connection;

class ForecastStoreUnitTest {

    @Test
    void testOldForecastsAreRemovedFromTheMemory() throws InterfaceException {
        Instant now = Instant.now();
        Connection connection = new Connection("https://weather.example.org/", Optional.empty());
        List<Position> place = List.of(new Position(9, 50));
        ForecastSource source = mock(ForecastSource.class);
        when(source.run(any(), any())).thenReturn(now);
        when(source.load(any(), any(), any(), any(), any(), anyInt()))
                .thenReturn(List.of(new PlaceForecast(200, List.of(new Hour(now, 1, 1, 2, 10, 5, 0, 0, 0, 0, 0, 0, List.of())))));
        ForecastStore store = new ForecastStore(source);
        ForecastStore.Attempt attempt = new ForecastStore.Attempt();

        assertThat(store.places().get(connection, WeatherModel.ICON_EU, place, now, 1, attempt)).hasSize(1);
        store.forgetOld();
        store.places().get(connection, WeatherModel.ICON_EU, place, now, 1, attempt);
        verify(source, times(1)).load(eq(connection), any(), any(), any(), any(), anyInt());

        store.places().forgetOld(Instant.now().plus(Duration.ofMinutes(1)));
        store.places().get(connection, WeatherModel.ICON_EU, place, now, 1, attempt);
        verify(source, times(2)).load(eq(connection), any(), any(), any(), any(), anyInt());
        store.stop();
    }
}
