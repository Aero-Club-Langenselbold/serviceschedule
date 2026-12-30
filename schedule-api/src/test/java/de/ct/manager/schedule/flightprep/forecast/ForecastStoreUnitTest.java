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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CopyOnWriteArrayList;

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

    @Test
    void testPlacesOfSeveralMembersAreLoadedTogether() throws Exception {
        Instant now = Instant.now();
        Connection connection = new Connection("https://weather.example.org/", Optional.empty());
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch everybodyWaits = new CountDownLatch(1);
        ForecastSource source = mock(ForecastSource.class);
        when(source.run(any(), any())).thenReturn(now);
        when(source.load(any(), any(), any(), any(), any(), anyInt())).thenAnswer(call -> {
            started.countDown();
            everybodyWaits.await(10, TimeUnit.SECONDS);
            return Collections.nCopies(call.<List<Position>>getArgument(3).size(), new PlaceForecast(200, List.of(new Hour(now, 1, 1, 2, 10, 5, 0, 0, 0, 0, 0, 0, List.of()))));
        });
        ForecastStore store = new ForecastStore(source);
        List<Thread> members = new ArrayList<>();
        List<Integer> found = new CopyOnWriteArrayList<>();
        for (int index = 0; index < 11; index++) {
            List<Position> place = List.of(new Position(9 + index * 0.1, 50));
            members.add(Thread.startVirtualThread(() -> found.add(store.route().get(connection, WeatherModel.ICON_EU, place, now, 1, new ForecastStore.Attempt()).size())));
            started.await(10, TimeUnit.SECONDS);
        }
        while (members.stream().filter(member -> member.getState() == Thread.State.WAITING).count() < 11) {
            Thread.sleep(5);
        }
        everybodyWaits.countDown();
        for (Thread member : members) {
            member.join();
        }
        assertThat(found).hasSize(11).containsOnly(1);
        // the first one alone, the ten others with one request
        verify(source, times(2)).load(any(), any(), any(), any(), any(), anyInt());
        store.stop();
    }
}
