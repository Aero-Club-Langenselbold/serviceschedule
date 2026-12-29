package de.ct.manager.schedule.flightprep.aviation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import de.ct.manager.schedule.flightprep.aviation.AviationData.Airfield;
import de.ct.manager.schedule.flightprep.aviation.AviationData.Airspace;
import de.ct.manager.schedule.flightprep.aviation.AviationData.ReportingPoint;
import de.ct.manager.schedule.flightprep.aviation.AviationData.Runway;
import de.ct.manager.schedule.flightprep.aviation.AviationData.Surface;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class OpenAipReaderUnitTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final String SQUARE = "[[[9,50],[9.123456789,50],[9.1,50.1],[9,50]]]";

    private final OpenAipReader reader = new OpenAipReader();

    private static JsonNode json(String text) {
        return MAPPER.readTree(text.replace('\'', '"'));
    }

    private static JsonNode airspace(int type, int icaoClass, String lower, String upper, String rings) {
        return json("{'_id':'a1','name':' Musterstadt ','type':%d,'icaoClass':%d,'lowerLimit':%s,'upperLimit':%s,'geometry':{'type':'Polygon','coordinates':%s},'byNotam':true,"
                .formatted(type, icaoClass, lower, upper, rings)
                + "'frequencies':[{'value':'111.000','name':'B'},{'value':'118.500','name':'Tower','primary':true}]}");
    }

    private static final String GROUND = "{'value':0,'unit':1,'referenceDatum':0}";
    private static final String FT = "{'value':2500,'unit':1,'referenceDatum':1}";
    private static final String FL = "{'value':100,'unit':6,'referenceDatum':2}";

    @Test
    void testReadsAnAirspace() {
        Airspace airspace = reader.airspace(airspace(4, 3, GROUND, FT, SQUARE), "DE").orElseThrow();

        assertThat(airspace.name()).isEqualTo("Musterstadt");
        assertThat(airspace.type()).isEqualTo("CTR");
        assertThat(airspace.airspaceClass()).isEqualTo("D");
        assertThat(airspace.group()).isEqualTo(AirspaceGroup.CONTROLLED);
        assertThat(airspace.lower()).isEqualTo(new VerticalLimit(0, VerticalLimit.Unit.FT, VerticalLimit.Datum.GND));
        assertThat(airspace.upper()).isEqualTo(new VerticalLimit(2500, VerticalLimit.Unit.FT, VerticalLimit.Datum.MSL));
        assertThat(airspace.byNotam()).isTrue();
        assertThat(airspace.frequency()).isEqualTo("118.500 Tower");
        assertThat(airspace.box()).isEqualTo(new AviationData.Box(9, 50, 9.12346, 50.1));
        assertThat(airspace.geometry()).isEqualTo("{\"type\":\"Polygon\",\"coordinates\":[[[9,50],[9.12346,50],[9.1,50.1],[9,50]]]}");
    }

    @Test
    void testLeavesOutWhatCannotBeDrawnOrIsFarAway() {
        assertThat(reader.airspace(airspace(4, 3, GROUND, "{'value':1,'unit':9,'referenceDatum':1}", SQUARE), "DE")).as("unknown unit").isEmpty();
        assertThat(reader.airspace(airspace(4, 3, GROUND, FT, "[[[9,50],[9.1,50],[9.1,50.1],[9,51]]]"), "DE")).as("open ring").isEmpty();
        assertThat(reader.airspace(airspace(4, 3, GROUND, FT, "[[[9,50],['x',50],[9.1,50.1],[9,50]]]"), "DE")).as("no number").isEmpty();
        assertThat(reader.airspace(airspace(4, 3, GROUND, FT, "[]"), "DE")).isEmpty();
        assertThat(reader.airspace(airspace(4, 3, GROUND, FT, "[[[-60,4],[-59,4],[-59,5],[-60,4]]]"), "FR")).as("French Guiana").isEmpty();
        assertThat(reader.airspace(json("{}"), "DE")).isEmpty();
    }

    /** Numbers of the openAIP documentation: type and ICAO class. */
    @ParameterizedTest
    @CsvSource({ "4,3,CONTROLLED", "4,8,CONTROLLED", "7,2,CONTROLLED", "26,4,CLASS_E", "0,4,CLASS_E", "1,8,RESTRICTED", "2,8,RESTRICTED", "3,8,RESTRICTED", "8,3,RESTRICTED", "5,8,ZONE", "6,6,ZONE",
            "21,8,GLIDING", "28,8,GLIDING", "10,6,INFORMATION", "33,8,INFORMATION", "0,8,OTHER", "99,99,OTHER", "7,8,CONTROLLED" })
    void testGroups(int type, int icaoClass, AirspaceGroup group) {
        assertThat(reader.airspace(airspace(type, icaoClass, GROUND, FL, SQUARE), "DE").orElseThrow().group()).isEqualTo(group);
    }

    @Test
    void testHeights() {
        assertThat(OpenAipReader.limit(json(FL)).metres()).isEqualTo(3048);
        assertThat(OpenAipReader.limit(json(FT)).metres()).isEqualTo(762);
        assertThat(OpenAipReader.limit(json("{'value':300,'unit':0,'referenceDatum':0}")).metres()).isEqualTo(300);
    }

    @Test
    void testReadsAnAirfieldWithBothDirectionsOfARunwayAsOne() {
        JsonNode item = json("{'_id':'f1','name':'Musterfeld','icaoCode':'EDXX','type':1,'geometry':{'type':'Point','coordinates':[9.1,50.1]},'elevation':{'value':119.6,'unit':0},'ppr':true,"
                + "'winchOnly':true,'runways':["
                + "{'designator':'08L','operations':0,'dimension':{'length':{'value':600}},'surface':{'mainComposite':0}},"
                + "{'designator':'25','mainRunway':true,'operations':0,'dimension':{'length':{'value':950}},'surface':{'mainComposite':2}},"
                + "{'designator':'07','operations':0,'dimension':{'length':{'value':950}},'surface':{'mainComposite':2}},"
                + "{'designator':'26R','operations':0},{'designator':'18','operations':2},{'designator':'01','operations':0}]}");

        Airfield airfield = reader.airfield(item, "DE").orElseThrow();

        assertThat(airfield.type()).isEqualTo("GLIDER_SITE");
        assertThat(airfield.elevationMetres()).isEqualTo(120);
        assertThat(airfield.ppr()).isTrue();
        assertThat(airfield.winchOnly()).isTrue();
        assertThat(airfield.runways()).containsExactly(new Runway("07/25", 950, Surface.GRASS), new Runway("08L/26R", 600, Surface.PAVED), new Runway("01", null, Surface.UNKNOWN));
    }

    @Test
    void testReadsAReportingPointWithTheNamesOfItsAirfields() {
        JsonNode item = json("{'_id':'p1','name':'WHISKEY','compulsory':true,'airports':['f1','unknown'],'geometry':{'type':'Point','coordinates':[9.1,50.1]}}");

        ReportingPoint point = reader.reportingPoint(item, "DE", Map.of("f1", "Musterfeld")).orElseThrow();

        assertThat(point).isEqualTo(new ReportingPoint("p1", "WHISKEY", "DE", 9.1, 50.1, true, "Musterfeld"));
        assertThat(reader.reportingPoint(json("{'_id':'p1','geometry':{'coordinates':[60,50]}}"), "DE", Map.of())).isEmpty();
    }
}
