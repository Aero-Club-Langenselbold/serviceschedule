package de.ct.manager.schedule.flightprep;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import de.ct.manager.schedule.flightprep.aviation.AviationImport;
import de.ct.manager.schedule.flightprep.settings.InterfaceError;
import de.ct.manager.schedule.flightprep.settings.InterfaceException;
import de.ct.manager.schedule.flightprep.settings.InterfaceKind;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings;
import de.ct.manager.schedule.flightprep.settings.OutboundHttp;
import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import tools.jackson.databind.JsonNode;

/** Settings, rights, import and the layers of the map; the interfaces themselves are mocked. */
class FlightPreparationIntegrationTest extends AbstractIntegrationTest {

    private static final String KEY = "openaip-secret-key";
    private static final String SETTINGS = "flight-preparation/settings";
    private static final String OPENAIP = SETTINGS + "/OPENAIP";
    private static final String RIGHT = "INSERT INTO tenant_membership_permission (membership_id, permission) VALUES ('1234', 'PERMISSION_FLIGHT_PREPARATION_MANAGE')";

    @MockitoBean
    private OutboundHttp http;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private AviationImport aviationImport;
    @Autowired
    private InterfaceSettings interfaces;

    @BeforeEach
    void switchOn() {
        jdbc.update("INSERT INTO tenant_module (tenant_id, module) VALUES (?, 'FLIGHT_PREPARATION')", TestTenant.ID);
    }

    @AfterEach
    void cleanUp() {
        waitForTheImport();
        jdbc.update("DELETE FROM tenant_module WHERE module = 'FLIGHT_PREPARATION'");
        jdbc.update("DELETE FROM tenant_membership_permission");
        jdbc.update("DELETE FROM user_notification");
        for (String table : new String[] { "interface", "airspace", "airfield", "reporting_point" }) {
            jdbc.update("DELETE FROM flight_prep_" + table);
        }
    }

