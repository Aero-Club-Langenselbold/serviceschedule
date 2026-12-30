package de.ct.manager.schedule.flightprep.ingest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import de.ct.manager.schedule.flightprep.IconField;
import de.ct.manager.schedule.flightprep.IconGribReader;
import de.ct.manager.schedule.flightprep.IconGrid;
import de.ct.manager.schedule.flightprep.KnownPlace;
import de.ct.manager.schedule.flightprep.forecast.RasterStore;
import de.ct.manager.schedule.flightprep.forecast.RasterStore.Raster;
import de.ct.manager.schedule.flightprep.forecast.RegularGrid;
import de.ct.manager.schedule.flightprep.forecast.ThermalValue;
import de.ct.manager.schedule.flightprep.forecast.WeatherModel;
import de.ct.manager.schedule.flightprep.settings.InterfaceKind;
import de.ct.manager.schedule.flightprep.settings.OutboundHttp;

/** The stored maps against the original fields of the DWD, today's ones: {@code ./mvnw test -Pdwd}, needs the internet. */
@Tag("dwd")
class ThermalIngestLiveTest {

    private static final String ADDRESS = InterfaceKind.DWD.defaultAddress();

    @TempDir
    private Path directory;

    private final DwdOpenData source = new DwdOpenData(new OutboundHttp(), new IconGribReader());

    @ParameterizedTest
    @CsvSource({ "ICON_D2,12", "ICON_EU,37", "ICON_EU,85" })
    void testStoredValuesAreTheOnesOfTheModel(WeatherModel model, int lead) throws Exception {
        // the newest may still be arriving
        Instant run = source.runs(ADDRESS, model).stream().skip(1).filter(other -> model == WeatherModel.ICON_D2 || other.atOffset(ZoneOffset.UTC).getHour() % 6 == 0).skip(1).findFirst()
                .orElseThrow();
        RasterStore store = new RasterStore(directory);
        ThermalIngest ingest = new ThermalIngest(source, store, null, null, null, null, null);
        ingest.load(ADDRESS, model, run, List.of(lead));

        Raster raster = new Raster(ADDRESS, model, run, run.plus(lead, ChronoUnit.HOURS));
        int after = model.nextStep(lead);
        int before = model.stepBefore(after);
        // beyond the hourly steps: 84 and 87 for 85
        double weight = after == lead ? 1 : (lead - before) / (double) (after - before);
        IconGrid cells = new IconGrid(field(model, run, ModelField.CLAT, 0), field(model, run, ModelField.CLON, 0));
        for (KnownPlace place : KnownPlace.values()) {
            // the centre of the cell of the map the place lies in
            RegularGrid grid = RegularGrid.of(model);
            int target = grid.cellAt(place.longitude(), place.latitude());
            int cell = cells.nearestCell(grid.latitude(target), grid.longitude(target));
            short[] stored = store.cell(raster, target).orElseThrow();
            assertValue(stored, ThermalValue.TERRAIN, field(model, run, ModelField.HSURF, 0).values()[cell], 0.51);
            assertValue(stored, ThermalValue.COVER, mix(model, run, ModelField.CLCT, before, after, weight, cell), 0.51);
            assertValue(stored, ThermalValue.LOW_COVER, mix(model, run, ModelField.CLCL, before, after, weight, cell), 0.51);
            assertValue(stored, ThermalValue.CAPE, mix(model, run, ModelField.CAPE_ML, before, after, weight, cell), 0.51);
            assertValue(stored, ThermalValue.TEMPERATURE, mix(model, run, ModelField.T_2M, before, after, weight, cell) - 273.15, 0.006);
            assertValue(stored, ThermalValue.DEW_POINT, mix(model, run, ModelField.TD_2M, before, after, weight, cell) - 273.15, 0.006);
            double heat = -(value(model, run, ModelField.ASHFL_S, after, cell) * after - value(model, run, ModelField.ASHFL_S, before, cell) * before) / (after - before);
            assertValue(stored, ThermalValue.HEAT, heat, 0.51);
            assertThat(heat).isBetween(-300.0, 600.0);
            double rain = (value(model, run, ModelField.TOT_PREC, after, cell) - value(model, run, ModelField.TOT_PREC, before, cell)) / (after - before);
            assertValue(stored, ThermalValue.RAIN, rain, 0.006);
            if (heat > 0) {
                double top = mix(model, run, ModelField.HTOP_DC, before, after, weight, cell);
                double terrain = field(model, run, ModelField.HSURF, 0).values()[cell];
                if (top > terrain) {
                    assertValue(stored, ThermalValue.TOP, top, 0.51);
                }
            }
        }
    }

    private static void assertValue(short[] stored, ThermalValue value, double expected, double precision) {
        assertThat(value.decode(stored[value.ordinal()])).as(value.name()).isCloseTo(expected, within(precision));
    }

    private double mix(WeatherModel model, Instant run, ModelField field, int before, int after, double weight, int cell) throws Exception {
        return weight == 1 ? value(model, run, field, after, cell) : value(model, run, field, before, cell) * (1 - weight) + value(model, run, field, after, cell) * weight;
    }

    private float value(WeatherModel model, Instant run, ModelField field, int lead, int cell) throws Exception {
        return field(model, run, field, lead).values()[cell];
    }

    private final java.util.Map<String, IconField> fields = new java.util.HashMap<>();

    private IconField field(WeatherModel model, Instant run, ModelField field, int lead) throws Exception {
        String key = field + "/" + lead;
        if (!fields.containsKey(key)) {
            fields.put(key, source.load(ADDRESS, model, run, field, lead));
        }
        return fields.get(key);
    }
}
