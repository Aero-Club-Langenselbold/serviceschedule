package de.ct.manager.schedule.flightprep.forecast;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import de.ct.manager.schedule.flightprep.aviation.AviationData.Box;
import de.ct.manager.schedule.flightprep.forecast.ForecastSource.Detail;
import de.ct.manager.schedule.flightprep.forecast.ForecastSource.PlaceForecast;
import de.ct.manager.schedule.flightprep.forecast.ForecastSource.Position;
import de.ct.manager.schedule.flightprep.settings.CallBudget;
import de.ct.manager.schedule.flightprep.settings.CallBudget.Limit;
import de.ct.manager.schedule.flightprep.settings.InterfaceError;
import de.ct.manager.schedule.flightprep.settings.InterfaceException;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings.Connection;
import jakarta.annotation.PreDestroy;

/**
 * The forecasts read so far, in memory and for all clubs of the installation: the weather is the same for everybody, only
 * the address (with its key) tells them apart. A place is asked for once per run of the model. While the source fails, the
 * former forecast stays with its own run, so the page can say how old it is.
 */
@Component
public class ForecastStore {

    /** Below what Open-Meteo allows without a key (600, 5,000 and 10,000), counted per address of the server. */
    private static final Limit[] LIMITS = { new Limit(Duration.ofMinutes(1), 500), new Limit(Duration.ofHours(1), 4_500), new Limit(Duration.ofDays(1), 9_000) };
    /** The map takes by far the most, the rest is kept for places and routes. */
    private static final double SHARE_OF_THE_MAP = 0.75;
    /** Places in one request. */
    private static final int TOGETHER = 16;
    private static final int PARALLEL = 4;
    private static final Duration RUN_CHECKED_FOR = Duration.ofMinutes(5);
    /** How long a forecast counts as new while the run is unknown. */
    private static final Duration FRESH_WITHOUT_RUN = Duration.ofHours(1);
    private static final Duration USABLE = Duration.ofHours(24);

    /** {@code value} {@code null}: the model does not reach this place. */
    record Stored<V>(Instant run, Instant from, Instant loadedAt, V value) {
    }

    /** What happened while answering one request: {@code asked} whether the source answered, {@code error} why it did not. */
    static final class Attempt {
        private boolean asked;
        private InterfaceError error;

        synchronized void succeeded() {
            asked = true;
        }

        synchronized void failed(InterfaceError reason) {
            error = reason;
        }

        synchronized boolean asked() {
            return asked;
        }

        synchronized InterfaceError error() {
            return error;
        }
    }

    private record RunKey(Connection connection, WeatherModel model) {
    }

    private record KnownRun(Instant run, Instant checkedAt) {
    }

    private record Key(Connection connection, WeatherModel model, Position place) {
    }

    /** The forecasts of one kind; the ones not used for longest go first. */
    final class Places<V> {
        private final Detail detail;
        private final double share;
        private final Function<PlaceForecast, V> compact;
        private final Map<Key, Stored<V>> stored;
        private final Map<RunKey, ReentrantLock> locks = new ConcurrentHashMap<>();
        /** Places somebody waits for. */
        private final Map<RunKey, Set<Position>> wanted = new ConcurrentHashMap<>();

        Places(Detail detail, int size, double share, Function<PlaceForecast, V> compact) {
            this.detail = detail;
            this.share = share;
            this.compact = compact;
            this.stored = new LinkedHashMap<>(16, 0.75f, true) {
                private static final long serialVersionUID = 1L;

                @Override
                protected boolean removeEldestEntry(Map.Entry<Key, Stored<V>> eldest) {
                    return size() > size;
                }
            };
        }

        /** What there is for the places, those that could not be loaded are missing. */
        Map<Position, Stored<V>> get(Connection connection, WeatherModel model, List<Position> places, Instant from, int hours, Attempt attempt) {
            Instant run = run(connection, model, attempt);
            List<Position> missing = missing(connection, model, places, from, run);
            if (!missing.isEmpty()) {
                RunKey key = new RunKey(connection, model);
                Set<Position> waiting = wanted.computeIfAbsent(key, other -> ConcurrentHashMap.newKeySet());
                waiting.addAll(missing);
                // one at a time, together with the places of everybody who waits: they find them loaded
                ReentrantLock lock = locks.computeIfAbsent(key, other -> new ReentrantLock());
                lock.lock();
                try {
                    if (!missing(connection, model, places, from, run).isEmpty()) {
                        Set<Position> together = new LinkedHashSet<>(missing);
                        together.addAll(waiting);
                        waiting.removeAll(together);
                        load(connection, model, missing(connection, model, List.copyOf(together), from, run), from, hours, run, attempt);
                    }
                } finally {
                    // loaded by somebody else meanwhile: nobody has to load them once more
                    waiting.removeAll(missing);
                    lock.unlock();
                }
            }
            Map<Position, Stored<V>> result = new HashMap<>();
            Instant oldest = Instant.now().minus(USABLE);
            synchronized (stored) {
                for (Position place : places) {
                    Stored<V> entry = stored.get(new Key(connection, model, place));
                    if (entry != null && entry.loadedAt().isAfter(oldest)) {
                        result.put(place, entry);
                    }
                }
            }
            return result;
        }

        /** What is too old to be shown anyway. */
        void forgetOld(Instant before) {
            synchronized (stored) {
                stored.values().removeIf(entry -> !entry.loadedAt().isAfter(before));
            }
        }

