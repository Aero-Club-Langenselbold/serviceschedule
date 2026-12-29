/** The flight preparation (backend: package flightprep). */

export const AIRSPACE_GROUPS = ['CONTROLLED', 'RESTRICTED', 'ZONE', 'GLIDING', 'CLASS_E', 'INFORMATION', 'OTHER'] as const
export type AirspaceGroup = typeof AIRSPACE_GROUPS[number]

/** A limit as it is published: metres, feet or flight level above ground, sea level or the standard pressure. */
export type VerticalLimit = { value: number, unit: 'M' | 'FT' | 'FL', datum: 'GND' | 'MSL' | 'STD' }

export type Airspace = {
  id: string
  name: string
  country: string
  type: string
  airspaceClass: string
  group: AirspaceGroup
  lower: VerticalLimit
  upper: VerticalLimit
  onDemand: boolean
  onRequest: boolean
  byNotam: boolean
  frequency: string | null
}

export type Airfield = {
  id: string
  name: string
  icao: string | null
  country: string
  type: string
  elevationMetres: number | null
  frequency: string | null
  runways: { designators: string, lengthMetres: number | null, surface: 'PAVED' | 'GRASS' | 'OTHER' | 'UNKNOWN' }[]
  ppr: boolean
  winchOnly: boolean
}

export type ReportingPoint = { id: string, name: string, country: string, compulsory: boolean, airfields: string | null }

/** GeoJSON of the backend. */
export type FeatureCollection<T> = {
  type: 'FeatureCollection'
  features: { type: 'Feature', id: string, geometry: { type: string, coordinates: unknown }, properties: T }[]
  truncated: boolean
}

/** What lies at a point of the map. */
/** An airfield with its place on the map. */
export type PlacedAirfield = Airfield & { lon: number, lat: number }
export type MapSelection = { airspaces: Airspace[], airfields: PlacedAirfield[], reportingPoints: ReportingPoint[] }

export type Place = { kind: 'AIRFIELD' | 'REPORTING_POINT', id: string, name: string, detail: string | null, country: string, lon: number, lat: number }

/** What the map shows; `below` in metres above sea level, 0 = every height. */
export type MapLayers = { groups: AirspaceGroup[], airfields: boolean, reportingPoints: boolean, relief: boolean, below: number }

/** An address is null while it is switched off. */
export type MapInfo = {
  baseMap: string | null
  terrain: string | null
  aipLink: string | null
  aviation: { enabled: boolean, loadedAt: string | null, outdated: boolean }
}

// --- routes and the course calculation (Formblatt "Kursberechnung")

/** A place of a route; without a position the course and distance of its legs are entered. */
export type RoutePoint = { name: string, lon: number | null, lat: number | null, elevation: number | null }

/**
 * What is entered for a leg, null = nothing: altitude in m MSL, wind in degrees and knots, tas in km/h, climb in m/s, qnh in
 * hPa. course, distance (km), variation and deviation replace the calculated ones.
 */
export type Leg = {
  altitude: number | null
  windFrom: number | null
  windSpeed: number | null
  course: number | null
  distance: number | null
  variation: number | null
  deviation: number | null
  tas: number | null
  climb: number | null
  qnh: number | null
  notes: string | null
}

export type Deviation = { heading: number, deviation: number }

/** Speeds in km/h, sink and climb in m/s. */
export type RouteAircraft = {
  type: string | null
  registration: string | null
  glideRatio: number | null
  glideSpeed: number | null
  minSink: number | null
  minSinkSpeed: number | null
  climb: number | null
  climbSpeed: number | null
  cruiseSpeed: number | null
  deviations: Deviation[]
}

/** legs: one less than points. */
export type RouteContent = { points: RoutePoint[], legs: Leg[], aircraft: RouteAircraft, weather: string | null, remarks: string | null }

export type RouteSummary = { id: string, name: string, shared: boolean, mine: boolean, deletable: boolean, owner: string | null, updatedAt: string, points: string[] }
export type RouteDetail = { route: RouteSummary, version: number, content: RouteContent }

export type PrepAircraft = RouteAircraft & { id: string, version: number, type: string, registration: string }

export type AirspaceRelation = 'INSIDE' | 'NEAR' | 'UNKNOWN' | 'BELOW' | 'ABOVE'
/** sections: parts of the leg from 0 to 1, empty when it only passes beside the airspace. */
export type AirspaceCrossing = { airspace: Airspace, relation: AirspaceRelation, sections: { from: number, to: number }[], distanceKm: number }
export type AirspaceCheck = { available: boolean, loadedAt: string | null, legs: { crossings: AirspaceCrossing[], truncated: boolean }[] }

// --- settings

export type InterfaceKind = 'DWD' | 'OPEN_METEO' | 'AVIATION_WEATHER' | 'OPENAIP' | 'BASE_MAP' | 'TERRAIN' | 'AIP_LINK'
export type InterfaceError = 'NOT_ALLOWED' | 'REFUSED' | 'RATE_LIMITED' | 'UNREACHABLE' | 'INVALID'

export type InterfaceStatus = {
  kind: InterfaceKind
  address: string
  defaultAddress: string
  enabled: boolean
  fetchedBy: 'SERVER' | 'BROWSER' | 'LINK'
  keyUse: 'NONE' | 'OPTIONAL' | 'REQUIRED'
  keySet: boolean
  unreadable: boolean
  lastSuccessAt: string | null
  lastError: InterfaceError | null
  lastErrorAt: string | null
  dataLoadedAt: string | null
  loading: boolean
}
export type Interfaces = { interfaces: InterfaceStatus[], encryptionAvailable: boolean }

export type FlightPreparationSettingsSection = 'aviationData' | 'aircraft' | 'weather' | 'maps'
