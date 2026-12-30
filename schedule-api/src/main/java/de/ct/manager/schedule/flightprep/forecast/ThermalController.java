package de.ct.manager.schedule.flightprep.forecast;

import java.time.Duration;
import java.time.Instant;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.flightprep.forecast.ThermalDtos.ThermalPoint;
import de.ct.manager.schedule.flightprep.forecast.ThermalDtos.ThermalTimeline;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;

/** The thermal maps, made of the fields of the DWD by the own server. Places asked for are neither stored nor logged. */
@RestController
@RequestMapping("/flight-preparation/thermals")
@RequiresModule(ClubModule.FLIGHT_PREPARATION)
@PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_FLIGHT_PREPARATION_MANAGE')")
public class ThermalController {

    private final ThermalService thermals;

    public ThermalController(ThermalService thermals) {
        this.thermals = thermals;
    }

    /** The hours there are maps for, their runs and the legends. */
    @GetMapping
    public ThermalTimeline timeline() {
        return thermals.timeline();
    }

    /** {@code model} and {@code run} as the timeline names them for the hour, so a tile never changes. */
    @GetMapping("/tile")
    public ResponseEntity<byte[]> tile(@RequestParam ThermalLayer layer, @RequestParam WeatherModel model, @RequestParam Instant run, @RequestParam Instant at, @RequestParam int z,
            @RequestParam int x, @RequestParam int y) {
        if (z < 0 || z > ThermalTiles.MAX_ZOOM || x < 0 || y < 0 || x >= 1 << z || y >= 1 << z) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No such tile");
        }
        byte[] tile = thermals.tile(layer, model, run, at, z, x, y).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate()).body(tile);
    }

    @GetMapping("/point")
    public ThermalPoint point(@RequestParam double lon, @RequestParam double lat) {
        ForecastController.requirePlace(lon, lat);
        return thermals.point(lon, lat);
    }
}
