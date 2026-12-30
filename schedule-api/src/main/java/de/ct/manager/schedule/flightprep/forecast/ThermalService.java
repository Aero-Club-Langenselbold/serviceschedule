package de.ct.manager.schedule.flightprep.forecast;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import de.ct.manager.schedule.flightprep.forecast.ForecastDtos.RunInfo;
import de.ct.manager.schedule.flightprep.forecast.RasterStore.Raster;
import de.ct.manager.schedule.flightprep.forecast.ThermalDtos.LayerInfo;
import de.ct.manager.schedule.flightprep.forecast.ThermalDtos.LegendStep;
import de.ct.manager.schedule.flightprep.forecast.ThermalDtos.ThermalHour;
import de.ct.manager.schedule.flightprep.forecast.ThermalDtos.ThermalPoint;
import de.ct.manager.schedule.flightprep.forecast.ThermalDtos.ThermalStep;
import de.ct.manager.schedule.flightprep.forecast.ThermalDtos.ThermalTimeline;
import de.ct.manager.schedule.flightprep.forecast.ThermalValue.CloudSource;
import de.ct.manager.schedule.flightprep.forecast.ThermalValue.ThermalHint;
import de.ct.manager.schedule.flightprep.ingest.ThermalEstimate;
import de.ct.manager.schedule.flightprep.settings.FlightPrepInterface;
import de.ct.manager.schedule.flightprep.settings.InterfaceKind;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings.Connection;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings;
import de.ct.manager.schedule.util.ClubClock;
import de.ct.manager.schedule.util.RequestDatabaseConnection;

/** Reads the stored thermal maps: every hour from the finer model as long as it reaches, then from the other one. */
@Service
public class ThermalService {

    private static final int DAYS = 4;
    /** From the third day on (0 = today) the maps are marked as less certain. */
    private static final int UNCERTAIN_FROM = 2;

    /** Drawn tiles in memory, some ten kilobytes each: on a fine day everybody looks at the same hours. */
    private static final int KEPT_TILES = 1_500;

    private record TileKey(ThermalLayer layer, Raster raster, int zoom, int x, int y) {
    }

