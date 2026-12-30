package de.ct.manager.schedule.flightprep.planning;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Routes and the values of the form "Kursberechnung". Everything it calculates is calculated in the browser and not stored. */
public final class RouteDtos {

    static final int NAME_LENGTH = 100;
    static final int MAX_POINTS = 100;
    private static final int MAX_DEVIATIONS = 36;
    private static final int TEXT_LENGTH = 2000;

    private RouteDtos() {
    }

    /** A place of the route; without a position (calculated without map) the course and distance of its legs are entered. */
    public record Waypoint(@NotNull @Size(max = NAME_LENGTH) String name, @DecimalMin("-180") @DecimalMax("180") Double lon, @DecimalMin("-85") @DecimalMax("85") Double lat,
            @Min(-500) @Max(9000) Integer elevation) {

        @JsonIgnore
        @AssertTrue(message = "a position has longitude and latitude")
        public boolean isPositionComplete() {
            return (lon == null) == (lat == null);
        }
    }

    /**
     * What is entered for a leg, {@code null} = nothing. Altitude in metres above sea level, wind from in degrees and in knots,
     * {@code tas} in km/h, {@code climb} in m/s, {@code qnh} in hPa. {@code course}, {@code distance} (km), {@code variation}
     * and {@code deviation} only when they replace the calculated ones.
     */
    public record Leg(@Min(0) @Max(15000) Integer altitude, @DecimalMin("0") @DecimalMax("360") Double windFrom, @DecimalMin("0") @DecimalMax("300") Double windSpeed,
            @DecimalMin("0") @DecimalMax("360") Double course, @DecimalMin("0") @DecimalMax("5000") Double distance, @DecimalMin("-180") @DecimalMax("180") Double variation,
            @DecimalMin("-180") @DecimalMax("180") Double deviation, @DecimalMin("0") @DecimalMax("600") Double tas, @DecimalMin("0") @DecimalMax("30") Double climb,
            @Min(800) @Max(1100) Integer qnh, @Size(max = 500) String notes) {
    }

    /** The error of the compass on a magnetic heading, east positive. */
    public record Deviation(@NotNull @Min(0) @Max(360) Integer heading, @NotNull @DecimalMin("-90") @DecimalMax("90") Double deviation) {
    }

    /** The head of the form. A copy: changing the aircraft of the club does not change routes planned before. {@code waterBallast}: litres the values hold for, {@code null} without. */
    public record RouteAircraft(@Size(max = 100) String type, @Size(max = 20) String registration, @DecimalMin("0") @DecimalMax("99.9") Double glideRatio, @Min(0) @Max(600) Integer glideSpeed,
            @DecimalMin("0") @DecimalMax("20") Double minSink, @Min(0) @Max(600) Integer minSinkSpeed, @DecimalMin("0") @DecimalMax("30") Double climb, @Min(0) @Max(600) Integer climbSpeed,
            @Min(0) @Max(600) Integer cruiseSpeed, @Min(1) @Max(1000) Integer waterBallast, @NotNull @Size(max = MAX_DEVIATIONS) List<@NotNull @Valid Deviation> deviations) {
    }

    /** {@code legs}: one less than waypoints. */
    public record RouteContent(@NotNull @Size(min = 2, max = MAX_POINTS) List<@NotNull @Valid Waypoint> points, @NotNull List<@NotNull @Valid Leg> legs, @NotNull @Valid RouteAircraft aircraft,
            @Size(max = TEXT_LENGTH) String weather, @Size(max = TEXT_LENGTH) String remarks) {

        @JsonIgnore
        @AssertTrue(message = "one leg between two waypoints")
        public boolean isLegsComplete() {
            return points == null || legs == null || legs.size() == points.size() - 1;
        }
    }

    /** {@code version}: the loaded one, {@code null} for a new route. */
    public record RouteRequest(@NotBlank @Size(max = NAME_LENGTH) String name, boolean shared, Integer version, @NotNull @Valid RouteContent content) {
    }

