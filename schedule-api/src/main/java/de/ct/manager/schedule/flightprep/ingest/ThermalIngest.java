package de.ct.manager.schedule.flightprep.ingest;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.IntStream;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import de.ct.manager.schedule.flightprep.IconField;
import de.ct.manager.schedule.flightprep.forecast.RasterStore;
import de.ct.manager.schedule.flightprep.forecast.RasterStore.Raster;
import de.ct.manager.schedule.flightprep.forecast.RegularGrid;
import de.ct.manager.schedule.flightprep.forecast.ThermalValue;
import de.ct.manager.schedule.flightprep.forecast.WeatherModel;
import de.ct.manager.schedule.flightprep.ingest.ModelField.Time;
import de.ct.manager.schedule.flightprep.ingest.ThermalEstimate.Conditions;
import de.ct.manager.schedule.flightprep.ingest.ThermalEstimate.Thermals;
import de.ct.manager.schedule.flightprep.settings.InterfaceError;
import de.ct.manager.schedule.flightprep.settings.InterfaceException;
import de.ct.manager.schedule.flightprep.settings.InterfaceHealth;
import de.ct.manager.schedule.flightprep.settings.InterfaceKind;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.CurrentTenant;
import de.ct.manager.schedule.tenant.ModuleAccess;
import de.ct.manager.schedule.tenant.TenantContext;
import de.ct.manager.schedule.tenant.Tenants;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

/**
 * Makes the thermal maps: looks every ten minutes for new runs of the DWD, loads the fields of the hours of daylight and
 * stores what {@link ThermalEstimate} makes of them ({@link RasterStore}). Once per address for all clubs that use the
 * module, nothing without any. A run only replaces the former one when it is complete; one that was interrupted goes on
 * where it stopped. {@code schedule.thermal-ingest.cron}: {@code -} switches the job off.
 */
@Component
@Slf4j
public class ThermalIngest {

    /** Hours in UTC maps are made for. */
    public static final int FIRST_HOUR = 5;
    public static final int LAST_HOUR = 19;
    /** From today, the wind has the same. */
    private static final int DAYS = 4;
    /** ICON-EU follows on ICON-D2 (48 hours); the overlap bridges runs of ICON-D2 that do not come. */
    private static final int FIRST_LEAD_EU = 36;
    /** Runs that reach far enough. */
    private static final int EU_RUN_EVERY = 6;
    /** Open pages still show the former one. */
    private static final int KEPT_RUNS = 2;
    private static final int PARALLEL = 4;
    /** Longer than any run is late, see {@code ForecastService}. */
    private static final Duration LATE = Duration.ofHours(12);
    private static final Duration ABANDONED = Duration.ofDays(1);

    private final ModelSource source;
    private final RasterStore store;
    private final InterfaceSettings settings;
    private final InterfaceHealth health;
    private final Tenants tenants;
    private final ModuleAccess modules;
    private final CurrentTenant currentTenant;

    private final AtomicBoolean running = new AtomicBoolean();
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final ExecutorService downloads = Executors.newFixedThreadPool(PARALLEL, Thread.ofVirtual().name("model-field-", 0).factory());
    /** The coordinates hardly ever change. Only used by the one that is {@link #running}. */
    private final Map<WeatherModel, CellMapping> mappings = new EnumMap<>(WeatherModel.class);

    public ThermalIngest(ModelSource source, RasterStore store, InterfaceSettings settings, InterfaceHealth health, Tenants tenants, ModuleAccess modules, CurrentTenant currentTenant) {
        this.source = source;
        this.store = store;
        this.settings = settings;
        this.health = health;
        this.tenants = tenants;
        this.modules = modules;
        this.currentTenant = currentTenant;
    }

    /** In the background: a run takes a minute or more, other jobs must not wait for it. */
    @Scheduled(cron = "${schedule.thermal-ingest.cron:0 */10 * * * *}")
    void start() {
        executor.execute(this::update);
    }

