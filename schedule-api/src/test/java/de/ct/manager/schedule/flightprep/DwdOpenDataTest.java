package de.ct.manager.schedule.flightprep;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Whether the server of the DWD still offers what the forecasts need: {@code ./mvnw test -Pdwd}, needs the internet. */
@Tag("dwd")
class DwdOpenDataTest {

    private static final String MODELS = "https://opendata.dwd.de/weather/nwp/v1/m/";
    private static final Pattern RUN = Pattern.compile("href=\"([0-9]{4}-[^\"]+)/\"");

    private final IconGribReader reader = new IconGribReader();
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    @TempDir
    private Path directory;

    @ParameterizedTest
    @CsvSource({ "icon-d2,542040", "icon-eu,768608" })
    void testFieldsOfTheLatestCompleteRun(String model, int cells) throws Exception {
        String run = formerRun(model);
        IconGrid grid = new IconGrid(load(model, "CLAT", run, 0), load(model, "CLON", run, 0));
        assertEquals(cells, grid.size());

        IconField hsurf = load(model, "HSURF", run, 0);
        IconField temperature = load(model, "T_2M", run, 6);
        for (KnownPlace place : KnownPlace.values()) {
            place.assertTerrain(grid, hsurf);
            float kelvin = place.valueOf(grid, temperature);
            assertTrue(kelvin > 230 && kelvin < 320, () -> place + ": " + kelvin + " K");
        }
        assertEquals(hsurf.run(), temperature.run());
    }

    /** The run before the latest one, which may still be arriving. */
    private String formerRun(String model) throws Exception {
        Matcher runs = RUN.matcher(send(MODELS + model + "/p/T_2M/r/", HttpResponse.BodyHandlers.ofString()));
        String former = null;
        String latest = null;
        while (runs.find()) {
            former = latest;
            latest = runs.group(1);
        }
        assertTrue(former != null, "Less than two runs of " + model);
        return former;
    }

    private IconField load(String model, String parameter, String run, int hour) throws Exception {
        String url = MODELS + model + "/p/" + parameter + "/r/" + run + "/s/PT%03dH00M.grib2".formatted(hour);
        return reader.read(send(url, HttpResponse.BodyHandlers.ofFile(directory.resolve(model + "-" + parameter + ".grib2"))));
    }

    private <T> T send(String url, HttpResponse.BodyHandler<T> handler) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30)).build();
        HttpResponse<T> response = client.send(request, handler);
        assertEquals(200, response.statusCode(), url);
        return response.body();
    }
}
