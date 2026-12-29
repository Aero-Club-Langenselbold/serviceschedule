package de.ct.manager.schedule.flightprep.settings;

/**
 * What the flight preparation gets its maps and data from (check constraint of {@code flight_prep_interface}). The address
 * can be set per club, the format cannot: another address has to answer like the default one (a mirror, an own server).
 */
public enum InterfaceKind {
    /** Model fields for the thermal maps (phase 4). */
    DWD("https://opendata.dwd.de/weather/nwp/v1/m/", FetchedBy.SERVER, KeyUse.NONE),
    /** Wind and point forecast (phase 3); the key is only for paying customers. */
    OPEN_METEO("https://api.open-meteo.com/v1/", FetchedBy.SERVER, KeyUse.OPTIONAL),
    /** METAR and TAF (phase 3). */
    AVIATION_WEATHER("https://aviationweather.gov/api/data/", FetchedBy.SERVER, KeyUse.NONE),
    /** Airspaces, airfields and reporting points. */
    OPENAIP("https://api.core.openaip.net/api/", FetchedBy.SERVER, KeyUse.REQUIRED),
    /** Style of the base map (MapLibre). */
    BASE_MAP("https://tiles.openfreemap.org/styles/liberty", FetchedBy.BROWSER, KeyUse.NONE),
    /** Elevation tiles (TileJSON) for the hill shading. */
    TERRAIN("https://tiles.mapterhorn.com/tilejson.json", FetchedBy.BROWSER, KeyUse.NONE),
    /** Where the binding AIP and NOTAM are, only linked. */
    AIP_LINK("https://ais.dfs.de/", FetchedBy.LINK, KeyUse.NONE);

    /** {@code BROWSER}: the browsers of the members load it, so its operator sees their IP addresses. {@code LINK}: nobody loads it. */
    public enum FetchedBy {
        SERVER, BROWSER, LINK
    }

    public enum KeyUse {
        NONE, OPTIONAL, REQUIRED
    }

    private final String defaultAddress;
    private final FetchedBy fetchedBy;
    private final KeyUse keyUse;

    InterfaceKind(String defaultAddress, FetchedBy fetchedBy, KeyUse keyUse) {
        this.defaultAddress = defaultAddress;
        this.fetchedBy = fetchedBy;
        this.keyUse = keyUse;
    }

    public String defaultAddress() {
        return defaultAddress;
    }

    public FetchedBy fetchedBy() {
        return fetchedBy;
    }

    public KeyUse keyUse() {
        return keyUse;
    }
}