    /** Loads what is new; does nothing while it is at it already. */
    public void update() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        try {
            // first of all, so it also happens while the source fails or the disk is full
            store.forgetPast(Instant.now().truncatedTo(ChronoUnit.HOURS));
            Map<String, List<String>> clubs = new HashMap<>();
            tenants.forEachActive("Looking for weather models", () -> {
                if (modules.isActive(ClubModule.FLIGHT_PREPARATION)) {
                    settings.connection(InterfaceKind.DWD).ifPresent(connection -> clubs.computeIfAbsent(connection.address(), address -> new ArrayList<>()).add(currentTenant.id()));
                }
            });
            for (Map.Entry<String, List<String>> address : clubs.entrySet()) {
                Outcome outcome;
                try {
                    outcome = update(address.getKey());
                } catch (IOException e) {
                    log.error("The thermal maps could not be stored", e);
                    outcome = new Outcome(false, InterfaceError.STORAGE);
                }
                for (String club : address.getValue()) {
                    try (var scope = TenantContext.enter(club)) {
                        if (outcome.loaded) {
                            settings.dataLoaded(InterfaceKind.DWD);
                        }
                        // a new run of one model does not hide that the other one fails
                        health.record(InterfaceKind.DWD, outcome.error);
                    }
                }
            }
            store.forgetUnused(clubs.keySet(), Instant.now().minus(ABANDONED));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException e) {
            // the pages show the age of the maps
            log.error("The thermal maps could not be made", e);
        } finally {
            running.set(false);
        }
    }

    /** {@code error} {@code null}: all is well. {@code loaded}: a new run came. */
    private record Outcome(boolean loaded, InterfaceError error) {
    }

    /** Both models, also when one of them fails. */
    private Outcome update(String address) throws IOException, InterruptedException {
        InterfaceError error = null;
        boolean loaded = false;
        for (WeatherModel model : WeatherModel.values()) {
            try {
                loaded |= update(address, model);
            } catch (InterfaceException e) {
                log.warn("The maps of {} could not be made: {}", model, e.error());
                error = e.error();
            }
        }
        return new Outcome(loaded, error);
    }

    private boolean update(String address, WeatherModel model) throws InterfaceException, IOException, InterruptedException {
        Optional<Instant> stored = store.runs(address, model).stream().findFirst();
        Instant now = Instant.now();
        for (Instant run : source.runs(address, model)) {
            if (stored.isPresent() && !run.isAfter(stored.get())) {
                break;
            }
            if (model == WeatherModel.ICON_EU && run.atOffset(ZoneOffset.UTC).getHour() % EU_RUN_EVERY != 0) {
                continue;
            }
            List<Integer> leads = leads(model, run, now);
            if (!leads.isEmpty() && isComplete(address, model, run, leads)) {
                load(address, model, run, leads);
                return true;
            }
        }
        if (stored.isEmpty() || stored.get().isBefore(now.minus(LATE))) {
            // it answers, but there is nothing new to be had
            throw new InterfaceException(InterfaceError.INVALID);
        }
        return false;
    }

    /** The hours after the start of the run maps are made for: by day, not over yet and up to the last day. */
    static List<Integer> leads(WeatherModel model, Instant run, Instant now) {
        int first = model == WeatherModel.ICON_EU ? FIRST_LEAD_EU : 1;
        // the runs of the evening are used until the next morning
        LocalDate lastDay = run.plus(8, ChronoUnit.HOURS).atOffset(ZoneOffset.UTC).toLocalDate().plusDays(DAYS - 1L);
        Instant current = now.truncatedTo(ChronoUnit.HOURS);
        return IntStream.rangeClosed(first, model.hours()).filter(lead -> {
            Instant hour = run.plus(lead, ChronoUnit.HOURS);
            int hourOfDay = hour.atOffset(ZoneOffset.UTC).getHour();
            return hourOfDay >= FIRST_HOUR && hourOfDay <= LAST_HOUR && !hour.isBefore(current) && !hour.atOffset(ZoneOffset.UTC).toLocalDate().isAfter(lastDay);
        }).boxed().toList();
    }

    /** What a map of that hour is made of: the calculated hour itself or, further ahead, the ones around it. */
    private record Steps(int before, int after, double weight, int periodStart) {

        static Steps of(WeatherModel model, int lead) {
            int after = model.nextStep(lead);
            int periodStart = model.stepBefore(after);
            return after == lead ? new Steps(lead, lead, 0, periodStart) : new Steps(periodStart, after, (lead - periodStart) / (double) (after - periodStart), periodStart);
        }
    }

    private boolean isComplete(String address, WeatherModel model, Instant run, List<Integer> leads) throws InterfaceException {
        Set<Integer> moments = new LinkedHashSet<>();
        Set<Integer> sums = new LinkedHashSet<>();
        for (int lead : leads) {
            Steps steps = Steps.of(model, lead);
            moments.addAll(List.of(steps.before, steps.after));
            sums.add(steps.after);
            if (steps.periodStart > 0) {
                sums.add(steps.periodStart);
            }
        }
        for (Time time : Time.values()) {
            Set<Integer> needed = time == Time.CONSTANT ? Set.of(0) : time == Time.MOMENT ? moments : sums;
            for (ModelField field : ModelField.of(model, time)) {
                if (!source.leads(address, model, run, field).containsAll(needed)) {
                    return false;
                }
            }
        }
        return true;
    }

    void load(String address, WeatherModel model, Instant run, List<Integer> leads) throws InterfaceException, IOException, InterruptedException {
        long start = System.nanoTime();
        store.forgetUnfinished(address, model, run);
        List<Instant> done = store.startedHours(address, model, run);
        Fields fields = new Fields(address, model, run);
        CellMapping mapping = mapping(model, fields);
        float[] terrain = mapping.map(fields.get(ModelField.HSURF, 0));
        for (int lead : leads) {
            Instant hour = run.plus(lead, ChronoUnit.HOURS);
            if (!done.contains(hour)) {
                store.write(new Raster(address, model, run, hour), grids(model, Steps.of(model, lead), fields, mapping, terrain));
            }
        }
        store.finish(address, model, run, KEPT_RUNS);
        log.info("Thermal maps of {} from the run {}: {} hours in {} s", model, run, leads.size(), Duration.ofNanos(System.nanoTime() - start).toSeconds());
    }

    private CellMapping mapping(WeatherModel model, Fields fields) throws InterfaceException, InterruptedException {
        IconField clat = fields.get(ModelField.CLAT, 0);
        IconField clon = fields.get(ModelField.CLON, 0);
        CellMapping mapping = mappings.get(model);
        if (mapping == null || !mapping.isFor(clat, clon)) {
            mapping = new CellMapping(clat, clon, RegularGrid.of(model));
            mappings.put(model, mapping);
        }
        return mapping;
    }

    private static short[][] grids(WeatherModel model, Steps steps, Fields fields, CellMapping mapping, float[] terrain) throws InterfaceException, InterruptedException {
        fields.forgetBefore(steps.periodStart);
        fields.prepare(model, steps);
        ModelField base = model == WeatherModel.ICON_D2 ? ModelField.HBAS_SC : ModelField.HBAS_CON;
        Map<ModelField, float[]> before = new EnumMap<>(ModelField.class);
        Map<ModelField, float[]> after = new EnumMap<>(ModelField.class);
        for (ModelField field : ModelField.of(model, Time.MOMENT)) {
            before.put(field, mapping.map(fields.get(field, steps.before)));
            after.put(field, steps.after == steps.before ? before.get(field) : mapping.map(fields.get(field, steps.after)));
        }
        for (ModelField field : ModelField.of(model, Time.SINCE_RUN)) {
            before.put(field, steps.periodStart == 0 ? new float[terrain.length] : mapping.map(fields.get(field, steps.periodStart)));
            after.put(field, mapping.map(fields.get(field, steps.after)));
        }
        short[][] grids = new short[ThermalValue.values().length][terrain.length];
        for (int target = 0; target < terrain.length; target++) {
            int cell = target;
            var at = new Object() {
                double value(ModelField field) {
                    return steps.weight == 0 ? before.get(field)[cell] : before.get(field)[cell] * (1 - steps.weight) + after.get(field)[cell] * steps.weight;
                }

                /** Fields with a mark for "none" cannot be mixed: the closer hour. */
                double closest(ModelField field) {
                    return (steps.weight < 0.5 ? before : after).get(field)[cell];
                }
            };
            int hours = steps.after - steps.periodStart;
            // upward is negative in the model
            double heat = -ThermalEstimate.meanBetween(before.get(ModelField.ASHFL_S)[cell], steps.periodStart, after.get(ModelField.ASHFL_S)[cell], steps.after);
            double rain = Math.max(0, after.get(ModelField.TOT_PREC)[cell] - before.get(ModelField.TOT_PREC)[cell]) / hours;
            double convectiveBase = at.closest(base);
            double inhibition = at.closest(ModelField.CIN_ML);
            double temperature = at.value(ModelField.T_2M);
            double dewPoint = at.value(ModelField.TD_2M);
            double cape = at.value(ModelField.CAPE_ML);
            double lowCover = at.value(ModelField.CLCL);
            Thermals thermals = ThermalEstimate.of(new Conditions(terrain[cell], heat, at.value(ModelField.HTOP_DC), temperature, dewPoint, convectiveBase > 0 ? convectiveBase : Double.NaN, lowCover,
                    cape, inhibition < -900 ? Double.NaN : inhibition, rain));
            boolean known = !Double.isNaN(thermals.climb());
            for (ThermalValue value : ThermalValue.values()) {
                grids[value.ordinal()][cell] = value.encode(switch (value) {
                    case CLIMB -> thermals.climb();
                    case TOP -> thermals.top();
                    case CEILING -> thermals.ceiling();
                    case CLOUD_BASE -> thermals.cloudBase();
                    case CONDENSATION -> thermals.condensation();
                    case CLOUD_SOURCE -> known ? thermals.cloudSource().ordinal() : Double.NaN;
                    case HINT -> known ? thermals.hint().ordinal() : Double.NaN;
                    case COVER -> at.value(ModelField.CLCT);
                    case LOW_COVER -> lowCover;
                    case HEAT -> heat;
                    case CAPE -> cape;
                    case RAIN -> rain;
                    case TEMPERATURE -> ThermalEstimate.celsius(temperature);
                    case DEW_POINT -> ThermalEstimate.celsius(dewPoint);
                    case TERRAIN -> terrain[cell];
                });
            }
        }
        return grids;
    }

    /** The fields of one run, kept as long as a following hour needs them. */
    private final class Fields {
        private record Key(ModelField field, int lead) {
        }

        private final String address;
        private final WeatherModel model;
        private final Instant run;
        private final Map<Key, Future<IconField>> loading = new HashMap<>();

        Fields(String address, WeatherModel model, Instant run) {
            this.address = address;
            this.model = model;
            this.run = run;
        }

        private Future<IconField> load(ModelField field, int lead) {
            return loading.computeIfAbsent(new Key(field, lead), key -> downloads.submit(() -> source.load(address, model, run, field, lead)));
        }

        /** All at once, so they load beside each other. */
        void prepare(WeatherModel model, Steps steps) {
            for (ModelField field : ModelField.of(model, Time.MOMENT)) {
                load(field, steps.before);
                load(field, steps.after);
            }
            for (ModelField field : ModelField.of(model, Time.SINCE_RUN)) {
                if (steps.periodStart > 0) {
                    load(field, steps.periodStart);
                }
                load(field, steps.after);
            }
        }

        IconField get(ModelField field, int lead) throws InterfaceException, InterruptedException {
            try {
                return load(field, lead).get();
            } catch (ExecutionException e) {
                // no use in loading the rest
                loading.values().forEach(other -> other.cancel(true));
                if (e.getCause() instanceof InterfaceException failure) {
                    throw failure;
                }
                throw new IllegalStateException("Field " + field + " of the hour " + lead, e.getCause());
            }
        }

        void forgetBefore(int lead) {
            loading.keySet().removeIf(key -> key.lead < lead);
        }
    }

    @PreDestroy
    void stop() {
        downloads.shutdownNow();
        executor.shutdownNow();
    }
}
