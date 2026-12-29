package de.ct.manager.schedule.flightprep.aviation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import de.ct.manager.schedule.flightprep.aviation.AviationData.Box;
import de.ct.manager.schedule.flightprep.aviation.AviationDtos.AirspaceProperties;
import de.ct.manager.schedule.flightprep.aviation.AviationDtos.Feature;
import de.ct.manager.schedule.flightprep.aviation.AviationDtos.FeatureCollection;
import de.ct.manager.schedule.flightprep.aviation.RouteAirspaces.AirspaceCheck;
import de.ct.manager.schedule.flightprep.aviation.RouteAirspaces.CheckRequest;
import de.ct.manager.schedule.flightprep.aviation.RouteAirspaces.CheckedLeg;
import de.ct.manager.schedule.flightprep.aviation.RouteAirspaces.Crossing;
import de.ct.manager.schedule.flightprep.aviation.RouteAirspaces.Position;
import de.ct.manager.schedule.flightprep.aviation.RouteAirspaces.Relation;
import de.ct.manager.schedule.flightprep.aviation.VerticalLimit.Datum;
import de.ct.manager.schedule.flightprep.aviation.VerticalLimit.Unit;
import de.ct.manager.schedule.flightprep.settings.FlightPrepInterface;

class RouteAirspacesUnitTest {

    private static final VerticalLimit GROUND = new VerticalLimit(0, Unit.FT, Datum.GND);
    private static final VerticalLimit FL65 = new VerticalLimit(65, Unit.FL, Datum.STD);
    private static final VerticalLimit FL100 = new VerticalLimit(100, Unit.FL, Datum.STD);
    private static final VerticalLimit FT2500 = new VerticalLimit(2500, Unit.FT, Datum.MSL);

    private final AviationStore store = mock(AviationStore.class);
    private final RouteAirspaces airspaces = new RouteAirspaces(store);

    private static Feature<AirspaceProperties> airspace(String id, String rings) {
        return new Feature<>(id, "{\"type\":\"Polygon\",\"coordinates\":[" + rings + "]}",
                new AirspaceProperties(id, id, "DE", "CTR", "D", AirspaceGroup.CONTROLLED, GROUND, FT2500, false, false, false, null));
    }

    private static Feature<AirspaceProperties> box(String id, double west, double south, double east, double north) {
        return airspace(id, ring(west, south, east, north));
    }

    private static String ring(double west, double south, double east, double north) {
        return "[[%s,%s],[%s,%s],[%s,%s],[%s,%s],[%s,%s]]".formatted(west, south, east, south, east, north, west, north, west, south);
    }

    private List<Crossing> along(Position from, Position to, Integer altitude, List<Feature<AirspaceProperties>> features) {
        when(store.airspaces(any(), any(), isNull())).thenReturn(new FeatureCollection<>(features, false));
        FlightPrepInterface openAip = mock(FlightPrepInterface.class);
        when(openAip.isEnabled()).thenReturn(true);
        when(openAip.getDataLoadedAt()).thenReturn(Instant.EPOCH);
        AirspaceCheck check = airspaces.check(new CheckRequest(List.of(new CheckedLeg(from, to, altitude))), openAip);
        assertThat(check.available()).isTrue();
        assertThat(check.loadedAt()).isEqualTo(Instant.EPOCH);
        return check.legs().getFirst().crossings();
    }

    @Test
    void testWhereALegCrosses() {
        // one degree to the north: the box lies between a fifth and two fifths
        List<Crossing> found = along(new Position(9, 50), new Position(9, 51), 500, List.of(box("second", 8.9, 50.6, 9.1, 50.7), box("first", 8.9, 50.2, 9.1, 50.4)));

        assertThat(found).extracting(crossing -> crossing.airspace().id()).containsExactly("first", "second");
        Crossing first = found.getFirst();
        assertThat(first.relation()).isEqualTo(Relation.INSIDE);
        assertThat(first.distanceKm()).isZero();
        assertThat(first.sections()).hasSize(1);
        assertThat(first.sections().getFirst().from()).isEqualTo(0.2, within(1e-6));
        assertThat(first.sections().getFirst().to()).isEqualTo(0.4, within(1e-6));
    }

    @Test
    void testALegThatLeavesAndEntersAgainAndAHole() {
        // a U around the leg, and a ring with a hole in the middle of it
        Feature<AirspaceProperties> ringed = airspace("ring", ring(8.9, 50, 9.1, 51) + "," + ring(8.95, 50.3, 9.05, 50.7));
        Crossing crossing = along(new Position(9, 50), new Position(9, 51), null, List.of(ringed)).getFirst();
        assertThat(crossing.relation()).isEqualTo(Relation.UNKNOWN);
        assertThat(crossing.sections()).hasSize(2);
        assertThat(crossing.sections().getFirst().from()).isZero();
        assertThat(crossing.sections().getFirst().to()).isEqualTo(0.3, within(1e-6));
        assertThat(crossing.sections().get(1).from()).isEqualTo(0.7, within(1e-6));
        assertThat(crossing.sections().get(1).to()).isEqualTo(1, within(1e-9));
    }

