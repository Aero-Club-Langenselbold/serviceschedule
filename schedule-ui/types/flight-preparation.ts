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
export type MapSelection = { airspaces: Airspace[], airfields: Airfield[], reportingPoints: ReportingPoint[] }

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

export type FlightPreparationSettingsSection = 'aviationData' | 'weather' | 'maps'
