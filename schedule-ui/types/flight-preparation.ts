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
export type MapSelection = { lon: number, lat: number, airspaces: Airspace[], airfields: PlacedAirfield[], reportingPoints: ReportingPoint[] }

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
  /** litres the values hold for, null without */
  waterBallast: number | null
  deviations: Deviation[]
}

/** legs: one less than points. */
export type RouteContent = { points: RoutePoint[], legs: Leg[], aircraft: RouteAircraft, weather: string | null, remarks: string | null }

export type RouteSummary = { id: string, name: string, shared: boolean, mine: boolean, deletable: boolean, owner: string | null, updatedAt: string, points: string[] }
export type RouteDetail = { route: RouteSummary, version: number, content: RouteContent }

/** Values with so many litres of water; null = the same as without. */
export type Ballast = Omit<RouteAircraft, 'type' | 'registration' | 'waterBallast' | 'deviations'> & { litres: number }
/** aircraftId: one of the club, whose name is kept there; id and version are null while nothing is known about it. */
export type PrepAircraft = Omit<RouteAircraft, 'waterBallast'> & { id: string | null, aircraftId: string | null, version: number | null, type: string, registration: string, ballast: Ballast | null }

export type AirspaceRelation = 'INSIDE' | 'NEAR' | 'UNKNOWN' | 'BELOW' | 'ABOVE'
/** sections: parts of the leg from 0 to 1, empty when it only passes beside the airspace. */
export type AirspaceCrossing = { airspace: Airspace, relation: AirspaceRelation, sections: { from: number, to: number }[], distanceKm: number }
export type AirspaceCheck = { available: boolean, loadedAt: string | null, legs: { crossings: AirspaceCrossing[], truncated: boolean }[] }

// --- weather (backend: flightprep.forecast.ForecastDtos); winds in knots, heights in m MSL, temperatures in °C

export type WeatherModel = 'ICON_D2' | 'ICON_EU'
export type ModelChoice = 'AUTO' | WeatherModel
/** Why there is nothing (new): switched off, or how reading the source failed. */
export type WeatherProblem = 'OFF' | InterfaceError
/** run null: unknown. loadedAt: when the values were read. */
export type RunInfo = { model: WeatherModel, run: string | null, outdated: boolean, loadedAt?: string | null }
export type ForecastStep = { at: string, model: WeatherModel }
/** heights: of the wind on the map, 0 = 10 m above the ground. */
export type Timeline = { problem: WeatherProblem | null, runs: RunInfo[], steps: ForecastStep[], heights: number[] }

export type Wind = { from: number, speed: number }
/** winds: one per height of the timeline. */
export type WindPoint = { lon: number, lat: number, model: WeatherModel, winds: (Wind | null)[] }
export type WindMap = { problem: WeatherProblem | null, at: string, runs: RunInfo[], points: WindPoint[], incomplete: boolean }

export type ProfileLevel = { height: number, temperature: number | null, dewPoint: number | null, wind: Wind | null }
export type PointHour = {
  at: string
  model: WeatherModel
  temperature: number | null
  dewPoint: number | null
  /** m above the ground, by the rule of thumb */
  cloudBase: number | null
  wind: Wind | null
  gusts: number | null
  clouds: number | null
  lowClouds: number | null
  midClouds: number | null
  highClouds: number | null
  precipitation: number | null
  cape: number | null
  winds: (Wind | null)[]
  profile: ProfileLevel[]
}
export type PointForecast = { problem: WeatherProblem | null, lon: number, lat: number, elevation: number | null, runs: RunInfo[], hours: PointHour[] }

export type NoWind = 'NO_ALTITUDE' | 'OUT_OF_TIME' | 'BELOW_GROUND' | 'NO_DATA'
export type LegWind = { wind: Wind | null, reason: NoWind | null, model: WeatherModel | null, at: string | null }
export type RouteWind = { problem: WeatherProblem | null, runs: RunInfo[], legs: LegWind[] }

export type AirportReports = {
  icao: string
  name: string
  distanceKm: number
  metar: { report: string, observedAt: string, qnh: number | null, outdated: boolean } | null
  taf: { report: string, validFrom: string | null, validUntil: string } | null
}
export type NearbyReports = { problem: WeatherProblem | null, loadedAt: string | null, airports: AirportReports[] }

/** What the weather says about a leg; key: the leg it was asked for, any other makes it worthless. */
export type LegForecast = {
  key: string
  wind: Wind | null
  reason: NoWind | null
  run: RunInfo | null
  at: string | null
  qnh: { value: number, airport: string, observedAt: string } | null
}

// --- thermals (backend: flightprep.forecast.ThermalDtos); every value is an estimate

export type ThermalLayer = 'CLIMB' | 'CEILING' | 'CLOUD_BASE' | 'COVER' | 'HINTS'
/** BLUE: thermals without clouds, RULE: the model has no clouds, but the thermals reach the height of the rule of thumb. */
export type CloudSource = 'NONE' | 'MODEL' | 'RULE' | 'BLUE' | 'OTHER'
export type ThermalHint = 'NONE' | 'SPREADING' | 'SHOWERS' | 'THUNDERSTORMS'
/** interpolated: lies between two hours the model calculates, uncertain: from the third day on. */
export type ThermalStep = { at: string, model: WeatherModel, run: string, interpolated: boolean, uncertain: boolean }
/** The colour from this value on, or for this code. */
export type LegendStep = { from: number | null, code: string | null, color: string }
export type ThermalTimeline = { problem: WeatherProblem | null, runs: RunInfo[], steps: ThermalStep[], layers: { layer: ThermalLayer, legend: LegendStep[], densities: { from: number, opacity: number }[] }[], ownSink: number, maxZoom: number }
/** Climb in m/s, heights in m MSL, covers in %, heat in W/m², rain in mm/h. */
export type ThermalHour = {
  step: ThermalStep
  climb: number | null
  top: number | null
  ceiling: number | null
  cloudBase: number | null
  cloudSource: CloudSource
  /** by the rule of thumb, to compare with the cloud base */
  condensation: number | null
  hint: ThermalHint
  cover: number | null
  lowCover: number | null
  heat: number | null
  cape: number | null
  rain: number | null
  temperature: number | null
  dewPoint: number | null
}
export type ThermalPoint = { problem: WeatherProblem | null, lon: number, lat: number, terrain: number | null, runs: RunInfo[], hours: ThermalHour[] }

export type WeatherPlace = { lon: number, lat: number, name: string | null }

// --- settings

export type InterfaceKind = 'DWD' | 'OPEN_METEO' | 'AVIATION_WEATHER' | 'OPENAIP' | 'BASE_MAP' | 'TERRAIN' | 'AIP_LINK'
export type InterfaceError = 'NOT_ALLOWED' | 'REFUSED' | 'RATE_LIMITED' | 'UNREACHABLE' | 'INVALID' | 'STORAGE'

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
  /** every attempt since then failed */
  failingSince: string | null
  loading: boolean
}
export type Interfaces = { interfaces: InterfaceStatus[], encryptionAvailable: boolean }

export type FlightPreparationSettingsSection = 'aviationData' | 'aircraft' | 'weather' | 'maps'
