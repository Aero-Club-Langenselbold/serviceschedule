package de.ct.manager.schedule.flightprep.ingest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import de.ct.manager.schedule.flightprep.IconField;
import de.ct.manager.schedule.flightprep.forecast.RasterStore;
import de.ct.manager.schedule.flightprep.forecast.RasterStore.Raster;
import de.ct.manager.schedule.flightprep.forecast.RegularGrid;
import de.ct.manager.schedule.flightprep.forecast.ThermalValue;
import de.ct.manager.schedule.flightprep.forecast.WeatherModel;
import de.ct.manager.schedule.flightprep.settings.InterfaceError;
import de.ct.manager.schedule.flightprep.settings.InterfaceException;
import de.ct.manager.schedule.flightprep.settings.InterfaceHealth;
import de.ct.manager.schedule.flightprep.settings.InterfaceKind;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings.Connection;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.CurrentTenant;
import de.ct.manager.schedule.tenant.ModuleAccess;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.tenant.TestTenant;

/** The job with an invented model of 20 cells around one place; everything else has no values. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ThermalIngestUnitTest {

    private static final String ADDRESS = "https://models.example.org/m/";
    private static final double LON = 9;
    private static final double LAT = 50;

    /** Runs at 00 and 06 UTC of today or earlier; what is asked for is noted. */
    private static final class InventedModel implements ModelSource {
        private final Map<WeatherModel, List<Instant>> runs = new EnumMap<>(WeatherModel.class);
        /** Fields not there yet, by "run/field". */
        private final Set<String> missing = ConcurrentHashMap.newKeySet();
        private final Set<String> broken = ConcurrentHashMap.newKeySet();
        private final Set<String> loaded = ConcurrentHashMap.newKeySet();
        private InterfaceError failure;

        @Override
        public List<Instant> runs(String address, WeatherModel model) throws InterfaceException {
            if (failure != null) {
                throw new InterfaceException(failure);
            }
            return runs.getOrDefault(model, List.of());
        }

        @Override
        public Set<Integer> leads(String address, WeatherModel model, Instant run, ModelField field) {
            if (missing.contains(run + "/" + field)) {
                return Set.of(0, 1, 2);
            }
            return IntStream.rangeClosed(0, model.hours()).filter(lead -> model.covers(run, run.plus(lead, ChronoUnit.HOURS))).boxed().collect(Collectors.toSet());
        }

        @Override
        public IconField load(String address, WeatherModel model, Instant run, ModelField field, int lead) throws InterfaceException {
            assertThat(model.covers(run, run.plus(lead, ChronoUnit.HOURS))).as(model + " calculates hour " + lead).isTrue();
            loaded.add(model + "/" + run + "/" + field + "/" + lead);
            if (broken.contains(model + "/" + field + "/" + lead)) {
                throw new InterfaceException(InterfaceError.UNREACHABLE);
            }
            float[] values = new float[20];
            for (int cell = 0; cell < values.length; cell++) {
                values[cell] = (float) switch (field) {
                    case CLAT -> LAT + cell / 5 * 0.02;
                    case CLON -> LON + cell % 5 * 0.02;
                    case HSURF -> 200;
                    // mean since the start: the flux of the hour h alone is 10 x h W/m² upward
                    case ASHFL_S -> -5.0 * (lead + 1);
                    case HTOP_DC -> 1000 + 10 * lead;
                    case T_2M -> 293.15;
                    case TD_2M -> 283.15;
                    case HBAS_SC -> 0;
                    case HBAS_CON -> -500;
                    case CLCT -> lead;
                    case CLCL, CAPE_ML -> 0;
                    case CIN_ML -> -999.9;
                    // a quarter of a millimetre every hour
                    case TOT_PREC -> 0.25 * lead;
                };
            }
            return new IconField(field.parameter(), run, run.plus(lead, ChronoUnit.HOURS), Duration.ZERO, values);
        }
    }

    @Mock
    private InterfaceSettings settings;
    @Mock
    private InterfaceHealth health;
    @Mock
    private Tenants tenants;
    @Mock
    private ModuleAccess modules;
    @Mock
    private CurrentTenant currentTenant;
    @TempDir
    private Path directory;

    private final InventedModel model = new InventedModel();
    private RasterStore store;
    private ThermalIngest ingest;
    /** Of today at 00 UTC, or of yesterday early in the day: always over, never too old. */
    private final Instant runEu = Instant.now().minus(Duration.ofHours(1)).atOffset(ZoneOffset.UTC).truncatedTo(ChronoUnit.HOURS).toInstant()
            .minus(Duration.ofHours(Instant.now().minus(Duration.ofHours(1)).atOffset(ZoneOffset.UTC).getHour() % 6));
    private final Instant runD2 = runEu;

    @BeforeEach
    void setUp() {
        store = new RasterStore(directory);
        ingest = new ThermalIngest(model, store, settings, health, tenants, modules, currentTenant);
        doAnswer(call -> {
            call.<Runnable>getArgument(1).run();
            return null;
        }).when(tenants).forEachActive(any(), any());
        when(modules.isActive(ClubModule.FLIGHT_PREPARATION)).thenReturn(true);
        when(currentTenant.id()).thenReturn(TestTenant.ID);
        when(settings.connection(InterfaceKind.DWD)).thenReturn(Optional.of(new Connection(ADDRESS, Optional.empty())));
        model.runs.put(WeatherModel.ICON_D2, new ArrayList<>(List.of(runD2)));
        model.runs.put(WeatherModel.ICON_EU, new ArrayList<>(List.of(runEu)));
    }

    private double value(WeatherModel from, Instant run, int lead, ThermalValue value) {
        short[] cell = store.cell(new Raster(ADDRESS, from, run, run.plus(lead, ChronoUnit.HOURS)), RegularGrid.of(from).cellAt(LON + 0.02, LAT + 0.02)).orElseThrow();
        return value.decode(cell[value.ordinal()]);
    }

    @Test
    void testValuesOfAnHour() throws Exception {
        ingest.load(ADDRESS, WeatherModel.ICON_D2, runD2, List.of(1, 12));

        assertThat(store.hours(ADDRESS, WeatherModel.ICON_D2, runD2)).containsExactly(runD2.plus(1, ChronoUnit.HOURS), runD2.plus(12, ChronoUnit.HOURS));
        // the hour alone, not the mean since the start
        assertThat(value(WeatherModel.ICON_D2, runD2, 12, ThermalValue.HEAT)).isEqualTo(120);
        assertThat(value(WeatherModel.ICON_D2, runD2, 1, ThermalValue.HEAT)).isEqualTo(10);
        assertThat(value(WeatherModel.ICON_D2, runD2, 12, ThermalValue.RAIN)).isEqualTo(0.25);
        assertThat(value(WeatherModel.ICON_D2, runD2, 12, ThermalValue.TOP)).isEqualTo(1120);
        assertThat(value(WeatherModel.ICON_D2, runD2, 12, ThermalValue.TEMPERATURE)).isCloseTo(20, within(0.01));
        assertThat(value(WeatherModel.ICON_D2, runD2, 12, ThermalValue.CONDENSATION)).isEqualTo(1450);
        assertThat(value(WeatherModel.ICON_D2, runD2, 12, ThermalValue.CLOUD_BASE)).isNaN();
        assertThat(value(WeatherModel.ICON_D2, runD2, 12, ThermalValue.CLIMB)).isCloseTo(ThermalEstimate.velocityScale(120, 920, 293.15, 200) - 1, within(0.006));
        // outside of the invented model
        short[] elsewhere = store.cell(new Raster(ADDRESS, WeatherModel.ICON_D2, runD2, runD2.plus(12, ChronoUnit.HOURS)), RegularGrid.of(WeatherModel.ICON_D2).cellAt(12, 48)).orElseThrow();
        assertThat(elsewhere).containsOnly(ThermalValue.NONE);
    }

    @Test
    void testHoursBetweenTheStepsAreInterpolated() throws Exception {
        ingest.load(ADDRESS, WeatherModel.ICON_EU, runEu, List.of(78, 79, 81));

        assertThat(value(WeatherModel.ICON_EU, runEu, 78, ThermalValue.HEAT)).isEqualTo(780);
        // the mean of the three hours up to 81
        assertThat(value(WeatherModel.ICON_EU, runEu, 79, ThermalValue.HEAT)).isEqualTo(800);
        assertThat(value(WeatherModel.ICON_EU, runEu, 81, ThermalValue.HEAT)).isEqualTo(800);
        assertThat(value(WeatherModel.ICON_EU, runEu, 79, ThermalValue.RAIN)).isEqualTo(0.25);
        assertThat(value(WeatherModel.ICON_EU, runEu, 79, ThermalValue.COVER)).isEqualTo(79);
    }

    @Test
    void testHoursOfTheMaps() {
        Instant run = Instant.parse("2026-07-01T06:00:00Z");
        assertThat(ThermalIngest.leads(WeatherModel.ICON_D2, run, run)).startsWith(1, 2).contains(13, 23, 37, 47, 48).doesNotContain(0, 14, 22, 38);
        // up to 19 UTC of the third day after
        assertThat(ThermalIngest.leads(WeatherModel.ICON_EU, run, run)).startsWith(36, 37, 47).endsWith(84, 85);
        assertThat(ThermalIngest.leads(WeatherModel.ICON_D2, run, Instant.parse("2026-07-01T12:20:00Z"))).startsWith(6);
        // the run of the evening is still in use on the next day
        assertThat(ThermalIngest.leads(WeatherModel.ICON_EU, Instant.parse("2026-07-01T18:00:00Z"), run)).endsWith(96, 97);
    }

    @Test
    void testBothModelsAreLoadedOnceAndNoted() {
        ingest.update();

        assertThat(store.runs(ADDRESS, WeatherModel.ICON_D2)).containsExactly(runD2);
        assertThat(store.runs(ADDRESS, WeatherModel.ICON_EU)).containsExactly(runEu);
        verify(settings).dataLoaded(InterfaceKind.DWD);
        verify(health).record(InterfaceKind.DWD, null);

        model.loaded.clear();
        clearInvocations(settings, health);
        ingest.update();
        assertThat(model.loaded).isEmpty();
        verify(settings, never()).dataLoaded(any());
        verify(health).record(InterfaceKind.DWD, null);
    }

    @Test
    void testNothingIsLoadedWithoutAClubThatUsesIt() {
        when(modules.isActive(ClubModule.FLIGHT_PREPARATION)).thenReturn(false);
        ingest.update();
        assertThat(model.loaded).isEmpty();
        when(modules.isActive(ClubModule.FLIGHT_PREPARATION)).thenReturn(true);
        when(settings.connection(InterfaceKind.DWD)).thenReturn(Optional.empty());
        ingest.update();
        assertThat(model.loaded).isEmpty();
    }

    @Test
    void testAnIncompleteRunIsLeftAlone() {
        Instant newer = runD2.plus(3, ChronoUnit.HOURS);
        model.runs.get(WeatherModel.ICON_D2).addFirst(newer);
        model.missing.add(newer + "/" + ModelField.TOT_PREC);
        // ICON-EU reaches far enough every six hours only
        model.runs.get(WeatherModel.ICON_EU).addFirst(runEu.plus(3, ChronoUnit.HOURS));
        ingest.update();
        assertThat(store.runs(ADDRESS, WeatherModel.ICON_D2)).containsExactly(runD2);
        assertThat(store.runs(ADDRESS, WeatherModel.ICON_EU)).containsExactly(runEu);

        model.missing.clear();
        ingest.update();
        assertThat(store.runs(ADDRESS, WeatherModel.ICON_D2)).containsExactly(newer, runD2);
    }

    @Test
    void testAnInterruptedRunIsNotSeenAndGoesOn() throws Exception {
        int broken = 47;
        model.broken.add(WeatherModel.ICON_D2 + "/" + ModelField.T_2M + "/" + broken);
        List<Integer> leads = List.of(35, 36, broken);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ingest.load(ADDRESS, WeatherModel.ICON_D2, runD2, leads)).isInstanceOf(InterfaceException.class);
        assertThat(store.runs(ADDRESS, WeatherModel.ICON_D2)).isEmpty();
        assertThat(store.startedHours(ADDRESS, WeatherModel.ICON_D2, runD2)).hasSize(2);

        model.broken.clear();
        model.loaded.clear();
        ingest.load(ADDRESS, WeatherModel.ICON_D2, runD2, leads);
        assertThat(store.hours(ADDRESS, WeatherModel.ICON_D2, runD2)).hasSize(3);
        assertThat(model.loaded).noneMatch(field -> field.endsWith("/35") || field.endsWith("/36"));
    }

    @Test
    void testFailuresAreNotedAndTheOtherModelGoesOn() {
        model.broken.add(WeatherModel.ICON_D2 + "/" + ModelField.HSURF + "/0");
        ingest.update();
        assertThat(store.runs(ADDRESS, WeatherModel.ICON_D2)).isEmpty();
        assertThat(store.runs(ADDRESS, WeatherModel.ICON_EU)).containsExactly(runEu);
        verify(health).record(InterfaceKind.DWD, InterfaceError.UNREACHABLE);

        model.failure = InterfaceError.REFUSED;
        ingest.update();
        verify(health).record(InterfaceKind.DWD, InterfaceError.REFUSED);
        // what is there stays
        assertThat(store.runs(ADDRESS, WeatherModel.ICON_EU)).containsExactly(runEu);
    }

    @Test
    void testADiskThatTakesNothingIsAFailure() throws IOException {
        // a file where the directory should be
        ingest = new ThermalIngest(model, new RasterStore(Files.writeString(directory.resolve("file"), "")), settings, health, tenants, modules, currentTenant);
        ingest.update();
        verify(health).record(InterfaceKind.DWD, InterfaceError.STORAGE);
        verify(settings, never()).dataLoaded(any());
    }

    @Test
    void testAServerWithoutNewRunsIsAFailure() throws Exception {
        Instant old = runD2.minus(24, ChronoUnit.HOURS);
        ingest.load(ADDRESS, WeatherModel.ICON_D2, old, List.of(36));
        model.runs.put(WeatherModel.ICON_D2, List.of(old));
        ingest.update();
        verify(health).record(eq(InterfaceKind.DWD), eq(InterfaceError.INVALID));
        assertThat(store.runs(ADDRESS, WeatherModel.ICON_D2)).containsExactly(old);
    }

    @Test
    void testHoursThatAreOverGoAlsoWhileTheSourceFails() throws Exception {
        Instant old = runD2.minus(48, ChronoUnit.HOURS);
        Instant former = runD2.minus(24, ChronoUnit.HOURS);
        ingest.load(ADDRESS, WeatherModel.ICON_D2, old, List.of(12, 13));
        ingest.load(ADDRESS, WeatherModel.ICON_D2, former, List.of(1, 47));
        // also of an address nobody uses any more
        ingest.load("https://other.example.org/", WeatherModel.ICON_D2, former, List.of(1, 47));
        model.failure = InterfaceError.UNREACHABLE;
        ingest.update();
        assertThat(store.runs(ADDRESS, WeatherModel.ICON_D2)).containsExactly(former);
        assertThat(store.hours(ADDRESS, WeatherModel.ICON_D2, former)).containsExactly(former.plus(47, ChronoUnit.HOURS));
        assertThat(store.runs("https://other.example.org/", WeatherModel.ICON_D2).stream().flatMap(run -> store.hours("https://other.example.org/", WeatherModel.ICON_D2, run).stream()))
                .allMatch(hour -> hour.isAfter(Instant.now().minus(Duration.ofHours(1))));
    }

    @Test
    void testOldRunsAndUnusedAddressesGo() throws IOException, InterfaceException, InterruptedException {
        for (int hours : List.of(9, 6, 3, 0)) {
            ingest.load(ADDRESS, WeatherModel.ICON_EU, runEu.minus(hours, ChronoUnit.HOURS), List.of(40));
        }
        assertThat(store.runs(ADDRESS, WeatherModel.ICON_EU)).containsExactly(runEu, runEu.minus(3, ChronoUnit.HOURS));

        String other = "https://other.example.org/";
        ingest.load(other, WeatherModel.ICON_EU, runEu.minus(48, ChronoUnit.HOURS), List.of(40));
        Path foreign = Files.createDirectory(directory.resolve("keep"));
        store.forgetUnused(Set.of(other), Instant.now().minus(Duration.ofDays(1)));
        assertThat(store.runs(other, WeatherModel.ICON_EU)).hasSize(1);
        // recent data of an address nobody uses right now waits a day
        assertThat(store.runs(ADDRESS, WeatherModel.ICON_EU)).hasSize(2);
        store.forgetUnused(Set.of(ADDRESS), Instant.now().minus(Duration.ofDays(1)));
        assertThat(store.runs(other, WeatherModel.ICON_EU)).isEmpty();
        assertThat(foreign).exists();
        try (Stream<Path> left = Files.list(directory)) {
            assertThat(left).hasSize(2);
        }
    }
}