    private final RasterStore store;
    private final InterfaceSettings settings;
    private final ClubClock clock;
    private final RequestDatabaseConnection databaseConnection;
    private final Map<TileKey, byte[]> tiles = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<TileKey, byte[]> eldest) {
            return size() > KEPT_TILES;
        }
    });
    /** More at once are not drawn faster, but every one of them holds whole grids in memory. */
    private final Semaphore drawing = new Semaphore(Runtime.getRuntime().availableProcessors());

    public ThermalService(RasterStore store, InterfaceSettings settings, ClubClock clock, RequestDatabaseConnection databaseConnection) {
        this.databaseConnection = databaseConnection;
        this.store = store;
        this.settings = settings;
        this.clock = clock;
    }

    private Optional<String> address() {
        return settings.connection(InterfaceKind.DWD).map(Connection::address);
    }

    /** What went wrong when the job looked for new runs the last time. */
    private String problem() {
        FlightPrepInterface setting = settings.get(InterfaceKind.DWD);
        return setting.getLastError() == null ? null : setting.getLastError().name();
    }

    private List<ThermalStep> steps(String address) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.HOURS);
        LocalDate today = clock.today();
        TreeMap<Instant, ThermalStep> steps = new TreeMap<>();
        for (WeatherModel model : WeatherModel.values()) {
            store.runs(address, model).stream().findFirst().ifPresent(run -> {
                for (Instant hour : store.hours(address, model, run)) {
                    LocalDate day = hour.atZone(clock.zone()).toLocalDate();
                    if (!hour.isBefore(now) && day.isBefore(today.plusDays(DAYS))) {
                        steps.putIfAbsent(hour, new ThermalStep(hour, model, run, !model.covers(run, hour), !day.isBefore(today.plusDays(UNCERTAIN_FROM))));
                    }
                }
            });
        }
        return List.copyOf(steps.values());
    }

    private record ModelRun(WeatherModel model, Instant run) {
    }

    private List<RunInfo> runs(String address, List<ThermalStep> steps) {
        return steps.stream().map(step -> new ModelRun(step.model(), step.run())).distinct()
                .map(used -> new RunInfo(used.model, used.run, ForecastService.isOutdated(used.run), store.loadedAt(address, used.model, used.run).orElse(null))).toList();
    }

    public ThermalTimeline timeline() {
        Optional<String> address = address();
        List<ThermalStep> steps = address.map(this::steps).orElse(List.of());
        List<LayerInfo> layers = Arrays.stream(ThermalLayer.values()).map(ThermalService::info).toList();
        return new ThermalTimeline(address.isEmpty() ? ForecastDtos.OFF : problem(), address.map(from -> runs(from, steps)).orElse(List.of()), steps, layers, ThermalEstimate.OWN_SINK, ThermalTiles.MAX_ZOOM);
    }

    private static LayerInfo info(ThermalLayer layer) {
        List<ThermalLayer.Step> steps = new ArrayList<>(layer.steps());
        if (layer.blue() != null) {
            steps.add(layer.blue());
        }
        return new LayerInfo(layer, steps.stream().map(step -> new LegendStep(step.from(), step.code(), "#%06x".formatted(step.rgb()))).toList(), layer.densities());
    }

    /** Empty for an hour or run that is not there (any more) and while the source is switched off. */
    public Optional<byte[]> tile(ThermalLayer layer, WeatherModel model, Instant run, Instant at, int zoom, int x, int y) {
        Optional<TileKey> wanted = address().map(address -> new TileKey(layer, new Raster(address, model, run, at), zoom, x, y));
        databaseConnection.release();
        if (wanted.isEmpty()) {
            return Optional.empty();
        }
        byte[] known = tiles.get(wanted.get());
        if (known != null) {
            return Optional.of(known);
        }
        drawing.acquireUninterruptibly();
        try {
            // somebody else may have drawn it meanwhile
            return Optional.ofNullable(tiles.get(wanted.get())).or(() -> draw(wanted.get()));
        } finally {
            drawing.release();
        }
    }

    private Optional<byte[]> draw(TileKey key) {
        ThermalLayer layer = key.layer;
        Optional<byte[]> tile = store.grid(key.raster, layer.value()).flatMap(values -> {
            Optional<short[]> second = layer.second() == null ? Optional.of(values) : store.grid(key.raster, layer.second());
            return second.map(other -> ThermalTiles.draw(layer, RegularGrid.of(key.raster.model()), values, other, key.zoom, key.x, key.y));
        });
        tile.ifPresent(drawn -> tiles.put(key, drawn));
        return tile;
    }

    @Scheduled(fixedDelay = 1, initialDelay = 1, timeUnit = TimeUnit.HOURS)
    void forgetPast() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.HOURS);
        synchronized (tiles) {
            tiles.keySet().removeIf(tile -> tile.raster.hour().isBefore(now));
        }
    }

    public ThermalPoint point(double lon, double lat) {
        Optional<String> address = address();
        if (address.isEmpty()) {
            return new ThermalPoint(ForecastDtos.OFF, lon, lat, null, List.of(), List.of());
        }
        String problem = problem();
        databaseConnection.release();
        List<ThermalHour> hours = new ArrayList<>();
        Integer terrain = null;
        for (ThermalStep step : steps(address.get())) {
            int cell = RegularGrid.of(step.model()).cellAt(lon, lat);
            Optional<short[]> values = cell < 0 ? Optional.empty() : store.cell(new Raster(address.get(), step.model(), step.run(), step.at()), cell);
            // the edge of the area has no values
            if (values.isPresent() && values.get()[ThermalValue.CLIMB.ordinal()] != ThermalValue.NONE) {
                Values at = new Values(values.get());
                hours.add(new ThermalHour(step, at.number(ThermalValue.CLIMB), at.whole(ThermalValue.TOP), at.whole(ThermalValue.CEILING), at.whole(ThermalValue.CLOUD_BASE),
                        CloudSource.values()[at.whole(ThermalValue.CLOUD_SOURCE)], at.whole(ThermalValue.CONDENSATION), ThermalHint.values()[at.whole(ThermalValue.HINT)],
                        at.whole(ThermalValue.COVER), at.whole(ThermalValue.LOW_COVER), at.whole(ThermalValue.HEAT), at.whole(ThermalValue.CAPE), at.number(ThermalValue.RAIN),
                        at.number(ThermalValue.TEMPERATURE), at.number(ThermalValue.DEW_POINT)));
                terrain = terrain == null ? at.whole(ThermalValue.TERRAIN) : terrain;
            }
        }
        return new ThermalPoint(problem, lon, lat, terrain, runs(address.get(), hours.stream().map(ThermalHour::step).toList()), hours);
    }

    private record Values(short[] stored) {

        Double number(ThermalValue value) {
            double number = value.decode(stored[value.ordinal()]);
            return Double.isNaN(number) ? null : number;
        }

        Integer whole(ThermalValue value) {
            Double number = number(value);
            return number == null ? null : (int) Math.round(number);
        }
    }
}