    @Test
    void testCloseBesideCountsAsNear() {
        // 0.02° are 1.4 km at this latitude, 0.05° are 3.6 km
        List<Crossing> found = along(new Position(9, 50), new Position(9, 51), 500, List.of(box("beside", 9.02, 50.2, 9.1, 50.4), box("far", 9.05, 50.2, 9.1, 50.4)));
        assertThat(found).hasSize(1);
        assertThat(found.getFirst().airspace().id()).isEqualTo("beside");
        assertThat(found.getFirst().relation()).isEqualTo(Relation.NEAR);
        assertThat(found.getFirst().sections()).isEmpty();
        assertThat(found.getFirst().distanceKm()).isEqualTo(1.42, within(0.05));
    }

    /** From west to east the shortest way leads north of the parallel, 400 km by about 3.7 km. */
    @Test
    void testALongLegFollowsTheGreatCircle() {
        List<double[]> path = RouteAirspaces.path(new Position(6, 50), new Position(11.6, 50));
        assertThat(path).hasSizeGreaterThan(40);
        assertThat(path.get(path.size() / 2)[1]).isEqualTo(50.034, within(0.002));

        List<Crossing> found = along(new Position(6, 50), new Position(11.6, 50), 500, List.of(box("north", 8.7, 50.03, 8.9, 50.1)));
        assertThat(found.getFirst().sections()).hasSize(1);
    }

    @Test
    void testABrokenOutlineAndALegWithoutLength() {
        // a bow tie
        Feature<AirspaceProperties> broken = airspace("bow", "[[8.9,50.2],[9.1,50.4],[9.1,50.2],[8.9,50.4],[8.9,50.2]]");
        assertThat(along(new Position(9.05, 50), new Position(9.05, 51), 500, List.of(broken))).hasSize(1);

        List<Crossing> here = along(new Position(9, 50), new Position(9, 50), 500, List.of(box("here", 8.9, 49.9, 9.1, 50.1)));
        assertThat(here.getFirst().relation()).isEqualTo(Relation.INSIDE);
        assertThat(here.getFirst().sections()).hasSize(1);
    }

    @Test
    void testAsksForTheSurroundingsOfTheLeg() {
        along(new Position(9, 50), new Position(10, 51), 500, List.of());
        ArgumentCaptor<Box> box = ArgumentCaptor.captor();
        verify(store).airspaces(box.capture(), eq(List.of()), isNull());
        assertThat(box.getValue().west()).isLessThan(8.96);
        assertThat(box.getValue().south()).isLessThan(49.98);
        assertThat(box.getValue().east()).isGreaterThan(10.04);
        assertThat(box.getValue().north()).isGreaterThan(51.02);
    }

    @Test
    void testTheAltitude() {
        // FL 65 = 1981 m
        assertThat(Stream.of(1600, 1700, 1981, 3000, 3300, 3400).map(altitude -> RouteAirspaces.relation(altitude, FL65, FL100)))
                .containsExactly(Relation.BELOW, Relation.NEAR, Relation.INSIDE, Relation.INSIDE, Relation.NEAR, Relation.ABOVE);
        assertThat(RouteAirspaces.relation(null, FL65, FL100)).isEqualTo(Relation.UNKNOWN);
        assertThat(RouteAirspaces.relation(0, GROUND, FT2500)).isEqualTo(Relation.INSIDE);
    }

    /** 2000 ft above ground may lie at 1500 m above sea level, so 1000 m is not safely above it. */
    @Test
    void testLimitsAboveGroundAreNeverTakenForPassed() {
        VerticalLimit aboveGround = new VerticalLimit(2000, Unit.FT, Datum.GND);
        assertThat(RouteAirspaces.relation(1000, GROUND, aboveGround)).isEqualTo(Relation.NEAR);
        assertThat(RouteAirspaces.relation(4500, GROUND, aboveGround)).isEqualTo(Relation.NEAR);
        assertThat(RouteAirspaces.relation(6000, GROUND, aboveGround)).isEqualTo(Relation.ABOVE);
    }

    @Test
    void testNothingIsCheckedWithoutData() {
        FlightPrepInterface openAip = mock(FlightPrepInterface.class);
        CheckRequest request = new CheckRequest(List.of(new CheckedLeg(new Position(9, 50), new Position(9, 51), 500)));
        assertThat(airspaces.check(request, openAip).available()).isFalse();
        when(openAip.isEnabled()).thenReturn(true);
        assertThat(airspaces.check(request, openAip).available()).isFalse();
    }
}
