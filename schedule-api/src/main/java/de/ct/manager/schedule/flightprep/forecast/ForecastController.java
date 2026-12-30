package de.ct.manager.schedule.flightprep.forecast;

import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.flightprep.aviation.AirportWeather;
import de.ct.manager.schedule.flightprep.aviation.AirportWeather.NearbyReports;
import de.ct.manager.schedule.flightprep.aviation.AviationData.Box;
import de.ct.manager.schedule.flightprep.forecast.ForecastDtos.PointForecast;
import de.ct.manager.schedule.flightprep.forecast.ForecastDtos.RouteWind;
import de.ct.manager.schedule.flightprep.forecast.ForecastDtos.RouteWindRequest;
import de.ct.manager.schedule.flightprep.forecast.ForecastDtos.Timeline;
import de.ct.manager.schedule.flightprep.forecast.ForecastDtos.WindMap;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;
import jakarta.validation.Valid;

/**
 * The weather of the flight preparation. Places and routes asked for are neither stored nor logged. A source that is
 * switched off or fails is no error of the request: the answer names the {@code problem}.
 */
@RestController
@RequestMapping("/flight-preparation")
@RequiresModule(ClubModule.FLIGHT_PREPARATION)
@PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_FLIGHT_PREPARATION_MANAGE')")
public class ForecastController {

    private final ForecastService forecast;
    private final AirportWeather airportWeather;

    public ForecastController(ForecastService forecast, AirportWeather airportWeather) {
        this.forecast = forecast;
        this.airportWeather = airportWeather;
    }

    /** The hours there is a forecast for, and the runs of the models. */
    @GetMapping("/forecast")
    public Timeline timeline(@RequestParam(defaultValue = "AUTO") ModelChoice model) {
        return forecast.timeline(model);
    }

    /** {@code bbox}: west,south,east,north in degrees. */
    @GetMapping("/forecast/wind")
    public WindMap wind(@RequestParam String bbox, @RequestParam Instant at, @RequestParam(defaultValue = "AUTO") ModelChoice model) {
        return forecast.wind(Box.of(bbox).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "bbox: west,south,east,north")), at, model);
    }

    @GetMapping("/forecast/point")
    public PointForecast point(@RequestParam double lon, @RequestParam double lat, @RequestParam(defaultValue = "AUTO") ModelChoice model) {
        requirePlace(lon, lat);
        return forecast.point(lon, lat, model);
    }

    @PostMapping("/forecast/route")
    public RouteWind route(@Valid @RequestBody RouteWindRequest request) {
        return forecast.route(request);
    }

    /** METAR and TAF of the airports around a place. */
    @GetMapping("/airport-weather")
    public NearbyReports airportWeather(@RequestParam double lon, @RequestParam double lat) {
        requirePlace(lon, lat);
        return airportWeather.near(lon, lat);
    }

    private static void requirePlace(double lon, double lat) {
        // NaN is refused as well
        if (!(Math.abs(lon) <= 180 && Math.abs(lat) <= 85)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "lon, lat: degrees");
        }
    }
}
