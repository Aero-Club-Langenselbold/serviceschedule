package de.ct.manager.schedule.flightprep.ingest;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import de.ct.manager.schedule.flightprep.IconField;
import de.ct.manager.schedule.flightprep.IconGribReader;
import de.ct.manager.schedule.flightprep.forecast.WeatherModel;
import de.ct.manager.schedule.flightprep.settings.InterfaceError;
import de.ct.manager.schedule.flightprep.settings.InterfaceException;
import de.ct.manager.schedule.flightprep.settings.OutboundHttp;
import lombok.extern.slf4j.Slf4j;

/**
 * The open data server of the DWD: {@code <address><model>/p/<field>/r/<run>/s/PT<hours>H00M.grib2}, one field per file
 * and a page of links per directory. It keeps the runs of the last 24 hours.
 */
@Component
@Slf4j
public class DwdOpenData implements ModelSource {

    private static final Map<WeatherModel, String> DIRECTORIES = Map.of(WeatherModel.ICON_D2, "icon-d2", WeatherModel.ICON_EU, "icon-eu");
    /** The colon escaped, as in the links of the server. */
    private static final DateTimeFormatter RUN = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH'%3A'mm");
    private static final Pattern RUN_LINK = Pattern.compile("href=\"([0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2})(?::|%3A)00/?\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern STEP_LINK = Pattern.compile("href=\"PT([0-9]{3})H00M\\.grib2\"");
    private static final int MAX_PAGE_BYTES = 1_000_000;
    private static final int MAX_FIELD_BYTES = 8_000_000;
    /** Every GRIB message ends with it. */
    private static final byte[] END = "7777".getBytes(StandardCharsets.US_ASCII);

    private final OutboundHttp http;
    private final IconGribReader reader;

    public DwdOpenData(OutboundHttp http, IconGribReader reader) {
        this.http = http;
        this.reader = reader;
    }

    @Override
    public List<Instant> runs(String address, WeatherModel model) throws InterfaceException {
        List<Instant> runs = RUN_LINK.matcher(page(address + field(model, ModelField.ASHFL_S))).results()
                .map(link -> LocalDateTime.parse(link.group(1) + ":00").toInstant(ZoneOffset.UTC)).distinct().sorted(Comparator.reverseOrder()).toList();
        if (runs.isEmpty()) {
            throw new InterfaceException(InterfaceError.INVALID);
        }
        return runs;
    }

    @Override
    public Set<Integer> leads(String address, WeatherModel model, Instant run, ModelField field) throws InterfaceException {
        try {
            return STEP_LINK.matcher(page(address + field(model, field) + RUN.format(run.atOffset(ZoneOffset.UTC)) + "/s/")).results().map(link -> Integer.valueOf(link.group(1)))
                    .collect(Collectors.toSet());
        } catch (InterfaceException e) {
            if (e.error() == InterfaceError.INVALID) {
                // the directory comes with the first file
                return Set.of();
            }
            throw e;
        }
    }

    @Override
    public IconField load(String address, WeatherModel model, Instant run, ModelField field, int lead) throws InterfaceException {
        String path = field(model, field) + RUN.format(run.atOffset(ZoneOffset.UTC)) + "/s/PT%03dH00M.grib2".formatted(lead);
        byte[] content = http.get(URI.create(address + path), Map.of(), MAX_FIELD_BYTES);
        try {
            if (content.length < END.length || !java.util.Arrays.equals(content, content.length - END.length, content.length, END, 0, END.length)) {
                throw new IOException("Cut off: " + path);
            }
            IconField result = reader.read(path, content);
            check(path, result, run, field, lead);
            return result;
        } catch (IOException e) {
            log.warn("Field of a weather model not usable: {}", e.getMessage());
            throw new InterfaceException(InterfaceError.INVALID);
        }
    }

    private static void check(String path, IconField found, Instant run, ModelField field, int lead) throws IOException {
        Duration period = field.time() == ModelField.Time.SINCE_RUN ? Duration.ofHours(lead) : Duration.ZERO;
        if (!found.parameter().equals(field.parameter()) || !found.run().equals(run) || !found.validAt().equals(run.plus(Duration.ofHours(lead))) || !found.period().equals(period)) {
            throw new IOException("%s holds %s of %s for %s over %s".formatted(path, found.parameter(), found.run(), found.validAt(), found.period()));
        }
    }

    private static String field(WeatherModel model, ModelField field) {
        return DIRECTORIES.get(model) + "/p/" + field.name() + "/r/";
    }

    private String page(String address) throws InterfaceException {
        return new String(http.get(URI.create(address), Map.of(), MAX_PAGE_BYTES), StandardCharsets.UTF_8);
    }
}