    private ResponseEntity<String> call(HttpMethod method, String path, UserRole role, Object body) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(body, createHeadersWithToken(role)), String.class);
    }

    private int status(HttpMethod method, String path, UserRole role, Object body) {
        return call(method, path, role, body).getStatusCode().value();
    }

    private JsonNode get(String path) {
        ResponseEntity<String> response = call(HttpMethod.GET, path, UserRole.ROLE_USER, null);
        assertThat(response.getStatusCode().value()).as(response.getBody()).isEqualTo(200);
        return objectMapper.readTree(response.getBody());
    }

    private JsonNode setting(String kind) {
        String body = call(HttpMethod.GET, SETTINGS, UserRole.ROLE_ADMIN, null).getBody();
        assertThat(body).doesNotContain(KEY).doesNotContain("v2:");
        return objectMapper.readTree(body).path("interfaces").valueStream().filter(setting -> kind.equals(setting.path("kind").asString())).findFirst().orElseThrow();
    }

    private static Map<String, Object> request(String address, String key) {
        return Map.of("address", address, "enabled", true, "apiKey", key);
    }

    private void waitForTheImport() {
        Instant end = Instant.now().plusSeconds(20);
        while (aviationImport.isRunning() && Instant.now().isBefore(end)) {
            Thread.onSpinWait();
        }
        assertThat(aviationImport.isRunning()).isFalse();
    }

    // --- openAIP

    private static byte[] page(String items) {
        return ("{'totalPages':1,'items':[" + items + "]}").replace('\'', '"').getBytes(StandardCharsets.UTF_8);
    }

    private static String airspace(String id, int type, int icaoClass, int lowerFlightLevel, double west) {
        return ("{'_id':'%s','name':'Space %s','type':%d,'icaoClass':%d,'lowerLimit':{'value':%d,'unit':6,'referenceDatum':2},'upperLimit':{'value':100,'unit':6,'referenceDatum':2},"
                + "'geometry':{'type':'Polygon','coordinates':[[[%s,50],[%s,50],[%s,50.1],[%s,50]]]}}").formatted(id, id, type, icaoClass, lowerFlightLevel, west, west + 0.1, west + 0.1, west);
    }

    private void openAipAnswers() throws Exception {
        when(http.get(any(), any(), anyInt())).thenAnswer(call -> {
            String address = call.getArgument(0, URI.class).toString();
            if (!address.contains("country=DE")) {
                return page("");
            }
            return address.contains("/airspaces") ? page(airspace("low", 4, 3, 0, 9) + "," + airspace("high", 7, 2, 65, 9) + "," + airspace("far", 1, 8, 0, 12))
                    : address.contains("/airports")
                            ? page("{'_id':'field','name':'Musterfeld','icaoCode':'EDXX','type':1,'geometry':{'coordinates':[9.05,50.05]},'runways':[{'designator':'07'},{'designator':'25'}]}"
                                    + ",{'_id':'field2','name':'100%_Feld','type':2,'geometry':{'coordinates':[12,50.05]}}")
                            : page("{'_id':'point','name':'MUSTER WEST','compulsory':true,'airports':['field'],'geometry':{'coordinates':[9.01,50.05]}}");
        });
    }

    private void imported() throws Exception {
        openAipAnswers();
        assertThat(status(HttpMethod.PUT, OPENAIP, UserRole.ROLE_ADMIN, request("", KEY))).isEqualTo(200);
        waitForTheImport();
    }

    private static java.util.List<String> ids(JsonNode collection) {
        assertThat(collection.path("type").asString()).isEqualTo("FeatureCollection");
        return collection.path("features").valueStream().map(feature -> feature.path("properties").path("id").asString()).toList();
    }

    @Test
    void testSavingTheKeyLoadsTheDataAndTheMapShowsIt() throws Exception {
        imported();

        JsonNode setting = setting("OPENAIP");
        assertThat(setting.path("keySet").asBoolean()).isTrue();
        assertThat(setting.path("dataLoadedAt").isNull()).isFalse();
        assertThat(setting.path("lastError").isNull()).isTrue();
        assertThat(jdbc.queryForObject("SELECT api_key FROM flight_prep_interface", String.class)).startsWith("v2:").doesNotContain(KEY);

        JsonNode aviation = get("flight-preparation/map").path("aviation");
        assertThat(aviation.path("loadedAt").asString()).isEqualTo(setting.path("dataLoadedAt").asString());
        assertThat(aviation.path("outdated").asBoolean()).isFalse();

        assertThat(ids(get("flight-preparation/airspaces"))).containsExactlyInAnyOrder("low", "high", "far");
        assertThat(ids(get("flight-preparation/airspaces?bbox=8.9,49.9,9.2,50.2"))).containsExactlyInAnyOrder("low", "high");
        assertThat(ids(get("flight-preparation/airspaces?below=1500"))).containsExactlyInAnyOrder("low", "far");
        assertThat(ids(get("flight-preparation/airspaces?groups=RESTRICTED"))).containsExactly("far");
        JsonNode low = get("flight-preparation/airspaces?groups=CONTROLLED&below=0").path("features").path(0);
        assertThat(low.path("geometry").path("type").asString()).isEqualTo("Polygon");
        assertThat(low.path("properties").path("airspaceClass").asString()).isEqualTo("D");
        assertThat(low.path("properties").path("upper").toString()).isEqualTo("{\"value\":100,\"unit\":\"FL\",\"datum\":\"STD\"}");

        JsonNode airfields = get("flight-preparation/airfields?bbox=9,50,9.1,50.1");
        assertThat(ids(airfields)).containsExactly("field");
        assertThat(airfields.path("features").path(0).path("properties").path("runways").path(0).path("designators").asString()).isEqualTo("07/25");
        assertThat(get("flight-preparation/reporting-points").path("features").path(0).path("properties").path("airfields").asString()).isEqualTo("Musterfeld");
    }

    @Test
    void testSearch() throws Exception {
        imported();
        assertThat(get("flight-preparation/search?query=muster").valueStream().map(place -> place.path("name").asString())).containsExactly("Musterfeld", "MUSTER WEST");
        assertThat(get("flight-preparation/search?query=edxx")).hasSize(1);
        assertThat(get("flight-preparation/search?query=%_")).as("no wildcards").hasSize(1);
        assertThat(get("flight-preparation/search?query=m")).isEmpty();
        assertThat(get("flight-preparation/search")).isEmpty();
    }

    @Test
    void testAFailedImportKeepsTheData() throws Exception {
        imported();
        org.mockito.Mockito.reset(http);
        when(http.get(any(), any(), anyInt())).thenThrow(new InterfaceException(InterfaceError.REFUSED));

        assertThat(status(HttpMethod.POST, SETTINGS + "/aviation-data", UserRole.ROLE_ADMIN, null)).isEqualTo(202);
        waitForTheImport();

        assertThat(setting("OPENAIP").path("lastError").asString()).isEqualTo("REFUSED");
        assertThat(ids(get("flight-preparation/airspaces"))).hasSize(3);
    }

    private List<String> notified() {
        return jdbc.queryForList("SELECT u.username FROM user_notification n JOIN auth_user u ON u.id = n.user_id WHERE n.type = 'FLIGHT_DATA_MISSING' ORDER BY 1", String.class);
    }

    @Test
    void testALastingFailureIsReportedOnce() {
        jdbc.update(RIGHT);
        interfaces.failed(InterfaceKind.DWD, InterfaceError.UNREACHABLE);
        interfaces.failed(InterfaceKind.DWD, InterfaceError.STORAGE);
        assertThat(notified()).as("may be over in a moment").isEmpty();
        assertThat(setting("DWD").path("failingSince").isNull()).isFalse();

        jdbc.update("UPDATE flight_prep_interface SET failing_since = ?", Timestamp.from(Instant.now().minus(Duration.ofHours(21))));
        interfaces.failed(InterfaceKind.DWD, InterfaceError.UNREACHABLE);
        interfaces.failed(InterfaceKind.DWD, InterfaceError.UNREACHABLE);
        assertThat(notified()).containsExactly("admin@test.de", "test@test.com");
        JsonNode notification = get("notifications").path("items").path(0);
        assertThat(notification.path("type").asString()).isEqualTo("FLIGHT_DATA_MISSING");

        // another one that works says nothing about this one
        interfaces.succeeded(InterfaceKind.OPEN_METEO, false);
        assertThat(notified()).hasSize(2);
        interfaces.succeeded(InterfaceKind.DWD, false);
        assertThat(notified()).as("no news any more").isEmpty();
        assertThat(setting("DWD").path("failingSince").isNull()).isTrue();
    }

    @Test
    void testAFailureOfASourceSwitchedOffIsNoNewsAnyMore() {
        interfaces.failed(InterfaceKind.AVIATION_WEATHER, InterfaceError.REFUSED);
        jdbc.update("UPDATE flight_prep_interface SET failing_since = ?", Timestamp.from(Instant.now().minus(Duration.ofHours(21))));
        interfaces.failed(InterfaceKind.AVIATION_WEATHER, InterfaceError.REFUSED);
        assertThat(notified()).containsExactly("admin@test.de");
        assertThat(status(HttpMethod.PUT, SETTINGS + "/AVIATION_WEATHER", UserRole.ROLE_ADMIN, Map.of("enabled", false))).isEqualTo(200);
        assertThat(notified()).isEmpty();
    }

    @Test
    void testOldDataIsMarked() throws Exception {
        imported();
        jdbc.update("UPDATE flight_prep_interface SET data_loaded_at = ?", Timestamp.from(Instant.now().minus(Duration.ofDays(8))));
        assertThat(get("flight-preparation/map").path("aviation").path("outdated").asBoolean()).isTrue();
    }

    @Test
    void testTheNightlyImportAsksNothingWithoutModuleOrKey() throws Exception {
        aviationImport.loadAll();
        assertThat(status(HttpMethod.POST, SETTINGS + "/aviation-data", UserRole.ROLE_ADMIN, null)).as("without key").isEqualTo(409);
        verify(http, never()).get(any(), any(), anyInt());

        imported();
        jdbc.update("DELETE FROM tenant_module WHERE module = 'FLIGHT_PREPARATION'");
        org.mockito.Mockito.reset(http);
        aviationImport.loadAll();
        verify(http, never()).get(any(), any(), anyInt());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM flight_prep_airspace", Integer.class)).as("switching off deletes nothing").isEqualTo(3);
        assertThat(status(HttpMethod.GET, "flight-preparation/map", UserRole.ROLE_ADMIN, null)).isEqualTo(404);
        assertThat(status(HttpMethod.GET, SETTINGS, UserRole.ROLE_ADMIN, null)).isEqualTo(404);
    }

    @Test
    void testTheNightlyImportLoads() throws Exception {
        imported();
        jdbc.update("DELETE FROM flight_prep_airspace");
        aviationImport.loadAll();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM flight_prep_airspace", Integer.class)).isEqualTo(3);
    }

    @Test
    void testSwitchedOffShowsNothingAndKeepsTheData() throws Exception {
        imported();
        assertThat(status(HttpMethod.PUT, OPENAIP, UserRole.ROLE_ADMIN, Map.of("enabled", false))).isEqualTo(200);
        assertThat(get("flight-preparation/map").path("aviation").path("enabled").asBoolean()).isFalse();
        assertThat(ids(get("flight-preparation/airspaces"))).isEmpty();
        assertThat(get("flight-preparation/search?query=muster")).isEmpty();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM flight_prep_airspace", Integer.class)).isEqualTo(3);
    }

    @Test
    void testInvalidParameters() {
        for (String query : new String[] { "bbox=1,2,3", "bbox=a,b,c,d", "bbox=9,50,8,51", "bbox=NaN,1,2,3", "groups=NONE", "below=x" }) {
            assertThat(status(HttpMethod.GET, "flight-preparation/airspaces?" + query, UserRole.ROLE_USER, null)).as(query).isEqualTo(400);
        }
    }

    // --- settings

    @Test
    void testOnlyTheRightOpensTheSettings() {
        assertThat(status(HttpMethod.GET, "flight-preparation/map", null, null)).isEqualTo(401);
        assertThat(status(HttpMethod.GET, "flight-preparation/map", UserRole.ROLE_USER, null)).isEqualTo(200);
        assertThat(status(HttpMethod.GET, SETTINGS, UserRole.ROLE_USER, null)).isEqualTo(403);
        assertThat(status(HttpMethod.PUT, OPENAIP, UserRole.ROLE_USER, request("", KEY))).isEqualTo(403);
        assertThat(status(HttpMethod.DELETE, OPENAIP, UserRole.ROLE_USER, null)).isEqualTo(403);
        assertThat(status(HttpMethod.DELETE, OPENAIP + "/key", UserRole.ROLE_USER, null)).isEqualTo(403);
        assertThat(status(HttpMethod.POST, OPENAIP + "/check", UserRole.ROLE_USER, null)).isEqualTo(403);
        assertThat(status(HttpMethod.POST, SETTINGS + "/aviation-data", UserRole.ROLE_USER, null)).isEqualTo(403);

        jdbc.update(RIGHT);
        assertThat(status(HttpMethod.GET, SETTINGS, UserRole.ROLE_USER, null)).isEqualTo(200);
        assertThat(status(HttpMethod.PUT, SETTINGS + "/BASE_MAP", UserRole.ROLE_USER, Map.of("enabled", false))).isEqualTo(200);
        assertThat(get("flight-preparation/map").path("baseMap").isNull()).isTrue();
    }

    @Test
    void testDefaultsAndOwnAddresses() {
        JsonNode map = get("flight-preparation/map");
        assertThat(map.path("baseMap").asString()).isEqualTo("https://tiles.openfreemap.org/styles/liberty");
        assertThat(map.path("terrain").asString()).startsWith("https://tiles.mapterhorn.com/");
        assertThat(map.path("aviation").path("loadedAt").isNull()).isTrue();

        assertThat(status(HttpMethod.PUT, SETTINGS + "/BASE_MAP", UserRole.ROLE_ADMIN, Map.of("address", "https://maps.example.com/style.json?v=1", "enabled", true))).isEqualTo(200);
        assertThat(get("flight-preparation/map").path("baseMap").asString()).isEqualTo("https://maps.example.com/style.json?v=1");
        assertThat(status(HttpMethod.DELETE, SETTINGS + "/BASE_MAP", UserRole.ROLE_ADMIN, null)).isEqualTo(200);
        assertThat(get("flight-preparation/map").path("baseMap").asString()).isEqualTo("https://tiles.openfreemap.org/styles/liberty");
    }

    @Test
    void testRefusesAddressesAndKeysThatAreNotAllowed() {
        for (String address : new String[] { "http://example.com/", "https://localhost/", "https://127.0.0.1/", "https://[::1]/", "https://2130706433/", "https://user:pw@example.com/",
                "https://example.com/?key=1", "https://example.com/#a", "ftp://example.com/", "example.com", "https://intranet/", "https://example.com/a b" }) {
            assertThat(status(HttpMethod.PUT, OPENAIP, UserRole.ROLE_ADMIN, request(address, KEY))).as(address).isEqualTo(400);
        }
        assertThat(status(HttpMethod.PUT, SETTINGS + "/DWD", UserRole.ROLE_ADMIN, request("", KEY))).as("needs no key").isEqualTo(400);
        assertThat(status(HttpMethod.PUT, OPENAIP, UserRole.ROLE_ADMIN, request("", "a\r\nb"))).isEqualTo(400);
        assertThat(status(HttpMethod.PUT, SETTINGS + "/NONE", UserRole.ROLE_ADMIN, request("", ""))).isEqualTo(400);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM flight_prep_interface", Integer.class)).isZero();
    }

    /** Otherwise the key could be sent to a server of somebody else, without anybody reading it. */
    @Test
    void testAStoredKeyNeverGoesToAnotherAddress() throws Exception {
        imported();
        assertThat(status(HttpMethod.PUT, OPENAIP, UserRole.ROLE_ADMIN, request("https://other.example.com/", ""))).isEqualTo(428);
        assertThat(setting("OPENAIP").path("address").asString()).isEqualTo("https://api.core.openaip.net/api/");

        assertThat(status(HttpMethod.PUT, OPENAIP, UserRole.ROLE_ADMIN, request("https://other.example.com", KEY))).isEqualTo(200);
        waitForTheImport();
        assertThat(setting("OPENAIP").path("address").asString()).isEqualTo("https://other.example.com/");
        assertThat(status(HttpMethod.DELETE, OPENAIP, UserRole.ROLE_ADMIN, null)).isEqualTo(200);
        assertThat(setting("OPENAIP").path("keySet").asBoolean()).as("belonged to the other address").isFalse();
        assertThat(setting("OPENAIP").path("address").asString()).isEqualTo("https://api.core.openaip.net/api/");
    }

    @Test
    void testRemovingTheKey() throws Exception {
        imported();
        assertThat(status(HttpMethod.DELETE, OPENAIP + "/key", UserRole.ROLE_ADMIN, null)).isEqualTo(200);
        assertThat(setting("OPENAIP").path("keySet").asBoolean()).isFalse();
        assertThat(interfaces.connection(InterfaceKind.OPENAIP)).isEmpty();
        assertThat(ids(get("flight-preparation/airspaces"))).as("the data stays, with its date").hasSize(3);
    }

    @Test
    void testChecksAConnection() throws Exception {
        assertThat(status(HttpMethod.POST, OPENAIP + "/check", UserRole.ROLE_ADMIN, null)).as("without key").isEqualTo(409);
        assertThat(status(HttpMethod.POST, SETTINGS + "/BASE_MAP/check", UserRole.ROLE_ADMIN, null)).as("the browser loads it").isEqualTo(400);

        when(http.get(any(), any(), anyInt())).thenReturn("<a href=\"icon-d2/\">icon-d2/</a>".getBytes());
        assertThat(call(HttpMethod.POST, SETTINGS + "/DWD/check", UserRole.ROLE_ADMIN, null).getBody()).isEqualTo("{\"error\":null}");
        assertThat(setting("DWD").path("lastSuccessAt").isNull()).isFalse();
        assertThat(call(HttpMethod.POST, SETTINGS + "/OPEN_METEO/check", UserRole.ROLE_ADMIN, null).getBody()).isEqualTo("{\"error\":\"INVALID\"}");
        assertThat(setting("OPEN_METEO").path("lastError").asString()).isEqualTo("INVALID");
    }
}
