package de.ct.manager.schedule.flightprep.forecast;

import java.io.EOFException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.NotDirectoryException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The converted fields of the weather models as files: {@code <directory>/<address>/<model>/<run>/<hour>}, one file per
 * hour with the grid of every {@link ThermalValue} after the other, uncompressed so single places are read without the
 * rest. They hold no data of a club and are shared by all clubs that read from the same address. A run is written into a
 * directory of its own ({@code .part}) and only seen once it is complete.
 */
@Component
public class RasterStore {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyyMMddHH");
    private static final Pattern TIME_NAME = Pattern.compile("[0-9]{10}");
    private static final Pattern ADDRESS_NAME = Pattern.compile("[0-9a-f]{16}");
    private static final String PART = ".part";
    private static final long NEEDED_BYTES = 2_000_000_000L;

    private final Path directory;

    public RasterStore(@Value("${app.flightPreparationDirectory}") Path directory) {
        this.directory = directory.toAbsolutePath().normalize();
    }

    /** One hour of one run. */
    public record Raster(String address, WeatherModel model, Instant run, Instant hour) {
    }

    /** Newest first, complete ones only. */
    public List<Instant> runs(String address, WeatherModel model) {
        return names(models(address, model)).filter(name -> TIME_NAME.matcher(name).matches()).flatMap(name -> time(name).stream()).sorted(Comparator.reverseOrder()).toList();
    }

    public List<Instant> hours(String address, WeatherModel model, Instant run) {
        return hours(models(address, model).resolve(name(run)));
    }

    /** When the run was made; empty when it is not there (any more). */
    public Optional<Instant> loadedAt(String address, WeatherModel model, Instant run) {
        Path directory = models(address, model).resolve(name(run));
        // of the last hour, which is the last one to be deleted; the directory changes with every deletion
        return hours(directory).stream().reduce((one, other) -> other).flatMap(hour -> {
            try {
                return Optional.of(Files.getLastModifiedTime(directory.resolve(name(hour))).toInstant());
            } catch (IOException e) {
                return Optional.empty();
            }
        });
    }

    private static List<Instant> hours(Path run) {
        return names(run).filter(name -> TIME_NAME.matcher(name).matches()).flatMap(name -> time(name).stream()).sorted().toList();
    }

    /** The grid of one value; empty when the hour is not there (any more). */
    public Optional<short[]> grid(Raster raster, ThermalValue value) {
        int size = RegularGrid.of(raster.model()).size();
        return read(raster, (long) value.ordinal() * size * Short.BYTES, size);
    }