        private List<Position> missing(Connection connection, WeatherModel model, List<Position> places, Instant from, Instant run) {
            Instant fresh = Instant.now().minus(FRESH_WITHOUT_RUN);
            synchronized (stored) {
                return places.stream().distinct().filter(place -> {
                    Stored<V> entry = stored.get(new Key(connection, model, place));
                    return entry == null || !entry.from().equals(from) || (run == null ? entry.loadedAt().isBefore(fresh) : !run.equals(entry.run()));
                }).toList();
            }
        }

        private void load(Connection connection, WeatherModel model, List<Position> places, Instant from, int hours, Instant run, Attempt attempt) {
            List<Future<?>> parts = new ArrayList<>();
            for (int start = 0; start < places.size(); start += TOGETHER) {
                List<Position> part = places.subList(start, Math.min(places.size(), start + TOGETHER));
                parts.add(executor.submit(() -> loadPart(connection, model, part, from, hours, run, attempt)));
            }
            for (Future<?> part : parts) {
                try {
                    part.get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (java.util.concurrent.ExecutionException e) {
                    throw new IllegalStateException(e.getCause());
                }
            }
        }

        private void loadPart(Connection connection, WeatherModel model, List<Position> places, Instant from, int hours, Instant run, Attempt attempt) {
            CallBudget budget = budget(connection);
            double cost = source.cost(detail) * places.size();
            try {
                budget.take(cost, share);
                List<PlaceForecast> forecasts = source.load(connection, model, detail, places, from, hours);
                attempt.succeeded();
                for (int index = 0; index < places.size(); index++) {
                    PlaceForecast forecast = forecasts.get(index);
                    boolean covered = forecast.hours().stream().anyMatch(hour -> !hour.isMissing());
                    put(connection, model, places.get(index), new Stored<>(run, from, Instant.now(), covered ? compact.apply(forecast) : null));
                }
            } catch (InterfaceException e) {
                // one place outside of the finer model spoils the whole request; the other one covers the whole area
                if (e.error() == InterfaceError.INVALID && run != null && model == WeatherModel.ICON_D2) {
                    // refused requests count as one
                    budget.giveBack(cost - 1);
                    if (places.size() == 1) {
                        put(connection, model, places.getFirst(), new Stored<>(run, from, Instant.now(), null));
                    } else {
                        int half = places.size() / 2;
                        loadPart(connection, model, places.subList(0, half), from, hours, run, attempt);
                        loadPart(connection, model, places.subList(half, places.size()), from, hours, run, attempt);
                    }
                    return;
                }
                budget.failed(e.error());
                attempt.failed(e.error());
            }
        }

        private void put(Connection connection, WeatherModel model, Position place, Stored<V> entry) {
            synchronized (stored) {
                stored.put(new Key(connection, model, place), entry);
            }
        }
    }

    private final ForecastSource source;
    private final Map<Connection, CallBudget> budgets = new ConcurrentHashMap<>();
    private final Map<RunKey, KnownRun> runs = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newFixedThreadPool(PARALLEL, Thread.ofVirtual().name("forecast-", 0).factory());

    private final Places<WindSeries> map = new Places<>(Detail.WIND_MAP, 4_000, SHARE_OF_THE_MAP, WindSeries::of);
    private final Places<PlaceForecast> route = new Places<>(Detail.ROUTE, 400, 1, Function.identity());
    private final Places<PlaceForecast> places = new Places<>(Detail.PLACE, 200, 1, Function.identity());

    public ForecastStore(ForecastSource source) {
        this.source = source;
    }

    Places<WindSeries> map() {
        return map;
    }

    Places<PlaceForecast> route() {
        return route;
    }

    Places<PlaceForecast> places() {
        return places;
    }

    /** Whether it is worth asking the models at all. */
    static boolean isInArea(Position place) {
        return Box.AREA.contains(place.lon(), place.lat());
    }

    private CallBudget budget(Connection connection) {
        // paying customers have other limits, the source tells when they are reached
        return budgets.computeIfAbsent(connection, key -> new CallBudget(Instant::now, key.apiKey().isPresent() ? new Limit[0] : LIMITS));
    }

    /** The current run, {@code null} while the source does not say. Asking for it does not count towards the limits. */
    Instant run(Connection connection, WeatherModel model, Attempt attempt) {
        RunKey key = new RunKey(connection, model);
        KnownRun known = runs.get(key);
        Instant now = Instant.now();
        if (known != null && known.checkedAt().isAfter(now.minus(RUN_CHECKED_FOR))) {
            return known.run();
        }
        CallBudget budget = budget(connection);
        Instant run;
        try {
            budget.take(0, Double.MAX_VALUE);
            run = source.run(connection, model);
            attempt.succeeded();
        } catch (InterfaceException e) {
            budget.failed(e.error());
            attempt.failed(e.error());
            run = null;
        }
        runs.put(key, new KnownRun(run, now));
        return run;
    }

    @Scheduled(fixedDelay = 1, initialDelay = 1, timeUnit = TimeUnit.HOURS)
    void forgetOld() {
        Instant before = Instant.now().minus(USABLE);
        List.of(map, route, places).forEach(kind -> kind.forgetOld(before));
    }

    @PreDestroy
    void stop() {
        executor.shutdownNow();
    }
}