    /** {@code owner}: the name of the member, {@code null} for the own ones or without a known name. {@code deletable}: own or, for administrators, shared. */
    public record RouteSummary(String id, String name, boolean shared, boolean mine, boolean deletable, String owner, Instant updatedAt, List<String> points) {
    }

    public record RouteDetail(RouteSummary route, Integer version, RouteContent content) {
    }

    /** What can be known about every aircraft. */
    public interface AircraftValues {
        BigDecimal glideRatio();

        Integer glideSpeed();

        BigDecimal minSink();

        Integer minSinkSpeed();

        BigDecimal climb();

        Integer climbSpeed();

        Integer cruiseSpeed();

        List<Deviation> deviations();

        Ballast ballast();

        Integer version();
    }

    /** The values with so many litres of water; what is {@code null} is the same as without. */
    public record Ballast(@NotNull @Min(1) @Max(1000) Integer litres, @DecimalMin("0") @Digits(integer = 3, fraction = 1) BigDecimal glideRatio,
            @Min(0) @Max(600) Integer glideSpeed, @DecimalMin("0") @DecimalMax("20") @Digits(integer = 2, fraction = 2) BigDecimal minSink, @Min(0) @Max(600) Integer minSinkSpeed,
            @DecimalMin("0") @DecimalMax("30") @Digits(integer = 2, fraction = 1) BigDecimal climb, @Min(0) @Max(600) Integer climbSpeed, @Min(0) @Max(600) Integer cruiseSpeed) {
    }

    /** The values of an aircraft of the club. {@code version}: the loaded one, {@code null} while there are none. */
    public record ClubAircraftRequest(@DecimalMin("0") @Digits(integer = 3, fraction = 1) BigDecimal glideRatio,
            @Min(0) @Max(600) Integer glideSpeed, @DecimalMin("0") @DecimalMax("20") @Digits(integer = 2, fraction = 2) BigDecimal minSink, @Min(0) @Max(600) Integer minSinkSpeed,
            @DecimalMin("0") @DecimalMax("30") @Digits(integer = 2, fraction = 1) BigDecimal climb, @Min(0) @Max(600) Integer climbSpeed, @Min(0) @Max(600) Integer cruiseSpeed,
            @NotNull @Size(max = MAX_DEVIATIONS) List<@NotNull @Valid Deviation> deviations, @Valid Ballast ballast, Integer version) implements AircraftValues {
    }

    /** A further aircraft, with a name of its own. */
    public record AircraftRequest(@NotBlank @Size(max = 100) String type, @NotBlank @Size(max = 20) String registration, @DecimalMin("0") @Digits(integer = 3, fraction = 1) BigDecimal glideRatio,
            @Min(0) @Max(600) Integer glideSpeed, @DecimalMin("0") @DecimalMax("20") @Digits(integer = 2, fraction = 2) BigDecimal minSink, @Min(0) @Max(600) Integer minSinkSpeed,
            @DecimalMin("0") @DecimalMax("30") @Digits(integer = 2, fraction = 1) BigDecimal climb, @Min(0) @Max(600) Integer climbSpeed, @Min(0) @Max(600) Integer cruiseSpeed,
            @NotNull @Size(max = MAX_DEVIATIONS) List<@NotNull @Valid Deviation> deviations, @Valid Ballast ballast, Integer version) implements AircraftValues {
    }

    /** {@code aircraftId}: the aircraft of the club it is; {@code id} and {@code version} are {@code null} while nothing is known about that one. */
    public record AircraftResponse(String id, String aircraftId, Integer version, String type, String registration, BigDecimal glideRatio, Integer glideSpeed, BigDecimal minSink, Integer minSinkSpeed,
            BigDecimal climb, Integer climbSpeed, Integer cruiseSpeed, List<Deviation> deviations, Ballast ballast) {
    }
}