    /** Every value of one cell, in the order of {@link ThermalValue}. */
    public Optional<short[]> cell(Raster raster, int cell) {
        long size = RegularGrid.of(raster.model()).size();
        short[] result = new short[ThermalValue.values().length];
        try (FileChannel file = FileChannel.open(path(raster))) {
            for (int value = 0; value < result.length; value++) {
                result[value] = read(file, (value * size + cell) * Short.BYTES, 1)[0];
            }
            return Optional.of(result);
        } catch (NoSuchFileException e) {
            return Optional.empty();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Optional<short[]> read(Raster raster, long position, int count) {
        try (FileChannel file = FileChannel.open(path(raster))) {
            return Optional.of(read(file, position, count));
        } catch (NoSuchFileException e) {
            return Optional.empty();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static short[] read(FileChannel file, long position, int count) throws IOException {
        ByteBuffer bytes = ByteBuffer.allocate(count * Short.BYTES);
        while (bytes.hasRemaining()) {
            if (file.read(bytes, position + bytes.position()) < 0) {
                throw new EOFException("Incomplete raster");
            }
        }
        short[] result = new short[count];
        bytes.flip().asShortBuffer().get(result);
        return result;
    }

    // --- writing, by the job only

    /** The hours of a run that was not finished, it goes on there. */
    public List<Instant> startedHours(String address, WeatherModel model, Instant run) {
        return hours(part(address, model, run));
    }

    /** {@code grids}: one per {@link ThermalValue}. */
    public void write(Raster raster, short[][] grids) throws IOException {
        Path run = part(raster.address(), raster.model(), raster.run());
        Files.createDirectories(run);
        if (Files.getFileStore(run).getUsableSpace() < NEEDED_BYTES) {
            throw new IOException("Less than 2 GB left for the data of the flight preparation");
        }
        Path target = run.resolve(name(raster.hour()));
        Path unfinished = run.resolve(name(raster.hour()) + ".tmp");
        try (FileChannel file = FileChannel.open(unfinished, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
            for (short[] grid : grids) {
                ByteBuffer bytes = ByteBuffer.allocate(grid.length * Short.BYTES);
                bytes.asShortBuffer().put(grid);
                while (bytes.hasRemaining()) {
                    file.write(bytes);
                }
            }
        }
        Files.move(unfinished, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /** From now on the run is seen. Runs before the {@code kept} newest ones go, unfinished ones as well. */
    public void finish(String address, WeatherModel model, Instant run, int kept) throws IOException {
        Files.move(part(address, model, run), models(address, model).resolve(name(run)), StandardCopyOption.ATOMIC_MOVE);
        List<Instant> runs = runs(address, model);
        for (Instant old : runs.subList(Math.min(kept, runs.size()), runs.size())) {
            delete(models(address, model).resolve(name(old)));
        }
        forgetUnfinished(address, model, null);
    }

    /** Unfinished runs except this one. */
    public void forgetUnfinished(String address, WeatherModel model, Instant except) throws IOException {
        for (String name : names(models(address, model)).toList()) {
            if (name.endsWith(PART) && TIME_NAME.matcher(name.substring(0, name.length() - PART.length())).matches() && (except == null || !name.equals(name(except) + PART))) {
                delete(models(address, model).resolve(name));
            }
        }
    }

    /** Hours that are over, of every address and run, also while no new runs come; runs without any hour left go as a whole. */
    public void forgetPast(Instant before) throws IOException {
        for (String address : names(directory).filter(name -> ADDRESS_NAME.matcher(name).matches()).toList()) {
            for (WeatherModel model : WeatherModel.values()) {
                Path runs = directory.resolve(address).resolve(model.name());
                for (String name : names(runs).filter(other -> TIME_NAME.matcher(other.replace(PART, "")).matches()).toList()) {
                    Path run = runs.resolve(name);
                    List<Instant> hours = hours(run);
                    for (Instant hour : hours) {
                        if (hour.isBefore(before)) {
                            Files.deleteIfExists(run.resolve(name(hour)));
                        }
                    }
                    if (hours.stream().allMatch(hour -> hour.isBefore(before))) {
                        delete(run);
                    }
                }
            }
        }
    }

    /** Data of addresses no club reads any more, once their last run is older than {@code before}. */
    public void forgetUnused(Set<String> usedAddresses, Instant before) throws IOException {
        Set<String> used = usedAddresses.stream().map(RasterStore::addressName).collect(java.util.stream.Collectors.toSet());
        for (String name : names(directory).filter(other -> ADDRESS_NAME.matcher(other).matches() && !used.contains(other)).toList()) {
            Path unused = directory.resolve(name);
            boolean recent = Stream.of(WeatherModel.values()).flatMap(model -> names(unused.resolve(model.name()))).map(run -> run.replace(PART, ""))
                    .flatMap(run -> time(run).stream()).anyMatch(run -> run.isAfter(before));
            if (!recent) {
                delete(unused);
            }
        }
    }

    private static void delete(Path path) throws IOException {
        try (Stream<Path> files = Files.walk(path)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(file);
            }
        }
    }

    // --- names

    private Path path(Raster raster) {
        return models(raster.address(), raster.model()).resolve(name(raster.run())).resolve(name(raster.hour()));
    }

    private Path part(String address, WeatherModel model, Instant run) {
        return models(address, model).resolve(name(run) + PART);
    }

    private Path models(String address, WeatherModel model) {
        return directory.resolve(addressName(address)).resolve(model.name());
    }

    private static String addressName(String address) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(address.getBytes(StandardCharsets.UTF_8)), 0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String name(Instant time) {
        return TIME.format(time.atOffset(ZoneOffset.UTC));
    }

    private static Optional<Instant> time(String name) {
        try {
            return Optional.of(LocalDateTime.parse(name, TIME).toInstant(ZoneOffset.UTC));
        } catch (DateTimeException e) {
            return Optional.empty();
        }
    }

    private static Stream<String> names(Path directory) {
        try (Stream<Path> files = Files.list(directory)) {
            return files.map(file -> file.getFileName().toString()).toList().stream();
        } catch (NoSuchFileException | NotDirectoryException e) {
            return Stream.empty();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
