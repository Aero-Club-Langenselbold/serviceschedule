import type { Page, Route } from '@playwright/test'
import { thermalPoint, thermalTile, thermalTimeline } from './mock-thermals'

/**
 * In-memory stand-in for schedule-api. It lets the E2E suite run without a
 * database and exercises the UI against realistic payloads. Every request is
 * recorded so tests can assert on what the frontend actually sent.
 */

/** The logbook texts of the winch book as the migration seeds them, with their placeholders. */
const LOGBOOK_TEXTS = [
  { key: 'SUMMARY', template: 'Windenbetrieb[: {parts}]', required: ['parts'], optional: [] as string[], numbers: [] as string[] },
  { key: 'SUMMARY_LAUNCHES', template: '{launches} {launches|Start|Starts}', required: ['launches'], optional: [], numbers: ['launches'] },
  { key: 'SUMMARY_INCIDENTS', template: '{incidents} {incidents|Vorfall|Vorfälle}[ ({types})]', required: ['incidents'], optional: ['types'], numbers: ['incidents'] },
  { key: 'DAY_REMARK', template: 'Bemerkung des Tages: {remark}', required: ['remark'], optional: [], numbers: [] },
  { key: 'ROPE', template: '{rope}[ – {launches} {launches|Start|Starts}]', required: ['rope'], optional: ['launches'], numbers: ['launches'] },
  { key: 'INCIDENT', template: '• {time} {type}[ ({driver})][: {comment}]', required: ['type'], optional: ['time', 'driver', 'comment'], numbers: [] },
  { key: 'ANSWER', template: '  {question} {answer}', required: ['question', 'answer'], optional: [], numbers: [] },
  { key: 'ANSWER_YES', template: 'Ja', required: [], optional: [], numbers: [] },
  { key: 'ANSWER_NO', template: 'Nein', required: [], optional: [], numbers: [] },
  { key: 'INCIDENT_MATERIAL', template: '  Material: {material}', required: ['material'], optional: [], numbers: [] },
  { key: 'INCOMPATIBLE_MATERIAL', template: '  ⚠ ACHTUNG – nicht zueinander passendes Material verwendet: {material}', required: ['material'], optional: [], numbers: [] },
  { key: 'ROPE_REMARK', template: '• Bemerkung: {remark}', required: ['remark'], optional: [], numbers: [] },
  { key: 'PHOTOS', template: '• {photos} {photos|Foto|Fotos} im Windenbuch', required: ['photos'], optional: [], numbers: ['photos'] },
  { key: 'TRAINING_HEADER', template: 'Ausbildung', required: [], optional: [], numbers: [] },
  { key: 'TRAINING', template: '• {student} – {launches} {launches|Schlepp|Schlepps}[ (Ausbilder: {instructor})]', required: ['student', 'launches'],
    optional: ['instructor'], numbers: ['launches'] },
  { key: 'ROPE_RETIRED', template: '{rope} ausgebucht[ nach {launches} {launches|Start|Starts}]', required: ['rope'], optional: ['launches'], numbers: ['launches'] },
  { key: 'ROPE_RETIRED_USE', template: 'Im Einsatz[ vom {from}] bis {to}[, an {days} {days|Tag|Tagen}][, {launches} {launches|Start|Starts}]', required: ['to'],
    optional: ['from', 'days', 'launches'], numbers: ['days', 'launches'] },
  { key: 'ROPE_RETIRED_INCIDENTS', template: '{incidents} {incidents|Vorfall|Vorfälle}[: {types}]', required: ['incidents'], optional: ['types'], numbers: ['incidents'] },
  { key: 'ROPE_RETIRED_COMMENT', template: 'Grund: {comment}', required: ['comment'], optional: [], numbers: [] },
]

const CLUB_MODULES = ['SCHEDULE', 'MAINTENANCE', 'DEFECTS', 'INVENTORY', 'CHECKLISTS', 'WINCH', 'EVENTS', 'FLIGHT_PREPARATION', 'ALARM', 'STATISTICS', 'ACHIEVEMENTS']

export type RecordedRequest = { method: string, path: string, query: URLSearchParams, body: any }

const ROLES: Record<string, string[]> = {
  'admin@example.org': ['ROLE_ADMIN'],
  'schedule@example.org': ['ROLE_USER'],
  'alarm@example.org': ['ROLE_USER'],
  'user@example.org': ['ROLE_USER'],
  'nobody@example.org': ['ROLE_USER'],
  'delegate@example.org': ['ROLE_USER'],
  'operations@example.org': ['ROLE_USER'],
  'members@example.org': ['ROLE_USER'],
  // platform role only: grants nothing in the club, runs the bug list of every club
  'super@example.org': ['ROLE_USER', 'ROLE_SUPER_ADMIN'],
  // both: every entry of the menu
  'owner@example.org': ['ROLE_ADMIN', 'ROLE_SUPER_ADMIN'],
}

// Only administrators and users exist; whatever a member administers is a right.
const PERMISSIONS: Record<string, string[]> = {
  'schedule@example.org': ['PERMISSION_SCHEDULE_MANAGE'],
  'alarm@example.org': ['PERMISSION_ALARM_MANAGE'],
  'delegate@example.org': ['PERMISSION_SCHEDULE_MANAGE'],
  'operations@example.org': ['PERMISSION_OPERATIONS_MANAGE'],
  'members@example.org': ['PERMISSION_MEMBER_MANAGE'],
}

export type Role = 'admin' | 'schedule' | 'alarm' | 'user' | 'nobody' | 'delegate' | 'operations' | 'members' | 'super' | 'owner'

/** Like a real token it names the club of the session. */
const withClub = (token: string, tenant: string) => `${token}.${btoa(JSON.stringify({ tenant }))}.signature`

export const sessionFor = (role: Role) => {
  const username = `${role}@example.org`
  return {
    user: { id: `u-${role}`, username, roles: ROLES[username], permissions: PERMISSIONS[username] ?? [] },
    session: { token: withClub(`token-${role}`, 't1'), type: 'Bearer' },
  }
}

const day = (date: string) => date
const time = (date: string, hhmm: string) => `${date}T${hhmm}:00.000+00:00`

const setting = {
  rangeFrom: '01-01', rangeTo: '11-30', mandatoryAssignees: 2,
  saturdays: true, sundays: true, publicHolidays: false, startTime: '09:00', endTime: '17:00',
}

/** The interfaces and the data of the flight preparation; the maps themselves are answered by the tests that load them. */
const flightPrepState = () => {
  const item = (kind: string, defaultAddress: string, fetchedBy: string, keyUse = 'NONE') => ({
    kind, address: defaultAddress, defaultAddress, enabled: true, fetchedBy, keyUse, keySet: kind === 'OPENAIP', unreadable: false,
    lastSuccessAt: kind === 'OPENAIP' ? '2026-12-01T03:20:00Z' : null, lastError: null, lastErrorAt: null, failingSince: null, dataLoadedAt: kind === 'OPENAIP' ? '2026-12-01T03:20:00Z' : null, loading: false,
  })
  const airspace = (id: string, name: string, type: string, airspaceClass: string, group: string, lower: any, upper: any, corners: number[][]) => ({
    type: 'Feature', id, geometry: { type: 'Polygon', coordinates: [[...corners, corners[0]!]] },
    properties: { id, name, country: 'DE', type, airspaceClass, group, lower, upper, onDemand: false, onRequest: false, byNotam: false, frequency: id === 'ctr' ? '118.500 Musterstadt Turm' : null },
  })
  return {
    interfaces: [
      item('DWD', 'https://opendata.dwd.de/weather/nwp/v1/m/', 'SERVER'), item('OPEN_METEO', 'https://api.open-meteo.com/v1/', 'SERVER', 'OPTIONAL'),
      item('AVIATION_WEATHER', 'https://aviationweather.gov/api/data/', 'SERVER'), item('OPENAIP', 'https://api.core.openaip.net/api/', 'SERVER', 'REQUIRED'),
      item('BASE_MAP', 'https://tiles.openfreemap.org/styles/liberty', 'BROWSER'), item('TERRAIN', 'https://tiles.mapterhorn.com/tilejson.json', 'BROWSER'),
      item('AIP_LINK', 'https://ais.dfs.de/', 'LINK'),
    ],
    outdated: false,
    /** of the weather, else the real time */
    now: null as number | null,
    airspaces: [
      airspace('tma', 'Musterstadt', 'TMA', 'C', 'CONTROLLED', { value: 65, unit: 'FL', datum: 'STD' }, { value: 100, unit: 'FL', datum: 'STD' }, [[9.2, 50], [11, 50.1], [11.1, 51.2], [9.4, 51.1]]),
      airspace('ctr', 'Musterstadt', 'CTR', 'D', 'CONTROLLED', { value: 0, unit: 'FT', datum: 'GND' }, { value: 2500, unit: 'FT', datum: 'MSL' }, [[9.8, 50.4], [10.6, 50.4], [10.6, 50.8], [9.8, 50.8]]),
      airspace('edr', 'ED-R 999', 'RESTRICTED', 'UNCLASSIFIED', 'RESTRICTED', { value: 1000, unit: 'FT', datum: 'GND' }, { value: 5000, unit: 'FT', datum: 'MSL' }, [[8.2, 50.3], [8.9, 50.2], [8.8, 50.9]]),
    ],
    airfields: [{ type: 'Feature', id: 'field', geometry: { type: 'Point', coordinates: [9, 51.1] }, properties: { id: 'field', name: 'Hinterwald', icao: 'EDXX', country: 'DE', type: 'GLIDER_SITE',
      elevationMetres: 120, frequency: '122.200 Hinterwald Info', runways: [{ designators: '07/25', lengthMetres: 950, surface: 'GRASS' }], ppr: false, winchOnly: false } }],
    reportingPoints: [{ type: 'Feature', id: 'point', geometry: { type: 'Point', coordinates: [9.8, 50.6] }, properties: { id: 'point', name: 'WHISKEY', country: 'DE', compulsory: true, airfields: 'Musterstadt' } }],
    aircraft: [{ id: 'ls4', version: 0, type: 'LS 4', registration: 'D-4711', glideRatio: 40, glideSpeed: 100, minSink: 0.6, minSinkSpeed: 80, climb: null, climbSpeed: null, cruiseSpeed: 110,
      deviations: [{ heading: 0, deviation: 2 }, { heading: 90, deviation: -2 }, { heading: 180, deviation: 0 }, { heading: 270, deviation: 1 }] }] as any[],
    routes: [] as { id: string, owner: string, ownerName: string, name: string, shared: boolean, version: number, content: any }[],
  }
}

function createState() {
  const early = { id: 's1', servicename: 'Frühdienst', addAtImport: true, minimumAge: 16, settings: [{ ...setting }] }
  const late = { id: 's2', servicename: 'Spätdienst', addAtImport: false, minimumAge: 18, settings: [{ ...setting, startTime: '13:00', endTime: '20:00' }] }

  // member status of the club; the default answer on the plans comes from it unless availabilityOverride is set
  const person = (id: string, firstname: string, lastname: string, memberStatus: string | null, services: any[]) => ({
    id, firstname, lastname, fullname: `${firstname} ${lastname}`,
    email: `${firstname.toLowerCase()}@example.org`, dateOfBirth: day('1990-03-15'), memberStatus, availabilityOverride: null as string | null,
    registrationKey: `KEY-${id}`,
    participantServices: services.map(service => ({ service, minAssignments: 2, maxAssignments: 5 as number | null })),
    services,
  })

  const anna = person('p1', 'Anna', 'Albers', 'Aktiv', [early, late])
  const ben = person('p2', 'Ben', 'Becker', 'Passiv', [early])
  // The participant linked to the "user" login.
  const user = { ...person('p3', 'Uta', 'User', 'Aktiv', [early, late]), email: 'user@example.org' }
  // a supporting member: in the member list, not on the plans
  const frieda = person('p4', 'Frieda', 'Förder', 'Fördernd', [])

  const serviceDate = (id: string, date: string, service: any) => ({
    id, date: day(date), mandatoryAssignees: 2, startTime: '09:00', endTime: '17:00', service,
  })
  const entry = (id: string, date: string, service: any, participant: any) => ({
    id, date: day(date), startTime: time(date, '08:00'), endTime: time(date, '16:00'), service, participant,
  })

  const openPlan = {
    id: 'plan-open', name: 'Winterplan', description: 'Dezember 2026',
    dateFrom: day('2026-12-01'), dateUntil: day('2026-12-31'), published: false, entries: [],
    serviceDates: [
      serviceDate('sd1', '2026-12-05', early), serviceDate('sd2', '2026-12-05', late),
      serviceDate('sd3', '2026-12-06', early),
    ],
  }
  const publishedPlan = {
    id: 'plan-published', name: 'Herbstplan', description: 'Oktober 2026',
    dateFrom: day('2026-10-01'), dateUntil: day('2026-10-31'), published: true,
    serviceDates: [serviceDate('sd4', '2026-10-03', early)],
    entries: [
      entry('e1', '2026-10-03', early, anna),
      entry('e2', '2026-10-03', late, ben),
      entry('e3', '2026-10-04', early, ben),
    ],
  }
  const emptyPlan = {
    id: 'plan-empty', name: 'Neujahrsplan', description: 'Januar 2027',
    dateFrom: day('2027-01-01'), dateUntil: day('2027-01-11'), published: false, entries: [], serviceDates: [],
  }

  return {
    services: [early, late],
    participants: [anna, ben, user, frieda],
    memberStatuses: [
      { id: 'ms1', name: 'Aktiv', addToSchedule: true, defaultAvailable: true },
      { id: 'ms2', name: 'Passiv', addToSchedule: true, defaultAvailable: false },
      { id: 'ms3', name: 'Fördernd', addToSchedule: false, defaultAvailable: false },
    ] as { id: string, name: string, addToSchedule: boolean, defaultAvailable: boolean }[],
    events: [
      { id: 'ev1', name: 'Jahreshauptversammlung', startsAt: '2027-03-05T19:00:00', endsAt: '2027-03-05T22:00:00', location: 'Vereinsheim', status: 'PLANNED', version: 1,
        description: '1. Begrüßung\n2. Berichte', joinMode: 'CODE', joinCode: 'ABCD2345', quorumType: 'PERCENT', quorumValue: 25, chairperson: null, minuteTaker: null, convocation: null, dulyConvened: false,
        agendaAnnounced: false, proceedings: null, startedAt: null, endedAt: null },
      { id: 'ev2', name: 'Sommerfest', startsAt: '2027-07-10T15:00:00', endsAt: null, location: null, status: 'PLANNED', version: 0,
        description: null, joinMode: 'LIST', joinCode: 'EFGH6789', quorumType: null, quorumValue: null, chairperson: null, minuteTaker: null, convocation: null, dulyConvened: false,
        agendaAnnounced: false, proceedings: null, startedAt: null, endedAt: null },
    ] as any[],
    eventSettings: { votingStatuses: [], waitingMonths: 0, youthAge: null, youthVote: 'JOINT', retentionDays: 90, activityRetentionDays: null, privacyUrl: null } as any,
    // activities: types, and the board every activity shares areas and templates with
    eventTypes: [{ id: 'et1', name: 'Fliegerlager' }, { id: 'et2', name: 'Fly-In' }, { id: 'et3', name: 'Fest' }] as { id: string, name: string }[],
    eventTaskCategories: [] as any[],
    eventTemplates: [] as any[],
    plans: [openPlan, publishedPlan, emptyPlan] as any[],
    availabilities: [] as any[],
    // Vereinsflieger sign in: the backend uses it as soon as an API key is set
    vfLogin: false,
    // the clubs of the installation; with a second one the club has to be chosen. Every account belongs to all of them.
    clubs: [{ id: 't1', slug: 'verein', name: 'Segelflugverein', shortName: 'SFV', vfLogin: false }] as { id: string, slug: string, name: string, shortName: string, vfLogin: boolean, primaryColor?: string }[],
    currentClub: 't1',
    // what the club of the session uses
    modules: [...CLUB_MODULES],
    // the super administrator working as a club, they are its administrator then
    clubWorker: null as Role | null,
    clubLog: [
      { id: 'c3', createdAt: time('2026-12-01', '18:05'), action: 'CLUB_LEFT', actor: 'super@example.org', clubName: 'Segelflugverein', details: null, method: null, path: null },
      { id: 'c2', createdAt: time('2026-12-01', '18:02'), action: 'CLUB_REQUEST', actor: 'super@example.org', clubName: 'Segelflugverein', details: null, method: 'GET', path: '/participant/page' },
      { id: 'c1', createdAt: time('2026-12-01', '18:00'), action: 'CLUB_ENTERED', actor: 'super@example.org', clubName: 'Segelflugverein', details: null, method: null, path: null },
      { id: 'c0', createdAt: time('2026-11-28', '09:00'), action: 'MODULES_CHANGED', actor: 'super@example.org', clubName: 'Segelflugverein', details: '+WINCH', method: null, path: null },
    ] as any[],
    // the platform: more clubs may be created, states other than active, clubs without administrator, who runs it, the log
    clubCreation: 'ALLOWED' as 'ALLOWED' | 'ADMIN_SIGN_IN',
    disabledClubs: [] as string[],
    deletionDue: {} as Record<string, string>,
    unadministeredClubs: [] as string[],
    superAdmins: [
      { id: 'u-super', username: 'super@example.org', name: 'super@example.org', adminAccess: true },
      { id: 'u-ben', username: 'ben@example.org', name: 'Becker, Ben', adminAccess: false },
    ],
    platformLog: [
      { id: 'l1', createdAt: time('2026-11-20', '10:00'), action: 'SUPER_ADMIN_GRANTED', actor: 'super@example.org', clubName: null, details: 'ben@example.org' },
    ] as any[],
    adminAccess: false,
    // the flight preparation: two airspaces above each other, an airfield and a reporting point; openAIP has a key
    flightPrep: flightPrepState(),
    whatsapp: { url: null, appUrl: null, keySet: false, encryptionAvailable: true, unreadable: false } as Record<string, unknown>,
    vfApiKey: { source: 'NONE', encryptionAvailable: true, unreadable: false, securityQuestion: 'Wie heißt dein Haustier?', securityAnswer: 'Bello' } as
      { source: string, encryptionAvailable: boolean, unreadable: boolean, securityQuestion: string | null, securityAnswer: string | null },
    importDiff: {
      newParticipants: [person('p9', 'Nora', 'Neu', 'Aktiv', [early])],
      updatedParticipants: [{ ...anna, firstname: 'Annika' }],
      missingParticipants: [ben],
      unchangedParticipants: [user],
      changes: [{ email: anna.email, existing: anna, fields: ['firstname'] }],
    },
    requests: [{
      id: 'r1', headline: 'Kalender hakt', description: 'Der Kalender reagiert nicht.', createdAt: time('2026-11-01', '10:00'),
      status: 'OPEN', type: 'BUG', author: user,
    }, {
      id: 'r2', headline: 'Dunkles Logo', description: 'Bitte neues Logo.', createdAt: time('2026-11-02', '10:00'),
      status: 'IN_PROGRESS', type: 'FEATURE', author: ben,
    }] as any[],
    alarms: [
      { id: 'a1', timestamp: '2026-05-07T20:38:45', rfidId: 'AABBCC', status: 1 },
      { id: 'a2', timestamp: '2026-05-07T19:00:00', rfidId: 'DDEEFF', status: 0 },
      { id: 'a3', timestamp: '2026-05-07T18:00:00', rfidId: null, armed: true, zone2: true },
    ],
    commonSettings: [
      { settingKey: 'min_participation_count', settingValue: '3' },
      { settingKey: 'default_min_assignments', settingValue: '2' },
      { settingKey: 'default_max_assignments', settingValue: '5' },
      { settingKey: 'alarm_password', settingValue: 'geheim' },
    ],
    selectedState: { country: { id: 'de' }, state: { id: 'be' } },
    users: [
      { id: 'u-admin', username: 'admin@example.org', fullname: null, roles: ['ROLE_ADMIN'], permissions: [] },
      { id: 'u-schedule', username: 'schedule@example.org', fullname: null, roles: ['ROLE_USER'], permissions: ['PERMISSION_SCHEDULE_MANAGE'] },
      { id: 'u-user', username: 'user@example.org', fullname: 'User, Uta', roles: ['ROLE_USER'], permissions: ['PERMISSION_ALARM_MANAGE'] },
      { id: 'u-ben', username: 'ben@example.org', fullname: 'Becker, Ben', roles: ['ROLE_USER'], permissions: [] },
    ] as any[],
    // maintenance: an aircraft and the winch, with the defect book and the notification about an assignment
    aircraft: [
      { id: 'a1', category: 'AIRCRAFT', type: 'ASK 21', registration: 'D-1234', workshop: null, unscheduledTaskCount: 0, openDefectCount: 1, photoId: null, manual: null,
        schema: { engine: 'NONE', tail: 'T', wingPosition: 'MID', wingSpan: 'LONG', seats: 'TANDEM', landingGear: 'CENTRAL_NOSE', winglets: false, flaps: false, airbrakes: true, wingStruts: false } },
      { id: 'w1', category: 'OTHER', type: 'Winde', registration: 'Winde 1', workshop: null, unscheduledTaskCount: 0, openDefectCount: 1, photoId: null, manual: null, schema: null },
    ] as any[],
    defects: [
      defect({ id: 'd1', aircraftId: 'a1', aircraftLabel: 'D-1234 · ASK 21', title: 'Riss in der Haube', priority: 'HIGH', location: { view: 'TOP', zone: 'CANOPY', u: 0.6, v: 0.5 }, assignees: [{ id: 'u-user', name: 'User, Uta' }], assignedToMe: true }),
      defect({ id: 'd2', aircraftId: 'w1', aircraftLabel: 'Winde 1 · Winde', title: 'Seil ausgefranst', status: 'IN_PROGRESS', aircraftCategory: 'OTHER' }),
      defect({ id: 'd3', aircraftId: 'a1', aircraftLabel: 'D-1234 · ASK 21', title: 'Reifen platt', status: 'DONE', doneBy: { id: 'u-ben', name: 'Becker, Ben' }, doneAt: time('2026-11-12', '10:00') }),
    ] as any[],
    defectEvents: {} as Record<string, any[]>,
    // material of the inventory recorded on defects, by defect id
    defectMaterials: {} as Record<string, any[]>,
    inventory: [
      { id: 'i1', name: 'Motoröl', kind: 'CONSUMABLE', stocks: [], counting: 'COUNT', quantity: 10, minQuantity: null, unit: 'l', comment: null, category: null, aircraftTypes: [], status: 'OK', compatibleItemIds: [] },
      { id: 'i2', name: 'Mehrzweckfett', kind: 'CONSUMABLE', stocks: [], counting: 'LEVEL', quantity: 2, minQuantity: null, unit: null, comment: null, category: null, aircraftTypes: [], status: 'OK', compatibleItemIds: [] },
      // consumables of a category, like spare parts
      { id: 'i3', name: 'Seilfett', kind: 'CONSUMABLE', stocks: [], counting: 'LEVEL', quantity: 2, minQuantity: null, unit: null, comment: null, category: 'OTHER', aircraftTypes: ['Winde'], status: 'OK', compatibleItemIds: [] },
      { id: 'i4', name: 'Haubenpolitur', kind: 'CONSUMABLE', stocks: [], counting: 'COUNT', quantity: 3, minQuantity: null, unit: 'Dosen', comment: null, category: 'AIRCRAFT', aircraftTypes: [], status: 'OK', compatibleItemIds: [] },
    ] as any[],
    notifications: [
      { id: 'n1', type: 'DEFECT_ASSIGNED', createdAt: time('2026-11-10', '11:00'), read: false, actor: { id: 'u-admin', name: 'admin@example.org' }, defect: { id: 'd1', title: 'Riss in der Haube', aircraftId: 'a1', aircraftLabel: 'D-1234', status: 'OPEN' } },
    ] as any[],
    // trophies: the catalog with what the caller
    // unlocked, the ones still waiting for the toast and who granted what by hand
    achievements: [
      { key: 'FIRST_FLIGHT', category: 'GENERAL', icon: 'i-fluent-emoji-flat-saluting-face', name: { de: 'Erstflug', en: 'First flight' },
        description: { de: 'Zum ersten Mal angemeldet', en: 'Signed in for the first time' }, percent: 80, rarity: 'COMMON', unlockedAt: time('2026-11-20', '10:00') },
      { key: 'NIGHT_OWL', category: 'GENERAL', icon: 'i-lucide-moon', name: { de: 'Nachteule', en: 'Night owl' },
        description: { de: 'Nach Mitternacht gearbeitet', en: 'Worked after midnight' }, percent: 2.5, rarity: 'ULTRA_RARE', unlockedAt: null },
      { key: 'DEFECT_HUNTER', category: 'MAINTENANCE', icon: 'i-lucide-search', name: { de: 'Mängeljäger', en: 'Defect hunter' },
        description: { de: 'Zehn Mängel gemeldet', en: 'Reported ten defects' }, percent: 12.5, rarity: 'RARE', unlockedAt: null },
    ] as any[],
    unseenAchievements: [] as string[],
    achievementGrants: {} as Record<string, string[]>,
    // operations checklists: D-1234 has a start of operations checklist, nothing is started today
    checklistTemplates: [
      { id: 'ct1', aircraftId: 'a1', kind: 'START', items: ['Haube reinigen', 'Reifendruck prüfen'], approvalRequired: true, updatedAt: time('2026-11-01', '10:00') },
    ] as any[],
    checklists: [] as any[],
    // winch book: two ropes, the usual incidents and one earlier day in May of this year
    // winch training: Anna and Uta (user@example.org) have the service "Windenfahrer" (only modelled here), Uta instructs,
    // Ben learns and made 5 launches with Uta on the earlier day in May
    winchTraining: {
      // members with the service of the winch drivers (only counts while one is chosen in the winch book settings)
      winchDrivers: ['p1', 'p3'] as string[],
      instructors: ['p3'] as string[],
      students: ['p2'] as string[],
      trainings: [{ id: 'wtr-old', date: `${new Date().getFullYear()}-05-01`, instructorId: 'p3', studentId: 'p2', launches: 5 }] as any[],
      // totals set by administrators as in the backend: total = offset + what the winch book holds; gone with the role
      totals: {} as Record<string, { launchOffset: number, dayOffset: number, setAt: string, setBy: { id: string, name: string } | null }>,
    },
    winch: {
      // the service of the winch drivers chosen in the settings, null: none
      driverService: { id: 's-winch', name: 'Windenfahrer' } as { id: string, name: string } | null,
      // the equipment the winch book is linked to (defect book, logbook), null: none
      defectAircraft: null as { id: string, label: string } | null,
      logbookTexts: LOGBOOK_TEXTS.map(text => ({ ...text })),
      // the totals of retired ropes as kept at the retirement (statistics)
      retiredRopes: [] as any[],
      // the operating directions of the settings (none: no direction to set) and the one the flight director set today
      directions: [] as { id: string, name: string }[],
      flightDirection: null as string | null,
      ropes: [
        { id: 'r1', name: 'Seil 1', position: 0, active: true, launchOffset: 0 },
        { id: 'r2', name: 'Seil 2', position: 1, active: true, launchOffset: 0 },
        // launchOffset: correction of the total as in the backend (total = offset + launches of all days); retiredOn: retired ("ausgebucht")
      ] as any[],
      incidentTypes: ['Seilriss', 'Sollbruchstellenriss', 'Vorseilriss', 'Schlaufe', 'Sonstiges']
        .map((name, position) => ({ id: `t${position + 1}`, name, position, active: true, questions: position === 0
          ? [{ id: 'q-t1', question: 'Wurde der Seilriss behoben?', answerType: 'YES_NO', options: [], required: true }] : [] })) as any[],
      days: {
        [`${new Date().getFullYear()}-05-01`]: {
          remark: 'Böiger Westwind', remarkVersion: 0, remarkUpdatedBy: { id: 'u-ben', name: 'Becker, Ben' },
          ropeRemarks: {} as Record<string, any>, drivers: [{ id: 'u-ben', name: 'Becker, Ben' }], photos: [] as any[],
          launches: {} as Record<string, any>,
          incidents: [{ id: 'wi-old', ropeId: 'r1', typeId: 't1', driver: { id: 'u-ben', name: 'Becker, Ben' }, createdAt: `${new Date().getFullYear()}-05-01T12:00:00Z`, comment: null }],
        },
      } as Record<string, any>,
    },
    kioskPinSet: false,
    whatsAppNotifications: true,
    whatsAppAvailable: true,
    comments: {
      r1: [{ id: 'c1', content: 'Tritt bei mir auch auf.', createdAt: time('2026-11-03', '09:30'), author: 'Becker, Ben' }],
    } as Record<string, any[]>,
  }
}

const defect = (values: Record<string, any>) => ({
  description: null, priority: 'NORMAL', status: 'OPEN', reportedBy: { id: 'u-ben', name: 'Becker, Ben' }, reportedAt: time('2026-11-10', '10:00'),
  doneBy: null, doneAt: null, signedBy: null, signedAt: null, assignees: [], assignedToMe: false, commentCount: 0, task: null,
  editable: true, deletable: false, aircraftCategory: 'AIRCRAFT', classification: null, location: null, locatable: true, ...values,
})


export const today = () => {
  const now = new Date()
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
}

const person = (username: string) => ({ id: `u-${username.split('@')[0]}`, name: username })

/** The flight instructors a checklist can be assigned to; there are no flight operations here. */
const FLIGHT_INSTRUCTORS = [{ id: 'u-fritz', name: 'Falke, Fritz' }, { id: 'u-olga', name: 'Otto, Olga' }]

/** A checklist as the API answers it, with the flags for the given user. */
const checklistDetail = (checklist: any, username: string) => {
  const operations = !!PERMISSIONS[username]?.includes('PERMISSION_OPERATIONS_MANAGE') || !!ROLES[username]?.includes('ROLE_ADMIN')
  const checked = checklist.items.filter((item: any) => item.result).length
  const editable = checklist.status === 'IN_PROGRESS' && checklist.date === today()
  return {
    checklist: { ...checklist, items: undefined, itemCount: checklist.items.length, checkedCount: checked,
      notOkCount: checklist.items.filter((item: any) => item.result === 'NOT_OK').length },
    items: checklist.items,
    editable,
    submittable: editable && checked === checklist.items.length,
    approvable: checklist.status === 'SUBMITTED' && operations,
    reopenable: checklist.status !== 'IN_PROGRESS' && operations,
    dayInstructor: null,
    instructors: editable && checklist.approvalRequired !== false ? FLIGHT_INSTRUCTORS : [],
  }
}

const page_ = <T>(items: T[], query: URLSearchParams) => {
  const page = Number(query.get('page') ?? 0)
  const size = Number(query.get('size') ?? 20)
  return { content: items.slice(page * size, (page + 1) * size), totalElements: items.length }
}

export class MockApi {
  state = createState()
  requests: RecordedRequest[] = []
  private failures: { method: string, path: RegExp, status: number, body: any }[] = []
  private caller = ''
  private kiosk = false
  /** language of the caller (Accept-Language), for the texts of the trophies */
  private language = ''

  /** Makes matching requests answer with the given error until the test ends. */
  fail(method: string, path: RegExp, status = 500, body: any = { message: 'Serverfehler' }) {
    this.failures.push({ method, path, status, body })
  }

  /** All recorded requests for a method/path, e.g. to assert on a payload. */
  sent(method: string, path: string | RegExp) {
    return this.requests.filter(r => r.method === method && (typeof path === 'string' ? r.path === path : path.test(r.path)))
  }

  async install(page: Page) {
    await page.route(/\/api\/v1\//, route => this.handle(route))
  }

  /** Invented weather: the wind turns from southwest to west and gets stronger with the height and through the day. */
  private flightWeather(key: string, query: URLSearchParams, body: any): any {
    const on = (kind: string) => this.state.flightPrep.interfaces.find(item => item.kind === kind)!.enabled
    const HOUR = 3_600_000
    const now = Math.floor((this.state.flightPrep.now ?? Date.now()) / HOUR) * HOUR
    const iso = (time: number) => new Date(time).toISOString().replace('.000Z', 'Z')
    const heights = [0, 1000, 1500, 2000, 3000]
    const infos = { ICON_D2: { model: 'ICON_D2', run: iso(now - 3 * HOUR), outdated: false, loadedAt: iso(now - HOUR) }, ICON_EU: { model: 'ICON_EU', run: iso(now - 6 * HOUR), outdated: false, loadedAt: iso(now - HOUR) } }
    const choice = query.get('model') ?? body?.model ?? 'AUTO'
    const steps = Array.from({ length: 73 }, (_, index) => index).filter(index => choice === 'ICON_D2' ? index <= 45 : index <= 45 || choice === 'ICON_EU' || (index + 6) <= 78)
      .map(index => ({ at: iso(now + index * HOUR), model: choice === 'ICON_EU' || index > 45 ? 'ICON_EU' as const : 'ICON_D2' as const }))
    const windAt = (at: string, height: number, lon = 9) => {
      const hour = (Date.parse(at) - now) / HOUR
      return { from: Math.round(225 + height / 100 + lon + hour % 24), speed: Math.round((6 + height / 150 + hour % 24 / 4) * 10) / 10 }
    }
    const used = (models: ('ICON_D2' | 'ICON_EU')[]) => [...new Set(models)].map(model => infos[model])
    switch (key) {
      case 'GET /flight-preparation/forecast':
        return on('OPEN_METEO') ? { problem: null, runs: choice === 'AUTO' ? [infos.ICON_D2, infos.ICON_EU] : [infos[choice as 'ICON_D2']], steps, heights } : { problem: 'OFF', runs: [], steps: [], heights }
      case 'GET /flight-preparation/forecast/wind': {
        const at = query.get('at')!
        const model = steps.find(step => step.at === at)?.model ?? 'ICON_EU'
        const [west, south, east, north] = query.get('bbox')!.split(',').map(Number) as [number, number, number, number]
        const points = []
        for (let lat = Math.ceil(south * 2) / 2; lat <= north; lat += 0.5) {
          for (let lon = Math.ceil(west / 0.75) * 0.75; lon <= east; lon += 0.75) points.push({ lon, lat, model, winds: heights.map(height => windAt(at, height, lon)) })
        }
        return { problem: null, at, runs: used([model]), points, incomplete: false }
      }
      case 'GET /flight-preparation/forecast/point': {
        const hours = steps.map(({ at, model }) => {
          const warm = Math.max(0, Math.sin((new Date(at).getUTCHours() - 6) / 12 * Math.PI)) * 8
          const profile = [360, 580, 800, 1030, 1500, 1980, 3030, 4220, 5580].map(height => ({ height, temperature: Math.round((8 + warm - height * 0.007) * 10) / 10, dewPoint: Math.round((6 - height * 0.009) * 10) / 10, wind: windAt(at, height) }))
          return { at, model, temperature: 8 + Math.round(warm * 10) / 10, dewPoint: 6, cloudBase: Math.round((2 + warm) * 12.5) * 10, wind: windAt(at, 0), gusts: 14, clouds: 40, lowClouds: 30, midClouds: 10, highClouds: 0, precipitation: 0, cape: 50,
            winds: heights.map(height => windAt(at, height)), profile }
        })
        return { problem: null, lon: Number(query.get('lon')), lat: Number(query.get('lat')), elevation: 240, runs: used(steps.map(step => step.model)), hours }
      }
      case 'GET /flight-preparation/thermals': return thermalTimeline(now, on('DWD'))
      case 'GET /flight-preparation/thermals/point': return thermalPoint(now, on('DWD'), Number(query.get('lon')), Number(query.get('lat')))
      case 'GET /flight-preparation/thermals/tile': return new RawResponse('image/png', thermalTile(query))
      case 'POST /flight-preparation/forecast/route': {
        const legs = body.legs.map(({ altitude, at }: any) => {
          const step = steps.reduce((best, other) => Math.abs(Date.parse(other.at) - Date.parse(at)) < Math.abs(Date.parse(best.at) - Date.parse(at)) ? other : best)
          return altitude === null ? { wind: null, reason: 'NO_ALTITUDE', model: null, at: null } : { wind: windAt(step.at, altitude), reason: null, model: step.model, at: step.at }
        })
        return { problem: null, runs: used(legs.filter((leg: any) => leg.wind).map((leg: any) => leg.model)), legs }
      }
      case 'GET /flight-preparation/airport-weather': {
        const observed = now - 10 * 60_000
        const stamp = (time: number) => `${new Date(time).toISOString().slice(8, 10)}${new Date(time).toISOString().slice(11, 13)}`
        return on('AVIATION_WEATHER') ? { problem: null, loadedAt: iso(now), airports: [{ icao: 'EDYY', name: 'Musterstadt', distanceKm: 34,
          metar: { report: `METAR EDYY ${stamp(observed)}50Z 24008KT 9999 SCT035 14/06 Q1018`, observedAt: iso(observed), qnh: 1018, outdated: false },
          taf: { report: `TAF EDYY ${stamp(now)}00Z ${stamp(now + HOUR)}/${stamp(now + 25 * HOUR)} 24010KT 9999 SCT040`, validFrom: iso(now + HOUR), validUntil: iso(now + 25 * HOUR) } }] } : { problem: 'OFF', loadedAt: null, airports: [] }
      }
    }
    return null
  }

  private flightPreparation(key: string, query: URLSearchParams, body: any): any {
    const prep = this.state.flightPrep
    const mayManage = !!ROLES[this.caller]?.includes('ROLE_ADMIN')
    const of = (kind: string) => prep.interfaces.find(item => item.kind === kind)!
    const addressOf = (kind: string) => of(kind).enabled ? of(kind).address : null
    const layer = (features: any[]) => ({ type: 'FeatureCollection', features: of('OPENAIP').enabled ? features : [], truncated: false })
    if (key === 'GET /flight-preparation/map') {
      return { baseMap: addressOf('BASE_MAP'), terrain: addressOf('TERRAIN'), aipLink: addressOf('AIP_LINK'), aviation: { enabled: of('OPENAIP').enabled, loadedAt: of('OPENAIP').dataLoadedAt, outdated: prep.outdated } }
    }
    if (key === 'GET /flight-preparation/airspaces') return layer(prep.airspaces.filter(item => query.get('groups')?.split(',').includes(item.properties.group)))
    if (key === 'GET /flight-preparation/airfields') return layer(prep.airfields)
    if (key === 'GET /flight-preparation/reporting-points') return layer(prep.reportingPoints)
    if (key === 'GET /flight-preparation/search') {
      const wanted = query.get('query')!.toLowerCase()
      return [...prep.airfields.map(item => ({ kind: 'AIRFIELD', item, detail: item.properties.icao })), ...prep.reportingPoints.map(item => ({ kind: 'REPORTING_POINT', item, detail: item.properties.airfields }))]
        .filter(({ item, detail }) => `${item.properties.name} ${detail}`.toLowerCase().includes(wanted))
        .map(({ kind, item, detail }) => ({ kind, id: item.id, name: item.properties.name, detail, country: 'DE', lon: item.geometry.coordinates[0], lat: item.geometry.coordinates[1] }))
    }
    if (key === 'POST /flight-preparation/airspace-check') {
      // every leg meets the control zone in its second half, with an altitude it passes the one above
      const [tma, ctr] = [prep.airspaces[0]!.properties, prep.airspaces[1]!.properties]
      return { available: of('OPENAIP').enabled, loadedAt: of('OPENAIP').dataLoadedAt, legs: body.legs.map(({ altitude }: any) => ({ truncated: false, crossings: [
        { airspace: ctr, relation: altitude === null ? 'UNKNOWN' : altitude > 1100 ? 'ABOVE' : 'INSIDE', sections: [{ from: 0.5, to: 1 }], distanceKm: 0 },
        { airspace: tma, relation: altitude === null ? 'UNKNOWN' : 'BELOW', sections: [{ from: 0, to: 1 }], distanceKm: 0 }] })) }
    }
    const weather = this.flightWeather(key, query, body)
    if (weather) return weather
    // an aircraft of the club is in the list as soon as it is one of the equipment
    const equipment: any[] = this.state.aircraft.filter((item: any) => item.category === 'AIRCRAFT')
    const nameOf = (aircraftId: string | null) => equipment.filter(item => item.id === aircraftId).map(({ type, registration }) => ({ type, registration }))[0]
    const aircraftList = () => [...prep.aircraft.map((item: any) => ({ aircraftId: null, ballast: null, ...item, ...nameOf(item.aircraftId) })),
      ...equipment.filter(({ id }) => !prep.aircraft.some((known: any) => known.aircraftId === id)).map(({ id }) => ({ id: null, aircraftId: id, version: null, ...nameOf(id),
        glideRatio: null, glideSpeed: null, minSink: null, minSinkSpeed: null, climb: null, climbSpeed: null, cruiseSpeed: null, deviations: [], ballast: null }))]
    const ofClub = key.match(/^PUT \/flight-preparation\/club-aircraft\/([^/]+)$/)?.[1]
    if (ofClub) {
      const known = prep.aircraft.find((item: any) => item.aircraftId === ofClub)
      if (known) Object.assign(known, body, { version: body.version + 1 })
      else (prep.aircraft as any[]).push({ ...body, id: `f${prep.aircraft.length + 1}`, aircraftId: ofClub, version: 0 })
      return aircraftList()
    }
    const record = key.match(/^(GET|PUT|DELETE|POST) \/flight-preparation\/(aircraft|routes)(?:\/([^/]+))?$/)
    if (record?.[2] === 'aircraft') {
      const [, method, , id] = record
      if (method !== 'GET' && !mayManage) return new HttpError(403)
      if (method === 'POST') prep.aircraft.push({ ...body, id: `f${prep.aircraft.length + 1}`, version: 0 })
      if (method === 'PUT') Object.assign(prep.aircraft.find(item => item.id === id), body, { version: body.version + 1 })
      if (method === 'DELETE') prep.aircraft = prep.aircraft.filter(item => item.id !== id)
      return aircraftList()
    }
    if (record) {
      const [, method, , id] = record
      const detail = (route: typeof prep.routes[number]) => ({ version: route.version, content: route.content, route: summary(route) })
      const summary = (route: typeof prep.routes[number]) => ({ id: route.id, name: route.name, shared: route.shared, mine: route.owner === this.caller, deletable: route.owner === this.caller || (route.shared && mayManage),
        owner: route.owner === this.caller ? null : route.ownerName, updatedAt: '2026-12-01T10:00:00Z', points: route.content.points.map((point: any) => point.name) })
      const visible = prep.routes.filter(route => route.shared || route.owner === this.caller)
      if (method === 'GET' && !id) return visible.map(summary)
      if (method === 'POST') {
        const route = { id: `route${prep.routes.length + 1}`, owner: this.caller, ownerName: '', name: body.name, shared: body.shared, version: 0, content: body.content }
        prep.routes.push(route)
        return detail(route)
      }
      const route = visible.find(item => item.id === id)
      if (!route) return new HttpError(404)
      if (method === 'PUT') {
        if (body.version !== route.version) return new HttpError(409)
        Object.assign(route, { name: body.name, shared: body.shared, content: body.content, version: route.version + 1 })
      }
      if (method === 'DELETE') prep.routes = prep.routes.filter(item => item !== route)
      return method === 'DELETE' ? null : detail(route)
    }
    const settings = { interfaces: prep.interfaces, encryptionAvailable: true }
    if (key === 'GET /flight-preparation/settings') return settings
    const match = key.match(/^(PUT|DELETE|POST) \/flight-preparation\/settings\/([A-Z_]+)(\/key|\/check)?$/)
    if (!match) return new HttpError(key === 'POST /flight-preparation/settings/aviation-data' ? 409 : 404)
    const item = of(match[2]!)
    if (match[3] === '/check') return { error: null }
    if (match[3] === '/key') item.keySet = false
    else if (match[1] === 'DELETE') Object.assign(item, { address: item.defaultAddress, enabled: true })
    else {
      if (!/^https:/.test(body.address)) return new HttpError(400)
      if (item.keySet && !body.apiKey && body.address !== item.address) return new HttpError(428)
      Object.assign(item, { address: body.address, enabled: body.enabled, keySet: item.keySet || !!body.apiKey })
    }
    return settings
  }

  private async handle(route: Route) {
    const request = route.request()
    const headers = {
      'access-control-allow-origin': '*',
      'access-control-allow-headers': '*',
      'access-control-allow-methods': '*',
    }
    if (request.method() === 'OPTIONS') {
      return route.fulfill({ status: 204, headers })
    }

    const url = new URL(request.url())
    const path = url.pathname.replace(/^.*\/api\/v1/, '')
    let body: any = null
    try {
      body = request.postDataJSON()
    } catch {
      body = request.postData()
    }
    this.requests.push({ method: request.method(), path, query: url.searchParams, body })

    const failure = this.failures.find(f => f.method === request.method() && f.path.test(path))
    if (failure) {
      return route.fulfill({ status: failure.status, headers, json: failure.body })
    }

    // who is calling, from the token of sessionFor (token-<role>) or of a kiosk sign in (kiosk-<role>)
    const authorization = request.headers()['authorization'] ?? ''
    const kiosk = authorization.startsWith('Bearer kiosk-')
    const token = authorization.replace(/^Bearer (token|kiosk)-/, '').split('.')[0]
    this.caller = token ? `${token}@example.org` : ''
    this.kiosk = kiosk
    this.language = (request.headers()['accept-language'] ?? '').split(/[-,;]/)[0]!.trim().toLowerCase()
    // like the backend: kiosk sessions reach only maintenance, operations and their trophies
    if (kiosk && !/^\/(maintenance|operations|achievements|auth|tenant|public)(\/|$)/.test(path)) {
      return route.fulfill({ status: 403, headers, json: { error: 'Forbidden' } })
    }
    const answer = this.respond(request.method(), path, url.searchParams, body)
    if (answer === undefined) {
      return route.fulfill({ status: 404, headers, json: { message: `Kein Mock für ${request.method()} ${path}` } })
    }
    if (answer instanceof HttpError) {
      return route.fulfill({ status: answer.status, headers, json: { message: answer.message } })
    }
    if (answer instanceof RawResponse) {
      return route.fulfill({ status: 200, headers, contentType: answer.contentType, body: answer.body })
    }
    if (answer?.type === 'Bearer') {
      answer.token = withClub(answer.token.split('.')[0], this.state.currentClub)
    }
    return route.fulfill({ status: answer === null ? 204 : 200, headers, json: answer === null ? undefined : answer })
  }

  private organizes(event: any) {
    return event.organizers.some((person: any) => `${person.id.slice(2)}@example.org` === this.caller)
  }

  private activitySummary(event: any) {
    const { id, kind, name, startsAt, endsAt, location, status } = event
    const own = this.ownRegistration(event)
    return { id, kind, name, startsAt, endsAt, location, status, type: this.state.eventTypes.find(type => type.id === event.typeId) ?? null, cancelled: !!event.cancelledAt, ownStatus: own?.status ?? null, organizes: this.organizes(event) }
  }

  private ownRegistration(event: any) {
    const member = this.state.participants.find(person => person.email === this.caller)
    return event.registrations.find((registration: any) => registration.participantId === member?.id)
  }

  /** An activity: answers of the members, organizers and the board with its tasks. */
  private activity(event: any, method: string, [action, id, step]: string[], query: URLSearchParams, body: any, manages: boolean): any {
    const s = this.state
    const now = () => new Date().toISOString()
    const runs = manages || this.organizes(event)
    const taking = (without?: any) => event.registrations.filter((other: any) => other !== without && other.status === 'ACCEPTED').reduce((sum: number, other: any) => sum + 1 + other.companions, 0)
    const count = (status: string) => event.registrations.filter((registration: any) => registration.status === status).length
    const detail = () => {
      const own = this.ownRegistration(event)
      const { id, kind, name, startsAt, endsAt, location, status } = event
      return { id, kind, name, startsAt, endsAt, location, status, joinFromList: false, participation: null, management: null, activity: {
        type: this.activitySummary(event).type, description: event.description, cancelledAt: event.cancelledAt, organizers: event.organizers, selfRegistration: event.selfRegistration, registrationUntil: event.registrationUntil,
        maxParticipants: event.maxParticipants, accepted: count('ACCEPTED'), maybe: count('MAYBE'), companions: taking() - count('ACCEPTED'), registrationOpen: !event.cancelledAt && status !== 'ENDED',
        namesVisible: runs || own?.status === 'ACCEPTED', own: own ? { status: own.status, companions: own.companions, invited: own.invited } : null,
        management: runs ? { version: event.version, deletionDate: null, memberStatuses: s.memberStatuses.map(status => status.name) } : null } }
    }
    const set = (registration: any) => {
      if (registration.status !== 'ACCEPTED' || !event.maxParticipants || taking(registration) + 1 + registration.companions <= event.maxParticipants) return true
      return false
    }
    if (!action && method === 'GET') return detail()
    if (action === 'registrations' && id === 'me') {
      const own = this.ownRegistration(event)
      if (event.cancelledAt) return new HttpError(409)
      if (method === 'DELETE') {
        event.registrations = event.registrations.filter((other: any) => other !== own)
        return detail()
      }
      if (!own && !event.selfRegistration) return new HttpError(403)
      const member = s.participants.find(person => person.email === this.caller)!
      const changed = { id: own?.id ?? `reg${event.registrations.length + 1}`, participantId: member.id, name: `${member.lastname}, ${member.firstname}`, invited: !!own?.invited, reachable: true, ...body, answeredAt: now() }
      if (!set(changed) && !(own && taking(own) + 1 + changed.companions <= event.maxParticipants)) return new HttpError(409)
      event.registrations = [...event.registrations.filter((other: any) => other !== own), changed]
      return detail()
    }
    const names = () => event.registrations.filter((registration: any) => runs || registration.status === 'ACCEPTED')
      .map(({ participantId: _, ...registration }: any) => runs ? registration : { ...registration, invited: null, answeredAt: null, reachable: null })
    if (action === 'registrations' && method === 'GET') return detail().activity.namesVisible ? names() : new HttpError(403)
    if (!runs) return new HttpError(403)
    const add = (participantId: string, values: any) => {
      const member = s.participants.find(person => person.id === participantId)!
      event.registrations.push({ id: `reg${event.registrations.length + 1}`, participantId, name: `${member.lastname}, ${member.firstname}`, companions: 0, invited: false, answeredAt: null, reachable: participantId !== 'p4', ...values })
    }
    const registered = (participantId: string) => event.registrations.some((registration: any) => registration.participantId === participantId)
    if (action === 'invitations') {
      const invited = s.participants.filter(person => !registered(person.id) && (body.everybody || body.participantIds?.includes(person.id) || body.memberStatuses?.includes(person.memberStatus)))
      invited.forEach(person => add(person.id, { status: 'INVITED', invited: true }))
      return { invited: invited.length, unreachable: invited.filter(person => person.id === 'p4').length }
    }
    if (action === 'registrations') {
      if (method === 'POST') add(body.participantId, { status: 'ACCEPTED', companions: body.companions ?? 0, answeredAt: now() })
      if (method === 'PUT') Object.assign(event.registrations.find((registration: any) => registration.id === id), body, { answeredAt: now() })
      if (method === 'DELETE') event.registrations = event.registrations.filter((registration: any) => registration.id !== id)
      return names()
    }
    if (action === 'members') {
      const search = (query.get('search') ?? '').toLowerCase()
      return s.participants.filter(person => person.fullname.toLowerCase().includes(search))
        .map(person => ({ id: person.id, name: `${person.lastname}, ${person.firstname}`, memberStatus: manages ? person.memberStatus : null, present: registered(person.id) }))
    }
    const accounts = [{ id: 'u-ben', name: 'Becker, Ben' }, { id: 'u-user', name: 'User, Uta' }]
    if (action === 'organizer-candidates') return manages ? accounts : new HttpError(403)
    if (action === 'organizers') {
      if (!manages) return new HttpError(403)
      event.organizers = accounts.filter(person => body.userIds.includes(person.id))
      return detail()
    }
    if (action === 'cancel') {
      event.cancelledAt = now()
      return detail()
    }
    if (action === 'task-templates') return s.eventTemplates.filter(template => !template.types.length || template.types.some((type: any) => type.id === event.typeId))
    if (action === 'import-templates') {
      for (const templateId of body.templateIds) {
        const template = s.eventTemplates.find(candidate => candidate.id === templateId)
        this.activity(event, 'POST', ['tasks'], query, { title: template.title, description: template.description, checklist: template.checklist, taskCategoryId: template.taskCategory?.id, assigneeIds: [] }, manages)
        Object.assign(event.tasks.at(-1), { templateId, fromTemplate: true })
      }
      return { created: body.templateIds.length }
    }
    if (action === 'tasks') {
      const actor = { id: `u-${this.caller.split('@')[0]}`, name: accounts.find(person => `${person.id.slice(2)}@example.org` === this.caller)?.name ?? this.caller }
      const summary = ({ checklist, notes, history: _, ...task }: any) => ({ ...task, checklistTotal: checklist.length, checklistDone: checklist.filter((item: any) => item.done).length, noteCount: notes.length })
      if (method === 'GET' && !id) return event.tasks.map(summary)
      const fields = () => ({ title: body.title, description: body.description ?? null, durationMinutes: body.durationMinutes ?? null, deadline: body.deadline ?? null, documents: body.documents ?? [],
        taskCategory: s.eventTaskCategories.find(category => category.id === body.taskCategoryId) ?? null, assignees: event.organizers.filter((person: any) => body.assigneeIds?.includes(person.id)),
        prerequisites: event.tasks.filter((other: any) => body.prerequisiteIds?.includes(other.id)).map(({ id, title, status }: any) => ({ id, title, status })),
        checklist: (body.checklist ?? []).map((text: string, position: number) => ({ id: `step${position}`, text, done: false })) })
      if (method === 'POST' && !id) {
        event.tasks.push({ id: `et-task${event.tasks.length + 1}`, aircraftId: null, aircraftLabel: null, workshopId: null, templateId: null, level: null, status: 'OPEN', fromTemplate: false, defect: null, doneBy: null, doneAt: null,
          signedBy: null, signedAt: null, templateDocuments: [], materials: [], notes: [], history: [{ id: 'h1', action: 'CREATED', actor, createdAt: now() }], ...fields() })
        return event.tasks.at(-1)
      }
      const task = event.tasks.find((candidate: any) => candidate.id === id)
      if (!task) return new HttpError(404)
      if (method === 'DELETE') {
        event.tasks.splice(event.tasks.indexOf(task), 1)
        return null
      }
      const status = step === 'status' ? body.status : ({ start: 'IN_PROGRESS', reset: 'OPEN', finish: 'DONE', reopen: 'IN_PROGRESS' } as Record<string, string>)[step!]
      if (status) {
        Object.assign(task, { status, doneBy: status === 'DONE' ? actor : null, doneAt: status === 'DONE' ? now() : null })
        if (status === 'DONE') for (const item of task.checklist) item.done = true
      }
      else if (method === 'PUT') Object.assign(task, fields())
      return task
    }
    if (method === 'DELETE') {
      if (!manages) return new HttpError(403)
      s.events.splice(s.events.indexOf(event), 1)
      return null
    }
    if (body.version !== event.version) return new HttpError(409)
    Object.assign(event, body, { version: event.version + 1 })
    return detail()
  }

  /** The motions of an event; a file is a text kept as it was sent, under `file.data`. */
  private motions(event: any, method: string, [id, action]: string[], body: any, manages: boolean): any {
    const motions: any[] = event.motions ??= []
    const motion = motions.find(candidate => candidate.id === id)
    if (id && !motion) return new HttpError(404)
    if (method === 'GET' && action === 'file') return motion.file ? new RawResponse(motion.file.contentType, motion.file.data) : new HttpError(404)
    if (!manages) return new HttpError(403)
    if (event.status === 'ENDED' || (event.polls ?? []).some((poll: any) => poll.motionId === id && poll.status !== 'DRAFT')) return new HttpError(409)
    if (action === 'file' && method === 'DELETE') motion.file = null
    else if (action === 'file') {
      const name = /filename="([^"]+)"/.exec(String(body))?.[1] ?? null
      motion.file = { name, contentType: 'application/pdf', size: String(body).length, data: String(body) }
    } else if (method === 'DELETE') {
      motions.splice(motions.indexOf(motion), 1)
      for (const poll of event.polls ?? []) if (poll.motionId === id) poll.motionId = null
    } else {
      const movers = body.movers.map((mover: any) => ({ participantId: mover.participantId,
        name: mover.participantId ? this.state.participants.find(person => person.id === mover.participantId)?.fullname ?? '?' : mover.name }))
      const fields = { title: body.title, description: body.description, url: body.url, movers }
      if (motion) Object.assign(motion, fields, { version: motion.version + 1 })
      else motions.push({ id: `motion${motions.length + 1}`, position: motions.length, version: 0, file: null, ...fields })
    }
    return this.polls(event, 'GET', [], null, manages)
  }

  /** The polls of an event: `votes` maps "<attendee>" to the options chosen, `external` the counts by hand. */
  private polls(event: any, method: string, [id, action]: string[], body: any, manages: boolean): any {
    const polls: any[] = event.polls ??= []
    const poll = polls.find(candidate => candidate.id === id)
    const attendees: any[] = event.attendees ?? []
    const me = attendees.find(attendee => attendee.name === this.caller)
    // the vote of the youth is kept under "youth"; whoever represents it is a member with the e-mail of the caller
    const representative = this.state.participants.find(person => person.id === event.youthRepresentative?.id)
    const forYouth = !!me && representative?.email === this.caller
    const now = () => new Date().toISOString()
    const here = (selfJoined: boolean) => attendees.filter(attendee => !attendee.leftAt && attendee.selfJoined === selfJoined)
    const motions: any[] = event.motions ??= []
    const answer = () => ({ serverTime: now(), motions: motions.map(motion => ({ ...motion, locked: polls.some(candidate => candidate.motionId === motion.id && candidate.status !== 'DRAFT') })),
      polls: polls.filter(candidate => manages || candidate.status !== 'DRAFT').map(({ votes, external, limit, exclusions, version, ...shown }) => {
      const ballots = Object.values(votes) as string[][]
      const known = shown.status === 'CLOSED' && (!limit || external)
      const counts = shown.options.map((option: any) => ({ optionId: option.id, votes: ballots.filter(chosen => chosen.includes(option.id)).length + (external?.[option.id] ?? 0),
        externalVotes: shown.type === 'PUBLIC' && external ? external[option.id] : null }))
      const cast = ballots.length + (external?.ballots ?? 0)
      const abstentions = counts.find((_: any, index: number) => shown.options[index].kind === 'ABSTAIN')?.votes ?? 0
      return { ...shown,
        own: me && shown.status !== 'DRAFT' ? { blocked: shown.status !== 'OPEN' ? null : exclusions.includes(me.id) ? 'EXCLUDED' : me.leftAt ? 'LEFT' : !me.selfJoined ? 'OUTSIDE' : null,
          voted: !!votes[me.id], optionIds: shown.type === 'PUBLIC' ? votes[me.id] ?? [] : [] } : null,
        youth: forYouth && shown.youthVote && shown.status !== 'DRAFT' ? { blocked: shown.status !== 'OPEN' ? null : me.leftAt ? 'LEFT' : null, voted: !!votes.youth,
          optionIds: shown.type === 'PUBLIC' ? votes.youth ?? [] : [] } : null,
        result: known ? { entitled: here(true).length + limit, ballots: cast, percentBase: cast - abstentions, externalBallots: shown.type === 'PUBLIC' && external ? external.ballots : null, options: counts, establishedAt: now(), correctedAt: null } : null,
        management: manages ? { version, exclusions, voted: shown.status === 'OPEN' ? ballots.length : null, entitled: shown.status === 'OPEN' ? here(true).length : null,
          external: shown.status === 'DRAFT' ? null : shown.status === 'OPEN' ? here(false).length : limit, quorumVotes: null, quorumNeeded: null } : null }
    }) })
    if (method === 'GET') {
      if (action !== 'votes') return answer()
      return Object.entries(poll.votes).map(([attendee, optionIds]) => attendee === 'youth'
        ? { name: representative?.fullname ?? null, youth: true, optionIds }
        : { name: attendees.find(({ id }) => id === attendee).name, youth: false, optionIds })
    }
    if (id === 'order') {
      polls.sort((a, b) => body.pollIds.indexOf(a.id) - body.pollIds.indexOf(b.id))
      return answer()
    }
    if (id && !poll) return new HttpError(404)
    if (action === 'vote') {
      const key = body.youth ? 'youth' : me.id
      if (body.youth && !forYouth) return new HttpError(403)
      if (poll.status !== 'OPEN' || (poll.type === 'ANONYMOUS' && poll.votes[key])) return new HttpError(409)
      poll.votes[key] = body.optionIds
      return answer()
    }
    if (!action && method !== 'DELETE') {
      const { answers, abstention, ...fields } = body
      const options = [...(body.answerType === 'YES_NO' ? [['YES', null], ['NO', null]] : answers.map((label: string) => ['CUSTOM', label])), ...(abstention ? [['ABSTAIN', null]] : [])]
        .map(([kind, label], index) => ({ id: `o${index}`, kind, label }))
      const draft = { ...fields, options, version: (poll?.version ?? -1) + 1 }
      if (poll) Object.assign(poll, draft)
      else polls.push({ id: `poll${polls.length + 1}`, position: polls.length, status: 'DRAFT', openedAt: null, closesAt: null, closedAt: null, closeReason: null, votes: {}, external: null, limit: 0, exclusions: [], ...draft })
    }
    if (method === 'DELETE') polls.splice(polls.indexOf(poll), 1)
    if (action === 'exclusions') poll.exclusions = body.attendeeIds
    if (action === 'open') Object.assign(poll, { status: 'OPEN', youthVote: !!event.youthRepresentative, openedAt: now(), closesAt: poll.durationSeconds ? new Date(Date.now() + poll.durationSeconds * 1000).toISOString() : null })
    if (action === 'extend') poll.closesAt = new Date(Date.parse(poll.closesAt) + body.seconds * 1000).toISOString()
    if (action === 'close') Object.assign(poll, { status: 'CLOSED', closedAt: now(), closeReason: 'MANUAL', limit: here(false).length })
    if (action === 'external-votes') poll.external = { ballots: body.ballots, ...Object.fromEntries(body.counts.map((count: any) => [count.optionId, count.votes])) }
    return answer()
  }

  private platform(key: string, query: URLSearchParams, body: any): any {
    const s = this.state
    let m: RegExpMatchArray | null
    const clubs = () => ({
      creation: s.clubCreation,
      deletionGraceDays: 30,
      clubs: s.clubs.map(({ id, slug, name, shortName }) => ({
        id, slug, name, shortName, status: s.deletionDue[id] ? 'DELETION_PENDING' : s.disabledClubs.includes(id) ? 'DISABLED' : 'ACTIVE', deletionDueAt: s.deletionDue[id] ?? null, administered: !s.unadministeredClubs.includes(id), modules: s.modules,
      })),
    })
    const log = (action: string, clubName: string | null, details: string | null) =>
      s.platformLog.unshift({ id: `l${s.platformLog.length + 1}`, createdAt: '2026-12-14T10:00:00Z', action, actor: this.caller, clubName, details })
    if (key === 'GET /platform/tenants') return clubs()
    if (key === 'POST /platform/tenants') {
      if (s.clubs.some(club => club.name === body.name || club.slug === body.slug)) return new HttpError(409)
      const { modules: _modules, ...names } = body
      s.clubs.push({ id: `t${s.clubs.length + 1}`, ...names, vfLogin: false })
      s.unadministeredClubs.push(s.clubs.at(-1)!.id)
      log('CLUB_CREATED', body.name, body.slug)
      return clubs()
    }
    if ((m = key.match(/^PUT \/platform\/tenants\/([^/]+)$/))) {
      Object.assign(s.clubs.find(club => club.id === m![1])!, body)
      return clubs()
    }
    if ((m = key.match(/^PUT \/platform\/tenants\/([^/]+)\/status$/))) {
      s.disabledClubs = s.disabledClubs.filter(id => id !== m![1]).concat(body.active ? [] : [m[1]!])
      return clubs()
    }
    if ((m = key.match(/^(POST|DELETE) \/platform\/tenants\/([^/]+)\/deletion$/))) {
      if (m[1] === 'POST') s.deletionDue[m[2]!] = '2027-01-13T10:00:00Z'
      else delete s.deletionDue[m[2]!]
      return clubs()
    }
    if (/^POST \/platform\/tenants\/[^/]+\/administrator$/.test(key)) return { clubs: clubs(), invitation: { token: 'first', expiresAt: '2026-12-17T10:00:00Z' } }
    // every club uses the same modules here
    if (/^POST \/platform\/tenants\/[^/]+\/modules\/preview$/.test(key)) {
      return s.modules.includes('SCHEDULE') && !body.modules.includes('SCHEDULE') ? [{ permission: 'PERMISSION_SCHEDULE_MANAGE', members: 2 }] : []
    }
    if (/^PUT \/platform\/tenants\/[^/]+\/modules$/.test(key)) {
      s.modules = body.modules
      return clubs()
    }
    if ((m = key.match(/^POST \/platform\/tenants\/([^/]+)\/impersonate$/))) {
      s.currentClub = m[1]!
      s.clubWorker = this.caller.split('@')[0] as Role
      return { ...sessionFor('admin').user, username: this.caller, asClub: true, ...sessionFor('admin').session }
    }
    if (key === 'GET /platform/super-admins') return s.superAdmins
    if (key === 'POST /platform/super-admins') {
      const user = s.users.find(item => item.username === body.username)
      if (!user) return new HttpError(404)
      s.superAdmins.push({ id: user.id, username: user.username, name: user.fullname ?? user.username, adminAccess: false })
      return s.superAdmins
    }
    if ((m = key.match(/^DELETE \/platform\/super-admins\/([^/]+)$/))) {
      s.superAdmins = s.superAdmins.filter(admin => admin.id !== m![1])
      return s.superAdmins
    }
    if (key === 'GET /platform/audit-log') return page_(s.platformLog, query)
    return undefined
  }

  private respond(method: string, path: string, query: URLSearchParams, body: any): any {
    const s = this.state
    const key = `${method} ${path}`
    let m: RegExpMatchArray | null
    // like the backend: the default answer of a member is their override, else the one of their status ("I cannot" if unknown)
    const withDefault = (p: any) => {
      const status = s.memberStatuses.find(item => item.name.toLowerCase() === (p.memberStatus ?? '').trim().toLowerCase())
      return { ...p, defaultAvailability: p.availabilityOverride ?? (status?.defaultAvailable ? 'AVAILABLE' : 'UNAVAILABLE') }
    }

    // the security question belongs to the Vereinsflieger sign in
    const club = s.clubs.find(item => item.id === query.get('tenant'))
    if (key === 'GET /auth/login-options') {
      const vfLogin = s.clubs.length > 1 ? !!club?.vfLogin : s.vfLogin
      return { vfLogin, securityQuestion: vfLogin ? s.vfApiKey.securityQuestion : null, modules: s.clubs.length > 1 && !club ? null : s.modules }
    }
    if (key === 'GET /public/tenants') return s.clubs.length > 1 ? s.clubs : [{ ...s.clubs[0], vfLogin: s.vfLogin }]
    if (key === 'GET /tenant/current') return { primaryColor: 'teal', logo: false, favicon: false, brandingVersion: 0, ...s.clubs.find(item => item.id === s.currentClub), modules: s.modules }
    if (key === 'PUT /tenant/current') {
      const target = Object.assign(s.clubs.find(item => item.id === s.currentClub)!, body)
      return { logo: false, favicon: false, brandingVersion: 1, ...target, modules: s.modules }
    }
    // a club whose members sign in through Vereinsflieger is never opened by the session of another club
    if (key === 'GET /auth/tenants') {
      return s.clubs.map(({ vfLogin, ...item }) => ({ ...item, current: item.id === s.currentClub, open: item.id === s.currentClub || !vfLogin }))
    }
    if (key === 'GET /tenant/current/export') return new RawResponse('application/zip', 'PK mock')
    if (key === 'GET /tenant/current/audit-log') return page_(s.clubLog.filter(entry => query.get('requests') === 'true' || entry.action !== 'CLUB_REQUEST'), query)
    if (key === 'POST /platform/impersonation/stop') {
      if (!s.clubWorker) return new HttpError(403)
      const worker = sessionFor(s.clubWorker)
      s.clubWorker = null
      return { ...worker.user, ...worker.session }
    }
    // the platform, for super administrators only
    if (path.startsWith('/platform/')) {
      if (!ROLES[this.caller]?.includes('ROLE_SUPER_ADMIN')) return new HttpError(403)
      return this.platform(key, query, body)
    }
    if ((m = key.match(/^POST \/auth\/switch-tenant\/([^/]+)$/))) {
      const target = s.clubs.find(item => item.id === m![1])
      if (!target) return new HttpError(404)
      if (target.vfLogin) return new HttpError(409)
      s.currentClub = target.id
      const role = this.caller.split('@')[0] as Role
      return { ...sessionFor(role).user, ...sessionFor(role).session }
    }
    if (path.startsWith('/flight-preparation/')) return this.flightPreparation(key, query, body)
    // write only like the backend: the test sign in fails for the password 'wrong'; without security question 428
    if (key === 'GET /settings/whatsapp') return s.whatsapp
    if (key === 'PUT /settings/whatsapp') {
      s.whatsapp = { ...s.whatsapp, url: body.url, appUrl: body.appUrl, keySet: true }
      return s.whatsapp
    }
    if (key === 'DELETE /settings/whatsapp') {
      s.whatsapp = { ...s.whatsapp, url: null, appUrl: null, keySet: false }
      return s.whatsapp
    }
    if (key === 'GET /settings/vf-api-key') return s.vfApiKey
    if (key === 'PUT /settings/vf-api-key/security-question') {
      s.vfApiKey = { ...s.vfApiKey, securityQuestion: body.question, securityAnswer: body.answer }
      return s.vfApiKey
    }
    if (key === 'PUT /settings/vf-api-key') {
      if (!s.vfApiKey.securityQuestion || !s.vfApiKey.securityAnswer) return new HttpError(428)
      if (body.password === 'wrong') return new HttpError(400)
      s.vfApiKey = { ...s.vfApiKey, source: 'DATABASE', unreadable: false }
      s.vfLogin = true
      return s.vfApiKey
    }
    if (key === 'DELETE /settings/vf-api-key') {
      s.vfApiKey = { ...s.vfApiKey, source: 'NONE' }
      s.vfLogin = false
      return s.vfApiKey
    }
    if (key === 'POST /auth/signin') {
      const roles = ROLES[body.username]
      if (!roles || body.password === 'wrong') return new HttpError(401)
      if (s.clubs.length > 1) {
        const local = s.clubs.filter(item => !item.vfLogin)
        if (!club && local.length > 1) return { tenants: local.map(({ id, name, shortName }) => ({ id, name, shortName })) }
        s.currentClub = (club ?? local[0])!.id
      }
      return { id: `u-${body.username}`, username: body.username, roles, token: 'token', type: 'Bearer' }
    }
    // kiosk: PIN 123456 for every known user except nobody (no PIN set), 999999 stands for a locked account
    if (key === 'POST /auth/kiosk/signin') {
      if (body.pin === '999999') return new HttpError(429)
      if (!ROLES[body.username] || body.username === 'nobody@example.org' || body.pin !== '123456') return new HttpError(401)
      const role = body.username.split('@')[0]
      return { id: `u-${role}`, username: body.username, roles: ['ROLE_USER'], permissions: [], kiosk: true, token: `kiosk-${role}`, type: 'Bearer' }
    }
    // admin sign in: code 123456, the password "wrong" is refused; link "setup" sets up an access, others are invalid
    if (key === 'POST /auth/admin/signin') {
      if (!ROLES[body.username]?.includes('ROLE_ADMIN') || body.password === 'wrong' || body.totp !== '123456') return new HttpError(401)
      return { id: 'u-admin', username: body.username, roles: ROLES[body.username], permissions: [], token: 'token-admin', type: 'Bearer' }
    }
    const enrolment = { enrolment: 'v1:enrolment', secret: 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567', uri: 'otpauth://totp/App:admin?secret=ABCDEFGHIJKLMNOPQRSTUVWXYZ234567' }
    if (key === 'POST /auth/admin/setup/check') {
      if (body.token !== 'setup') return new HttpError(404)
      return { username: 'admin@example.org', reset: false, changeable: true, enrolment }
    }
    if (key === 'POST /auth/admin/setup') {
      if (body.totp !== '123456') return new HttpError(400)
      return { id: 'u-admin', username: 'admin@example.org', roles: ['ROLE_ADMIN'], permissions: [], token: 'token-admin', type: 'Bearer' }
    }
    if (key === 'GET /user/me/admin-access') return { eligible: true, configured: s.adminAccess, passwordRequired: false, encryptionAvailable: true }
    if (key === 'POST /user/me/admin-access/enrolment') return enrolment
    if (key === 'PUT /user/me/admin-access') {
      if (body.totp !== '123456') return new HttpError(400)
      s.adminAccess = true
      return { eligible: true, configured: true, passwordRequired: false, encryptionAvailable: true }
    }
    if (/^\/user\/[^/]+\/admin-invitation$/.test(path) && method === 'POST') return { token: 'setup', expiresAt: '2026-12-15T10:00:00Z' }
    if (key === 'POST /auth/signup') return { message: 'ok' }

    // participants
    if ((m = path.match(/^\/participant\/fetchByMail\/(.+)$/))) {
      const mail = decodeURIComponent(m[1]!)
      const found = s.participants.find(p => p.email === mail) ?? (mail === 'nobody@example.org' ? null : s.participants[0])
      return found ? withDefault(found) : null
    }
    if (key === 'GET /participant/list') return s.participants.map(withDefault)
    if (key === 'GET /participant/page') {
      const search = (query.get('search') ?? '').toLowerCase()
      const [sort = 'lastname', direction] = (query.get('sort') ?? '').split(',')
      const items = s.participants
        .filter(p => `${p.firstname} ${p.lastname} ${p.email}`.toLowerCase().includes(search))
        // hideStatus (repeated, ignoring case) and hideNoStatus like the backend
        .filter(p => !query.getAll('hideStatus').some(status => status.trim().toLowerCase() === (p.memberStatus ?? '').trim().toLowerCase()))
        .filter(p => query.get('hideNoStatus') !== 'true' || (p.memberStatus ?? '').trim() !== '')
        .sort((a: any, b: any) => String(a[sort]).localeCompare(String(b[sort])) * (direction === 'desc' ? -1 : 1))
      return page_(items.map(withDefault), query)
    }
    if (key === 'POST /participant/save') {
      const saved = { ...(typeof body === 'string' ? JSON.parse(body) : body) }
      const index = s.participants.findIndex(p => p.id === saved.id)
      if (index >= 0) s.participants[index] = saved
      else s.participants.push({ ...saved, id: `p${Date.now()}` })
      return saved
    }
    if ((m = path.match(/^\/participant\/delete\/(.+)$/)) && method === 'DELETE') {
      s.participants = s.participants.filter(p => p.id !== m![1])
      return null
    }
    if (key === 'GET /participant/service-range/defaults') {
      const value = (settingKey: string) => s.commonSettings.find((setting: any) => setting.settingKey === settingKey)?.settingValue
      return { minAssignments: Number(value('default_min_assignments') ?? 2), maxAssignments: value('default_max_assignments') ? Number(value('default_max_assignments')) : null }
    }
    if (key === 'PUT /participant/service-range') {
      // the range of one service for every member with it, like the backend
      let updated = 0
      for (const participant of s.participants) {
        for (const ps of participant.participantServices) {
          if (ps.service.id === body.serviceId) {
            Object.assign(ps, { minAssignments: body.minAssignments, maxAssignments: body.maxAssignments })
            updated++
          }
        }
      }
      return { updated }
    }
    if (key === 'POST /participant/import') return s.importDiff
    if (key === 'POST /participant/import/accept') {
      let created = 0
      let updated = 0
      for (const entry of body.participants) {
        const services = s.services.filter(service => entry.serviceIds.includes(service.id))
        const existing = s.participants.find(p => p.email === entry.email)
        const fields = { firstname: entry.firstname, lastname: entry.lastname, dateOfBirth: entry.dateOfBirth,
          participantServices: services.map(service => ({ service, minAssignments: 2, maxAssignments: 5 as number | null })), services,
          ...(entry.memberStatus ? { memberStatus: entry.memberStatus } : {}) }
        if (existing) {
          Object.assign(existing, fields)
          updated++
        } else {
          s.participants.push({ id: `p${Date.now()}-${created}`, fullname: `${entry.firstname} ${entry.lastname}`, email: entry.email,
            memberStatus: entry.memberStatus ?? null, availabilityOverride: null, registrationKey: 'KEY', ...fields })
          created++
        }
      }
      return { created, updated, usersCreated: created + (body.userEmails?.length ?? 0) }
    }
    // events: rules as in the backend, members see every one, but no management data
    if (path.startsWith('/events')) {
      const manages = (ROLES[this.caller] ?? []).includes('ROLE_ADMIN')
      if (path === '/events/types') {
        if (method === 'PUT') s.eventTypes = body.types.map((type: any, index: number) => ({ id: type.id ?? `et-new${index}`, name: type.name }))
        return s.eventTypes
      }
      if (key === 'GET /events/task-categories') return s.eventTaskCategories
      if (key === 'GET /events/task-templates') return s.eventTemplates
      if (path === '/events/settings') {
        if (!manages) return new HttpError(403)
        if (method === 'PUT') s.eventSettings = { ...body }
        const { votingStatuses, ...settings } = s.eventSettings
        return { ...settings, votes: votingStatuses.length ? 2 : 0, withoutEntryDate: [],
          statuses: s.memberStatuses.map(status => ({ name: status.name, members: 1, voting: votingStatuses.includes(status.name) })) }
      }
      // signals only without end; the pages fall back to asking every ten seconds
      if (/\/stream$/.test(path)) return new HttpError(503)
      if (key === 'GET /events/join') return { privacyUrl: s.eventSettings.privacyUrl }
      const now = () => new Date().toISOString()
      const isHere = (attendee: any) => !attendee.leftAt
      const answer = ({ id, name, startsAt, endsAt, location, status, attendees = [], youthRepresentative, polls: _, ...management }: any, detail = true) => ({
        id, kind: 'MEETING', type: null, cancelled: false, ownStatus: null, organizes: false, name, startsAt, endsAt, location, status,
        ...(detail && { activity: null, joinFromList: management.joinMode === 'LIST', participation: attendees.filter((attendee: any) => attendee.name === this.caller).map((attendee: any) => ({
          joinedAt: attendee.joinedAt, leftAt: attendee.leftAt, description: management.description, present: attendees.filter(isHere).length, votingReason: attendee.votingReason,
          eligibleFrom: null, youthVote: 'JOINT', youthRepresentative: youthRepresentative?.name ?? null, representsYouth: false }))[0] ?? null }),
        ...(detail && { management: manages ? { votes: 2, quorum: management.quorumType ? 1 : null,
          protocolSavedAt: null, protocolWaivedAt: null, ...management, deletionDate: status === 'RUNNING' || !s.eventSettings.retentionDays ? null : '2027-06-03',
          noVotingStatus: !s.eventSettings.votingStatuses.length, noPrivacyUrl: !s.eventSettings.privacyUrl } : null }),
      })
      const visible = s.events
      if (key === 'GET /events') return visible.map(event => event.kind === 'ACTIVITY' ? this.activitySummary(event) : answer(event, false)).sort((a, b) => a.startsAt.localeCompare(b.startsAt))
      const join = (event: any) => {
        if (event.status !== 'RUNNING') return new HttpError(409)
        event.attendees ??= []
        const there = event.attendees.find((attendee: any) => attendee.name === this.caller)
        if (there) Object.assign(there, { leftAt: null, selfJoined: true })
        else event.attendees.push({ id: `att${event.attendees.length + 1}`, name: this.caller, memberStatus: 'Aktiv', votingReason: 'ELIGIBLE', eligibleFrom: null, joinedAt: now(), leftAt: null, selfJoined: true, addedBy: null, representsYouth: false })
        return answer(event)
      }
      if (key === 'POST /events/join') {
        const found = s.events.find(event => event.joinCode === body.code.replace(/[\s-]/g, '').toUpperCase())
        return found ? join(found) : new HttpError(404)
      }
      const activity = s.events.find(candidate => candidate.kind === 'ACTIVITY' && candidate.id === path.split('/')[2])
      if (activity) return this.activity(activity, method, path.split('/').slice(3), query, body, manages)
      if (method !== 'GET' && !manages && !/\/(join|leave|vote)$/.test(path)) return new HttpError(403)
      if (key === 'POST /events' && body.kind === 'ACTIVITY') {
        s.events.push({ ...body, id: `ev${s.events.length + 1}`, version: 0, status: 'PLANNED', cancelledAt: null, organizers: [], registrations: [], tasks: [] })
        return this.activity(s.events.at(-1), 'GET', [], query, null, manages)
      }
      if (key === 'POST /events') {
        s.events.push({ ...body, joinCode: 'NEWC2345', id: `ev${s.events.length + 1}`, version: 0, status: 'PLANNED', startedAt: null, endedAt: null })
        return answer(s.events.at(-1))
      }
      const [, , id, action] = path.split('/')
      const event = visible.find(candidate => candidate.id === id)
      if (!event) return new HttpError(404)
      if (action === 'join') return event.joinMode === 'LIST' ? join(event) : new HttpError(403)
      if (action === 'leave') {
        event.attendees.find((attendee: any) => attendee.name === this.caller).leftAt = now()
        return answer(event)
      }
      if (action === 'code') {
        Object.assign(event, { joinCode: 'WXYZ6789', version: event.version + 1 })
        return answer(event)
      }
      if (action === 'candidates') {
        const search = (query.get('search') ?? '').toLowerCase()
        return s.participants.filter(person => person.fullname.toLowerCase().includes(search)).map(person => ({ id: person.id, name: person.fullname, memberStatus: person.memberStatus,
          present: (event.attendees ?? []).some((attendee: any) => attendee.participantId === person.id && isHere(attendee)) }))
      }
      if (action === 'attendees' || action === 'youth-representative') {
        if (!manages) return new HttpError(403)
        const attendees = event.attendees ??= []
        const person = s.participants.find(candidate => candidate.id === body?.participantId)
        if (action === 'youth-representative') {
          event.youthRepresentative = person ? { id: person.id, name: person.fullname } : null
        } else if (method === 'DELETE') {
          attendees.splice(attendees.findIndex((attendee: any) => attendee.id === path.split('/')[4]), 1)
        } else if (path.endsWith('/left')) {
          attendees.find((attendee: any) => attendee.id === path.split('/')[4]).leftAt = body.left ? now() : null
        } else if (method === 'POST' && person) {
          attendees.push({ id: `att${attendees.length + 1}`, participantId: person.id, name: person.fullname, memberStatus: person.memberStatus, votingReason: 'ELIGIBLE', eligibleFrom: null,
            joinedAt: now(), leftAt: null, selfJoined: false, addedBy: this.caller, representsYouth: false })
        }
        const here = attendees.filter(isHere)
        const youth = event.youthRepresentative
        const polled = (event.polls ?? []).some((poll: any) => poll.status !== 'DRAFT')
        return { attendees: attendees.map((attendee: any) => ({ ...attendee, removable: !attendee.selfJoined && !polled })), present: here.length, presentVotes: here.length, votes: 4, quorum: event.quorumType ? 1 : null, youthVote: s.eventSettings.youthAge !== null,
          youthRepresentative: youth ? { ...youth, present: here.some((attendee: any) => attendee.participantId === youth.id) } : null }
      }
      if (action === 'protocol') {
        if (!manages) return new HttpError(403)
        if (method === 'GET') return new RawResponse('application/pdf', '%PDF mock')
        if (event.status !== 'ENDED') return new HttpError(409)
        event[path.endsWith('/saved') ? 'protocolSavedAt' : 'protocolWaivedAt'] = now()
        return answer(event)
      }
      if (action === 'polls') return this.polls(event, method, path.split('/').slice(4), body, manages)
      if (action === 'motions') return this.motions(event, method, path.split('/').slice(4), body, manages)
      if (method === 'DELETE') {
        if (event.status === 'RUNNING') return new HttpError(409)
        s.events.splice(s.events.indexOf(event), 1)
        return null
      }
      if (method === 'PUT') {
        if (event.status === 'ENDED' || body.version !== event.version) return new HttpError(409)
        Object.assign(event, body, { version: event.version + 1 })
      }
      if (action) {
        const [from, to] = ({ start: ['PLANNED', 'RUNNING'], end: ['RUNNING', 'ENDED'] } as Record<string, string[]>)[action]!
        if (event.status !== from) return new HttpError(409)
        if (action === 'end') {
          if ((event.polls ?? []).some((poll: any) => poll.status === 'CLOSED' && poll.limit && !poll.external)) return new HttpError(409)
          for (const poll of event.polls ?? []) if (poll.status === 'OPEN') Object.assign(poll, { status: 'CLOSED', closedAt: now(), closeReason: 'EVENT_ENDED' })
          event.joinCode = null
        }
        Object.assign(event, { status: to, version: event.version + 1 })
        event[action === 'start' ? 'startedAt' : 'endedAt'] = new Date().toISOString()
      }
      return answer(event)
    }
    if (key === 'GET /settings/member-statuses') {
      const configured = s.memberStatuses.map(status => ({ ...status, configured: true,
        members: s.participants.filter(p => (p.memberStatus ?? '').toLowerCase() === status.name.toLowerCase()).length }))
      return configured
    }
    if (key === 'PUT /settings/member-statuses') {
      s.memberStatuses = body.statuses.map((status: any, index: number) => ({ ...status, id: `ms${index}` }))
      return s.memberStatuses.map(status => ({ ...status, configured: true, members: 0 }))
    }

    // services
    if (key === 'GET /service/list') return s.services
    if ((m = path.match(/^\/service\/fetch\/(.+)$/)) && method === 'GET') return s.services.find(x => x.id === m![1]) ?? new HttpError(404)
    if (key === 'POST /service/save') {
      const saved = typeof body === 'string' ? JSON.parse(body) : body
      const index = s.services.findIndex(x => x.id === saved.id)
      if (index >= 0) s.services[index] = saved
      else s.services.push({ ...saved, id: `s${Date.now()}` })
      return saved
    }
    if ((m = path.match(/^\/service\/delete\/(.+)$/)) && method === 'DELETE') {
      s.services = s.services.filter(x => x.id !== m![1])
      return null
    }

    // plans
    if (key === 'GET /plan/list') return s.plans
    if (key === 'POST /plan/save') {
      const saved = { ...body, id: 'plan-new', serviceDates: [], entries: [] }
      s.plans.push(saved)
      return saved
    }
    if ((m = path.match(/^\/plan\/fetch\/(.+)$/))) return s.plans.find(p => p.id === m![1]) ?? new HttpError(404)
    if ((m = path.match(/^\/plan\/delete\/(.+)$/)) && method === 'DELETE') {
      s.plans = s.plans.filter(p => p.id !== m![1])
      return null
    }
    if ((m = path.match(/^\/plan\/generate\/(.+)$/))) {
      const plan = s.plans.find(p => p.id === m![1])
      if (plan) plan.published = true
      return null
    }
    if ((m = path.match(/^\/plan\/close\/(.+)$/))) {
      const plan = s.plans.find(p => p.id === m![1])
      if (!plan?.published) return new HttpError(409)
      plan.closed = true
      return plan
    }
    if ((m = path.match(/^\/plan\/unfilled\/(.+)$/))) {
      // the generator found nobody for the late service on December 5th
      return m[1] === 'plan-open'
        ? [{ date: '2026-12-05', serviceId: 'late', servicename: 'Spätdienst', startTime: '09:00:00', endTime: '17:00:00', required: 2, assigned: 0 }]
        : []
    }
    if ((m = path.match(/^\/plan\/serviceDates\/save\/(.+)$/))) return null
    if ((m = path.match(/^\/plan\/availabilities\/(.+)$/))) {
      // the matrix: only members with a service, answers as ids
      const plan = s.plans.find(p => p.id === m![1])
      if (!plan) return new HttpError(404)
      const members = s.participants.filter(p => p.participantServices?.length)
      return {
        dates: [...new Set(plan.serviceDates.map((sd: any) => sd.date))].sort(),
        participants: members.map(p => ({ id: p.id, firstname: p.firstname, lastname: p.lastname,
          serviceIds: p.participantServices.map((ps: any) => ps.service.id), defaultAvailability: withDefault(p).defaultAvailability })),
        availabilities: s.availabilities.filter(a => members.some(p => p.id === a.participant.id))
          .map(a => ({ participantId: a.participant.id, date: a.date, requestedServiceId: a.requestedService?.id ?? null })),
      }
    }
    if ((m = path.match(/^\/plan\/participantAvailability\/fetch\/([^/]+)\/([^/]+)$/))) {
      return s.availabilities.filter(a => a.participant.id === m![2])
    }
    if (path.startsWith('/plan/participantAvailability/fetch/')) return s.availabilities
    if (path.startsWith('/plan/participantAvailability/save/')) return null
    if (path.startsWith('/plan/availableServices/')) return s.services
    if (path.startsWith('/plan/updatePlanEntry/')) {
      return body.map((entry: any, i: number) => ({ ...entry, id: `updated-${i}` }))
    }
    if (path.startsWith('/plan/download/pdf/')) return new RawResponse('application/pdf', '%PDF-1.4 mock')
    if (path.startsWith('/plan/download/csv/')) return new RawResponse('text/csv', 'Datum;Name\n03.10.2026;Müller')

    // settings
    if (path.startsWith('/settings/holidays/')) return ['2027-01-06']
    // like the backend: the settings of the service plans have their own endpoint (schedule administrators)
    const scheduleKeys = ['min_participation_count', 'default_min_assignments', 'default_max_assignments']
    const scheduleFormats: Record<string, RegExp> = { min_participation_count: /^\d{1,3}$/, default_min_assignments: /^\d{1,2}$/, default_max_assignments: /^\d{0,2}$/ }
    if (key === 'GET /settings/common-settings') return s.commonSettings.filter((setting: any) => !scheduleKeys.includes(setting.settingKey))
    if (key === 'POST /settings/common-settings') {
      if (body.some((setting: any) => scheduleKeys.includes(setting.settingKey))) return new HttpError(400)
      for (const setting of body) Object.assign(s.commonSettings.find((stored: any) => stored.settingKey === setting.settingKey) ?? {}, setting)
      return s.commonSettings.filter((setting: any) => !scheduleKeys.includes(setting.settingKey))
    }
    if (key === 'GET /settings/schedule') return s.commonSettings.filter((setting: any) => scheduleKeys.includes(setting.settingKey))
    if (key === 'PUT /settings/schedule') {
      if (body.some((setting: any) => !scheduleFormats[setting.settingKey]?.test(setting.settingValue))) return new HttpError(400)
      for (const setting of body) s.commonSettings.find((stored: any) => stored.settingKey === setting.settingKey).settingValue = setting.settingValue
      return s.commonSettings.filter((setting: any) => scheduleKeys.includes(setting.settingKey))
    }
    if (key === 'GET /settings/countries') return [{ id: 'de', name: 'Germany' }]
    if (path.startsWith('/settings/states/')) return [{ id: 'be', name: 'Berlin' }, { id: 'by', name: 'Bavaria' }]
    if (key === 'GET /settings/selected-state') return s.selectedState
    if (key === 'POST /settings/selected-state') { s.selectedState = body; return body }

    // requests
    // the bug list: everybody their own entries (author = account of the caller), super administrators all of them
    const superAdmin = !!ROLES[this.caller]?.includes('ROLE_SUPER_ADMIN')
    const accessible = (r: any) => superAdmin || r.author?.email?.toLowerCase() === this.caller
    // the author is never part of an answer, only the name
    const answer = ({ author, ...r }: any) => ({ ...r, authorName: author?.fullname ?? null, clubName: superAdmin && s.clubs.length > 1 ? s.clubs[0]!.name : null, editable: true })
    if (key === 'GET /request/page') return page_(s.requests.filter(accessible).map(answer), query)
    if (key === 'POST /request/save') {
      const existing = body.id ? s.requests.find(r => r.id === body.id) : undefined
      if (body.id && (!existing || !accessible(existing))) return new HttpError(404)
      // the server sets author and status of a new entry; an update changes headline, description and type only
      const saved = existing
        ? Object.assign(existing, { headline: body.headline, description: body.description, type: body.type })
        : { ...body, id: `r${Date.now()}`, createdAt: time('2026-11-05', '10:00'), status: 'OPEN',
            author: s.participants.find(p => p.email === this.caller) ?? null }
      if (!existing) s.requests.push(saved)
      return answer(saved)
    }
    if ((m = path.match(/^\/request\/([^/]+)\/status$/)) && method === 'PUT') {
      if (!superAdmin) return new HttpError(403)
      const request = s.requests.find(r => r.id === m![1])
      if (!request) return new HttpError(404)
      request.status = body.status
      return answer(request)
    }
    if ((m = path.match(/^\/request\/delete\/([^/]+)$/)) && method === 'DELETE') {
      const index = s.requests.findIndex(r => r.id === m![1] && accessible(r))
      if (index < 0) return new HttpError(404)
      s.requests.splice(index, 1)
      return null
    }

    if ((m = path.match(/^\/request\/([^/]+)\/comments$/))) {
      const comments = s.comments[m[1]!] ??= []
      if (method === 'GET') return comments
      const saved = { id: `c${Date.now()}`, content: body.content, createdAt: time('2026-11-05', '10:00'), author: 'User, Uta' }
      comments.push(saved)
      const request = s.requests.find(r => r.id === m![1])
      if (body.status && request) request.status = body.status
      return saved
    }

    // users
    if (key === 'GET /user/admins') return s.users.filter(u => u.roles.includes('ROLE_ADMIN'))
    if (key === 'POST /user') {
      if (s.users.some(u => u.username === body.username)) return new HttpError(409)
      const member = s.participants.find(p => p.email === body.username)
      if (!member && !body.admin) return new HttpError(400)
      const added = { id: `u${Date.now()}`, username: body.username, fullname: member ? `${member.lastname}, ${member.firstname}` : null,
        roles: body.admin ? ['ROLE_ADMIN', 'ROLE_USER'] : ['ROLE_USER'], permissions: [], pending: true }
      s.users.push(added)
      return added
    }
    if (key === 'GET /user/permissions') return ['PERMISSION_SCHEDULE_MANAGE', 'PERMISSION_ALARM_MANAGE', 'PERMISSION_MAINTENANCE_MANAGE', 'PERMISSION_OPERATIONS_MANAGE', 'PERMISSION_MEMBER_MANAGE', 'PERMISSION_EVENT_MANAGE', 'PERMISSION_FLIGHT_PREPARATION_MANAGE']
    if (key === 'GET /user/page') {
      const search = (query.get('search') ?? '').toLowerCase()
      return page_(s.users.filter(u => `${u.username} ${u.fullname}`.toLowerCase().includes(search)), query)
    }
    if ((m = path.match(/^\/user\/([^/]+)\/permissions$/)) && method === 'PUT') {
      const target = s.users.find(u => u.id === m![1])
      if (!target) return new HttpError(404)
      target.permissions = body
      return target
    }
    if ((m = path.match(/^\/user\/([^/]+)\/impersonate$/)) && method === 'POST') {
      const target = s.users.find(u => u.id === m![1])
      if (!target) return new HttpError(404)
      return { id: target.id, username: target.username, roles: target.roles, permissions: target.permissions, impersonator: 'admin@example.org', token: 'token-impersonated', type: 'Bearer' }
    }
    if (key === 'POST /user/impersonation/stop') {
      return { id: 'u-admin', username: 'admin@example.org', roles: ['ROLE_ADMIN'], permissions: [], impersonator: null, token: 'token-admin', type: 'Bearer' }
    }

    if (key === 'GET /user/roles') return ['ROLE_ADMIN']
    if ((m = path.match(/^\/user\/([^/]+)\/roles$/)) && method === 'PUT') {
      const target = s.users.find(u => u.id === m![1])
      if (!target) return new HttpError(404)
      if (target.id === 'u-admin' && !body.includes('ROLE_ADMIN')) return new HttpError(400)
      target.roles = [...target.roles.filter((role: string) => role === 'ROLE_USER'), ...body]
      return target
    }

    // operations checklists
    const findAircraft = (id: string) => s.aircraft.find(a => a.id === id)
    if (key === 'GET /operations/overview') {
      const template = (id: string, kind: string) => s.checklistTemplates.find(t => t.aircraftId === id && t.kind === kind) ?? null
      const todays = (id: string, kind: string) => {
        const found = s.checklists.find(c => c.aircraftId === id && c.kind === kind && c.date === today())
        return found ? checklistDetail(found, this.caller).checklist : null
      }
      return { today: today(), aircraft: s.aircraft.map(a => ({ aircraftId: a.id, registration: a.registration, aircraftType: a.type, category: a.category,
        startTemplate: template(a.id, 'START'), endTemplate: template(a.id, 'END'), todayStart: todays(a.id, 'START'), todayEnd: todays(a.id, 'END'),
        photoId: null, manual: null })) }
    }
    if ((m = path.match(/^\/operations\/aircraft\/([^/]+)\/templates\/(START|END)$/))) {
      if (!findAircraft(m[1]!)) return new HttpError(404)
      const index = s.checklistTemplates.findIndex(t => t.aircraftId === m![1] && t.kind === m![2])
      if (method === 'PUT') {
        const saved = { id: `ct-${m[1]}-${m[2]}`, aircraftId: m[1], kind: m[2], items: body.items,
          approvalRequired: body.approvalRequired ?? s.checklistTemplates[index]?.approvalRequired ?? true, updatedAt: time('2026-11-20', '10:00') }
        if (index >= 0) s.checklistTemplates[index] = saved
        else s.checklistTemplates.push(saved)
        return saved
      }
      if (method === 'DELETE') {
        s.checklistTemplates.splice(index, 1)
        return null
      }
      return s.checklistTemplates[index] ?? new HttpError(404)
    }
    if ((m = path.match(/^\/operations\/aircraft\/([^/]+)\/checklists\/(START|END)\/today(\/items\/(\d+)(\/defect)?)?$/))) {
      const aircraft = findAircraft(m[1]!)
      if (!aircraft) return new HttpError(404)
      const template = s.checklistTemplates.find(t => t.aircraftId === aircraft.id && t.kind === m![2])
      let checklist = s.checklists.find(c => c.aircraftId === aircraft.id && c.kind === m![2] && c.date === today())
      // there is no start: the first item filled in creates the checklist of today, then it is filled in like any other
      if (m[3]) {
        if (!template) return new HttpError(404)
        if (!checklist && !body?.result && !body?.comment?.trim() && !m[5]) return new HttpError(400)
        checklist ??= { id: `cl${s.checklists.length + 1}`, aircraftId: aircraft.id, registration: aircraft.registration, aircraftType: aircraft.type,
          kind: m[2], date: today(), status: 'IN_PROGRESS', approvalRequired: template.approvalRequired ?? true, createdBy: person(this.caller), createdAt: time(today(), '08:00'),
          submittedBy: null, submittedAt: null, approvedBy: null, approvedAt: null,
          items: template.items.map((text: string, position: number) => ({ id: `item${position}`, position, text, result: null, comment: null, checkedBy: null, checkedAt: null, defect: null })) }
        if (!s.checklists.includes(checklist)) s.checklists.push(checklist)
        const point = checklist.items.find((i: any) => i.position === Number(m![4]))
        if (!point) return new HttpError(404)
        return this.respond(method, `/operations/checklists/${checklist.id}/items/${point.id}${m[5] ?? ''}`, query, body)
      }
      return { aircraftId: aircraft.id, registration: aircraft.registration, aircraftType: aircraft.type, kind: m[2], date: today(),
        templateItems: template?.items ?? null, approvalRequired: template ? template.approvalRequired ?? true : false, checklist: checklist ? checklistDetail(checklist, this.caller) : null }
    }
    if (key === 'GET /operations/checklists') {
      return page_(s.checklists.map(c => checklistDetail(c, this.caller).checklist), query)
    }
    if ((m = path.match(/^\/operations\/checklists\/([^/]+)(\/.*)?$/))) {
      const checklist = s.checklists.find(c => c.id === m![1])
      if (!checklist) return new HttpError(404)
      const action = `${method} ${m[2] ?? ''}`
      const item = (id: string) => checklist.items.find((i: any) => i.id === id)
      let n: RegExpMatchArray | null
      if (action === 'GET ') return checklistDetail(checklist, this.caller)
      if ((n = action.match(/^PUT \/items\/([^/]+)$/))) {
        Object.assign(item(n[1]!), { result: body.result, comment: body.comment, checkedBy: body.result ? person(this.caller) : null, checkedAt: body.result ? time(today(), '08:30') : null })
        return checklistDetail(checklist, this.caller)
      }
      if ((n = action.match(/^POST \/items\/([^/]+)\/defect$/))) {
        const aircraft = findAircraft(checklist.aircraftId)
        const created = defect({ id: `d${s.defects.length + 1}`, aircraftId: aircraft.id, aircraftLabel: `${aircraft.registration} · ${aircraft.type}`,
          title: body.title, description: body.description || null, priority: body.priority, location: body.location ?? null, aircraftCategory: aircraft.category, reportedBy: person(this.caller), deletable: true })
        s.defects.unshift(created)
        Object.assign(item(n[1]!), { result: 'NOT_OK', checkedBy: person(this.caller), checkedAt: time(today(), '08:30'), defect: { id: created.id, title: created.title, status: 'OPEN' } })
        return checklistDetail(checklist, this.caller)
      }
      if (action === 'POST /submit') {
        Object.assign(checklist, { status: checklist.approvalRequired === false ? 'COMPLETED' : 'SUBMITTED', submittedBy: person(this.caller), submittedAt: time(today(), '09:00'),
          instructor: FLIGHT_INSTRUCTORS.find(person => person.id === body?.instructorId) ?? null })
        return checklistDetail(checklist, this.caller)
      }
      if (action === 'POST /approve') {
        Object.assign(checklist, { status: 'APPROVED', approvedBy: person(this.caller), approvedAt: time(today(), '10:00') })
        return checklistDetail(checklist, this.caller)
      }
      if (action === 'POST /reopen') {
        Object.assign(checklist, { status: 'IN_PROGRESS', submittedBy: null, submittedAt: null, instructor: null, approvedBy: null, approvedAt: null })
        return checklistDetail(checklist, this.caller)
      }
    }
    // winch book
    if (path.startsWith('/maintenance/winch/')) return this.winch(method, path, query, body)
    if (path === '/winch-training' || path.startsWith('/winch-training/')) return this.winchTraining(method, path, body)

    // personal settings
    const ownSettings = () => ({ username: this.caller, kioskPinSet: s.kioskPinSet, whatsAppNotifications: s.whatsAppNotifications, whatsAppAvailable: s.whatsAppAvailable })
    if (key === 'GET /user/me/settings') return ownSettings()
    if (key === 'PUT /user/me/whatsapp-notifications') {
      s.whatsAppNotifications = body.enabled
      return ownSettings()
    }
    if (key === 'PUT /user/me/kiosk-pin') {
      if (!/^\d{6}$/.test(body?.pin ?? '')) return new HttpError(400)
      s.kioskPinSet = true
      return ownSettings()
    }
    if (key === 'DELETE /user/me/kiosk-pin') {
      s.kioskPinSet = false
      return ownSettings()
    }

    // notifications of the signed in user
    if (key === 'GET /notifications') return { unreadCount: s.notifications.filter(n => !n.read).length, items: s.notifications }
    if (key === 'PUT /notifications/read-all') {
      s.notifications.forEach((n) => { n.read = true })
      return null
    }
    if ((m = path.match(/^\/notifications\/([^/]+)\/read$/)) && method === 'PUT') {
      const target = s.notifications.find(n => n.id === m![1])
      if (!target) return new HttpError(404)
      target.read = true
      return null
    }

    // trophies: locked ones never carry key, name or condition; points by rarity
    const points: Record<string, number> = { COMMON: 10, UNCOMMON: 20, RARE: 50, ULTRA_RARE: 100 }
    // like the backend: texts in the language of Accept-Language, else English
    const localized = (text: Record<string, string>) => text[this.language] ?? text.en
    const achievementItem = (a: any, position: number) => a.unlockedAt
      ? { position, key: a.key, category: a.category, unlocked: true, unlockedAt: a.unlockedAt, icon: a.icon, name: localized(a.name), description: localized(a.description), percent: a.percent, rarity: a.rarity, points: points[a.rarity] }
      : { position, key: null, category: a.category, unlocked: false, unlockedAt: null, icon: null, name: null, description: null, percent: a.percent, rarity: a.rarity, points: points[a.rarity] }
    if (key === 'GET /achievements') {
      const items = s.achievements.map(achievementItem)
      const unlocked = items.filter((item: any) => item.unlocked)
      return { userCount: 40, total: items.length, unlocked: unlocked.length, points: unlocked.reduce((sum: number, item: any) => sum + item.points, 0), items }
    }
    if (key === 'POST /achievements/privacy-policy' || key === 'POST /achievements/thermal-forecast') return null
    if (key === 'GET /achievements/unseen') {
      return s.unseenAchievements.map(k => achievementItem(s.achievements.find(a => a.key === k), s.achievements.findIndex(a => a.key === k)))
    }
    if ((m = path.match(/^\/achievements\/([^/]+)\/seen$/)) && method === 'PUT') {
      s.unseenAchievements = s.unseenAchievements.filter(k => k !== m![1])
      return null
    }
    if (key === 'GET /achievements/leaderboard') {
      return { userCount: 4, ownRank: 2, rows: [
        { rank: 1, points: 160, achievements: 3, me: false },
        { rank: 2, points: 10, achievements: 1, me: true },
        { rank: 3, points: 10, achievements: 1, me: false },
        { rank: 4, points: 0, achievements: 0, me: false },
      ] }
    }
    if ((m = path.match(/^\/achievements\/users\/([^/]+)(?:\/([^/]+))?$/))) {
      if (!ROLES[this.caller]?.includes('ROLE_ADMIN') || this.kiosk) return new HttpError(403)
      const granted = (s.achievementGrants[m[1]!] ??= [])
      if (m[2] && method === 'PUT' && !granted.includes(m[2])) granted.push(m[2])
      if (m[2] && method === 'DELETE') s.achievementGrants[m[1]!] = granted.filter(k => k !== m![2])
      const now = s.achievementGrants[m[1]!]!
      return s.achievements.map(a => ({ key: a.key, category: a.category, icon: a.icon, name: localized(a.name), description: localized(a.description), percent: a.percent, rarity: a.rarity,
        unlocked: now.includes(a.key), unlockedAt: now.includes(a.key) ? time('2026-12-01', '10:00') : null, grantedBy: now.includes(a.key) ? { id: 'u-admin', name: 'admin@example.org' } : null }))
    }

    // maintenance: the defect book
    if (key === 'GET /maintenance/aircraft') return s.aircraft
    if (key === 'GET /maintenance/task-categories') return (s as any).taskCategories ?? []
    if (key === 'GET /maintenance/defect-classifications') return (s as any).defectClassifications ?? [
      { id: 'dc1', name: 'Lackschäden', priority: 'LOW', defectCount: 0 },
      { id: 'dc2', name: 'Unklar', priority: 'HIGH', defectCount: 0 },
      { id: 'dc3', name: 'Piloteninfos', priority: 'NORMAL', defectCount: 0 }
    ]
    if (key === 'GET /maintenance/aircraft/types') return s.aircraft.map((a: any) => ({ category: a.category, type: a.type }))
    if (key === 'GET /maintenance/defects') return s.defects
    if (key === 'GET /maintenance/defects/assignable-users') return s.users.map(u => ({ id: u.id, name: u.fullname ?? u.username }))
    if (key === 'GET /maintenance/inventory') return s.inventory
    if ((m = path.match(/^\/maintenance\/aircraft\/([^/]+)(\/schema)?$/)) && m[1] !== 'types' && (m[2] ? method === 'PUT' || method === 'DELETE' : method === 'GET')) {
      const aircraft = s.aircraft.find(a => a.id === m![1])
      if (!aircraft) return new HttpError(404)
      if (m[2] && aircraft.category !== 'AIRCRAFT') return new HttpError(400)
      if (m[2]) aircraft.schema = method === 'PUT' ? { ...body } : null
      return aircraft
    }
    const detail = (d: any) => ({ defect: { ...d, locatable: !d.signedAt }, schema: s.aircraft.find(a => a.id === d.aircraftId)?.schema ?? null, photos: [], materials: s.defectMaterials[d.id] ??= [], events: s.defectEvents[d.id] ??= [{ id: `${d.id}-reported`, action: 'REPORTED', content: null, actor: d.reportedBy, subject: null, createdAt: d.reportedAt, deletable: false }] })
    const log = (d: any, action: string, content: string | null = null) =>
      detail(d).events.push({ id: `${d.id}-${detail(d).events.length}`, action, content, actor: { id: 'u-user', name: 'User, Uta' }, subject: null, createdAt: time('2026-11-20', '10:00'), deletable: action === 'COMMENTED' })
    if ((m = path.match(/^\/maintenance\/aircraft\/([^/]+)\/defects$/)) && method === 'POST') {
      const aircraft = s.aircraft.find(a => a.id === m![1])
      if (!aircraft) return new HttpError(404)
      const users = s.users.filter(u => (body.assigneeIds ?? []).includes(u.id))
      const created = defect({ id: `d${s.defects.length + 1}`, aircraftId: aircraft.id, aircraftLabel: `${aircraft.registration} · ${aircraft.type}`,
        title: body.title, description: body.description || null, priority: body.priority, location: body.location ?? null, aircraftCategory: aircraft.category, reportedBy: { id: 'u-admin', name: 'admin@example.org' },
        assignees: users.map(u => ({ id: u.id, name: u.fullname ?? u.username })), deletable: true })
      s.defects.unshift(created)
      return detail(created)
    }
    if ((m = path.match(/^\/maintenance\/defects\/([^/]+)(\/.*)?$/))) {
      const target = s.defects.find(d => d.id === m![1])
      if (!target) return new HttpError(404)
      const action = `${method} ${m[2] ?? ''}`
      if (action === 'GET ') return detail(target)
      if (action === 'PUT /status') {
        if (body.status === 'REJECTED' && !body.comment?.trim()) return new HttpError(400)
        const closed = body.status === 'DONE' || body.status === 'REJECTED'
        Object.assign(target, { status: body.status, doneBy: closed ? { id: 'u-user', name: 'User, Uta' } : null, doneAt: closed ? time('2026-11-20', '10:00') : null })
        log(target, { OPEN: 'REOPENED', IN_PROGRESS: 'STARTED', DONE: 'DONE', REJECTED: 'REJECTED' }[body.status as string]!, body.comment)
        return detail(target)
      }
      if (action === 'POST /materials') {
        const item = s.inventory.find(i => i.id === body.itemId)
        if (!item) return new HttpError(400)
        const quantity = item.counting === 'COUNT' ? body.quantity : null
        if (item.counting === 'COUNT') item.quantity = Math.max(0, item.quantity - quantity)
        detail(target).materials.push({ id: `${target.id}-m${Date.now()}`, itemId: item.id, name: item.name, unit: quantity ? item.unit : null, counting: item.counting,
          quantity, usedBy: { id: 'u-user', name: 'User, Uta' }, usedAt: time('2026-11-20', '10:00'), editable: true })
        log(target, 'MATERIAL_ADDED', quantity ? `${quantity} ${item.unit ?? ''} ${item.name}`.replace('  ', ' ') : item.name)
        return detail(target)
      }
      if ((m = action.match(/^DELETE \/materials\/(.+)$/))) {
        const lines = detail(target).materials
        const line = lines.find((l: any) => l.id === m![1])
        if (!line) return new HttpError(404)
        const item = s.inventory.find(i => i.id === line.itemId)
        if (item && line.quantity) item.quantity += line.quantity
        lines.splice(lines.indexOf(line), 1)
        log(target, 'MATERIAL_REMOVED', line.name)
        return detail(target)
      }
      if (action === 'PUT /location' || action === 'DELETE /location') {
        if (target.signedAt) return new HttpError(409)
        const next = method === 'PUT' ? body : null
        const label = (place: any) => `${place.zone}/${place.view}`
        if (JSON.stringify(next) !== JSON.stringify(target.location)) log(target, next ? (target.location ? 'LOCATION_CHANGED' : 'LOCATION_SET') : 'LOCATION_REMOVED', label(next ?? target.location))
        target.location = next
        return detail(target)
      }
      if (action === 'POST /comments') {
        target.commentCount++
        log(target, 'COMMENTED', body.content)
        return detail(target)
      }
      if (action === 'POST /sign') {
        Object.assign(target, { signedBy: { id: 'u-admin', name: 'admin@example.org' }, signedAt: time('2026-11-21', '10:00') })
        log(target, 'SIGNED')
        return detail(target)
      }
      if (action === 'DELETE /sign') {
        Object.assign(target, { signedBy: null, signedAt: null })
        log(target, 'UNSIGNED')
        return detail(target)
      }
    }

    // alarm system
    // statistics, restricted per area like the backend (administrators see all)
    if ((m = path.match(/^\/statistics\/(winch|checklists|maintenance|defects|inventory|alarm|schedule)$/)) && method === 'GET') {
      const rights = this.caller === 'admin@example.org' ? ['SCHEDULE', 'ALARM', 'MAINTENANCE', 'OPERATIONS'] : (PERMISSIONS[this.caller] ?? []).map(right => right.replace(/^PERMISSION_|_MANAGE$/g, ''))
      const needs: Record<string, string[]> = {
        winch: ['OPERATIONS'], checklists: ['OPERATIONS'], maintenance: ['MAINTENANCE'], defects: ['MAINTENANCE', 'OPERATIONS'],
        inventory: ['MAINTENANCE', 'OPERATIONS'], alarm: ['ALARM'], schedule: ['SCHEDULE'],
      }
      if (!needs[m[1]!]!.some(right => rights.includes(right))) return new HttpError(403)
      return statisticsOf(m[1]!, query, this.state.winch.retiredRopes)
    }
    if (key === 'GET /alarm/page') return page_(s.alarms, query)

    return undefined
  }

  /** The winch book, with the rules of the backend in short: today for everybody, earlier days for maintenance and operations administrators. */
  /** Members as the winch training knows them. */
  private trainingMember(id: string) {
    const member = this.state.participants.find((p: any) => p.id === id)
    return member ? { id: member.id, name: `${member.lastname}, ${member.firstname}` } : null
  }

  /** Roles and overview of the winch training: operations and member administrators. */
  /** Has the service of the winch drivers, as chosen in the winch book settings (never while none is chosen). */
  private winchDriver(id: string) {
    return !!this.state.winch.driverService && this.state.winchTraining.winchDrivers.includes(id)
  }

  private winchTraining(method: string, path: string, body: any): any {
    const t = this.state.winchTraining
    const allowed = !this.kiosk && (!!ROLES[this.caller]?.includes('ROLE_ADMIN')
      || ['PERMISSION_OPERATIONS_MANAGE', 'PERMISSION_MEMBER_MANAGE'].some(right => !!PERMISSIONS[this.caller]?.includes(right)))
    if (!allowed) return new HttpError(403)
    const byName = (a: any, b: any) => a.name.localeCompare(b.name)
    const overview = () => {
      const sum = (rows: any[]) => rows.reduce((total, row) => total + row.launches, 0)
      const days = (rows: any[]) => new Set(rows.map(row => row.date)).size
      return {
        students: t.students.map((id: string) => {
          const rows = t.trainings.filter((row: any) => row.studentId === id).sort((a: any, b: any) => b.date.localeCompare(a.date))
          const totals = t.totals[id]
          return { member: this.trainingMember(id), launches: (totals?.launchOffset ?? 0) + sum(rows), days: (totals?.dayOffset ?? 0) + days(rows),
            lastDate: rows[0]?.date ?? null, since: new Date().toISOString(),
            entries: rows.map((row: any) => ({ id: row.id, date: row.date, instructorName: this.trainingMember(row.instructorId)?.name, launches: row.launches })),
            recordedLaunches: sum(rows), recordedDays: days(rows), totalsSetAt: totals?.setAt ?? null, totalsSetBy: totals?.setBy ?? null }
        }).sort((a: any, b: any) => byName(a.member, b.member)),
        instructors: t.instructors.map((id: string) => {
          const rows = t.trainings.filter((row: any) => row.instructorId === id)
          return { member: this.trainingMember(id), winchDriver: this.winchDriver(id), launches: sum(rows), days: days(rows), since: new Date().toISOString() }
        }).sort((a: any, b: any) => byName(a.member, b.member)),
        members: this.state.participants.map((p: any) => ({ ...this.trainingMember(p.id)!, winchDriver: this.winchDriver(p.id),
          instructor: t.instructors.includes(p.id), student: t.students.includes(p.id) })).sort(byName),
        winchDriverService: this.state.winch.driverService,
      }
    }
    if (method === 'GET' && path === '/winch-training') return overview()
    const m = path.match(/^\/winch-training\/members\/([^/]+)\/roles$/)
    if (method === 'PUT' && m) {
      const id = m[1]!
      if (!this.trainingMember(id)) return new HttpError(404)
      if (body.instructor && !t.instructors.includes(id) && !this.winchDriver(id)) return new HttpError(400)
      t.instructors = t.instructors.filter((other: string) => other !== id).concat(body.instructor ? [id] : [])
      if (!body.student) {
        t.trainings = t.trainings.filter((row: any) => row.studentId !== id)
        delete t.totals[id]
      }
      t.students = t.students.filter((other: string) => other !== id).concat(body.student ? [id] : [])
      return overview()
    }
    const totals = path.match(/^\/winch-training\/students\/([^/]+)\/totals$/)
    if (method === 'PUT' && totals) {
      const id = totals[1]!
      if (!t.students.includes(id)) return new HttpError(404)
      const { launches, days } = body ?? {}
      const valid = (value: any, max: number) => Number.isInteger(value) && value >= 0 && value <= max
      if (!valid(launches, 99_999) || !valid(days, 9_999) || days > launches || (launches > 0 && days === 0)) return new HttpError(400)
      const rows = t.trainings.filter((row: any) => row.studentId === id)
      t.totals[id] = { launchOffset: launches - rows.reduce((total: number, row: any) => total + row.launches, 0),
        dayOffset: days - new Set(rows.map((row: any) => row.date)).size, setAt: new Date().toISOString(), setBy: person(this.caller) }
      return overview()
    }
    return undefined
  }

  private winch(method: string, path: string, query: URLSearchParams, body: any): any {
    const w = this.state.winch
    const key = `${method} ${path.replace('/maintenance/winch', '')}`
    const manage = !this.kiosk && (!!ROLES[this.caller]?.includes('ROLE_ADMIN')
      || ['PERMISSION_MAINTENANCE_MANAGE', 'PERMISSION_OPERATIONS_MANAGE'].some(right => !!PERMISSIONS[this.caller]?.includes(right)))
    const me = person(this.caller)
    // like the backend: only winch drivers (by e-mail, ignoring case) and winch book administrators use the winch book
    const member = this.state.participants.find((p: any) => p.email?.toLowerCase() === this.caller.toLowerCase())
    const allowed = manage || (!!member && this.winchDriver(member.id))
    if (key === 'GET /access') return { allowed }
    if (!allowed) return new HttpError(403)
    const used = (kind: string, id: string) => Object.values(w.days).some((day: any) => kind === 'ropes'
      ? day.incidents.some((i: any) => i.ropeId === id) || day.photos.some((p: any) => p.ropeId === id) || !!day.ropeRemarks[id] || !!day.launches?.[id]
      : day.incidents.some((i: any) => i.typeId === id))
    // total of a rope: start value plus the launches of all days
    const counted = (rope: any) => Object.values<any>(w.days).reduce((sum, day) => sum + (day.launches?.[rope.id]?.count ?? 0), 0)
    const total = (rope: any) => (rope.launchOffset ?? 0) + counted(rope)
    const settings = () => ({
      ropes: [...w.ropes].filter(o => !o.retiredOn).sort((a, b) => a.position - b.position)
        .map(({ launchOffset, retiredOn, ...o }) => ({ ...o, launchTotal: total({ ...o, launchOffset }), used: used('ropes', o.id) })),
      incidentTypes: [...w.incidentTypes].sort((a, b) => a.position - b.position).map(o => ({ ...o, materials: o.materials ?? [], launchTotal: null, used: used('incident-types', o.id) })),
      defectAircraft: w.defectAircraft ?? null,
      winchDriverService: w.driverService,
      services: serviceOptions(),
      logbookTexts: w.logbookTexts,
    })
    const serviceOptions = () => [...this.state.services.map((service: any) => ({ id: service.id, name: service.servicename })),
      { id: 's-winch', name: 'Windenfahrer' }].sort((a, b) => a.name.localeCompare(b.name))
    const ref = (o: any) => ({ id: o.id, name: o.name, active: o.active })
    // the days with launches or incidents of a rope
    const datesOf = (rope: any) => Object.entries<any>(w.days)
      .filter(([, day]) => !!day.launches?.[rope.id] || day.incidents.some((i: any) => i.ropeId === rope.id)).map(([date]) => date).sort()
    const typeRef = (o: any) => ({ id: o.id, name: o.name, questions: o.questions ?? [], materialItemIds: (o.materials ?? []).map((item: any) => item.id) })
    const remark = (text: string | null, version: number | null, by: any) => ({ text, version: text ? version : null, updatedBy: text ? by : null, updatedAt: text ? new Date().toISOString() : null })
    const touch = (date: string) => {
      const day = w.days[date] ??= { remark: null, remarkVersion: 0, remarkUpdatedBy: null, ropeRemarks: {}, drivers: [], photos: [], incidents: [], launches: {} }
      day.launches ??= {}
      if (!day.drivers.some((d: any) => d.id === me.id)) day.drivers.push(me)
      return day
    }
    // the caller as member (by e-mail) and whether they instruct (role and the service "Windenfahrer")
    const t = this.state.winchTraining
    const caller = this.state.participants.find((p: any) => p.email.toLowerCase() === this.caller.toLowerCase())
    const instructs = (id: string | undefined) => !!id && t.instructors.includes(id) && this.winchDriver(id)
    const trainingSection = (date: string, isToday: boolean, exists: boolean) => {
      const addable = (isToday && (instructs(caller?.id) || manage)) || (manage && exists)
      const trainings = t.trainings.filter((row: any) => row.date === date).map((row: any) => ({
        id: row.id, instructor: this.trainingMember(row.instructorId), student: this.trainingMember(row.studentId), launches: row.launches,
        editable: manage || (isToday && row.instructorId === caller?.id) }))
      if (!addable) return { trainings, addable: false, instructors: [], students: [] }
      const instructors = manage ? t.instructors.filter(instructs).map((id: string) => this.trainingMember(id)) : [this.trainingMember(caller!.id)]
      return { trainings, addable: true, instructors, students: t.students.map((id: string) => this.trainingMember(id)) }
    }
    const detail = (date: string) => {
      const day = w.days[date]
      const isToday = date === today()
      const mine = (p: any) => manage || (isToday && p?.id === me.id)
      const ropes = w.ropes.filter((r: any) => (isToday && r.active) || (day && (day.incidents.some((i: any) => i.ropeId === r.id)
        || day.photos.some((p: any) => p.ropeId === r.id) || day.ropeRemarks[r.id] || day.launches?.[r.id])))
        .sort((a: any, b: any) => a.position - b.position || Number(!!a.retiredOn) - Number(!!b.retiredOn))
      return {
        date, today: isToday, exists: !!day,
        remark: remark(day?.remark ?? null, day?.remarkVersion ?? null, day?.remarkUpdatedBy),
        drivers: day?.drivers ?? [],
        ropes: ropes.map((r: any) => ({
          rope: ref(r),
          remark: remark(day?.ropeRemarks[r.id]?.text ?? null, day?.ropeRemarks[r.id]?.version ?? null, day?.ropeRemarks[r.id]?.by),
          incidents: (day?.incidents ?? []).filter((i: any) => i.ropeId === r.id).map((i: any) => ({
            id: i.id, type: ref(w.incidentTypes.find((t: any) => t.id === i.typeId)), driver: i.driver, createdAt: i.createdAt, comment: i.comment,
            answers: i.answers ?? [], materials: i.materials ?? [], deletable: mine(i.driver) })),
          photos: (day?.photos ?? []).filter((p: any) => p.ropeId === r.id).map((p: any) => ({ ...p, deletable: mine(p.uploadedBy) })),
          launches: day?.launches?.[r.id]?.count ?? 0,
          launchTotal: total(r),
          launchesUpdatedBy: day?.launches?.[r.id]?.by ?? null,
          launchesUpdatedAt: day?.launches?.[r.id] ? new Date().toISOString() : null,
          retiredOn: r.retiredOn ?? null,
        })),
        incidentTypes: isToday ? w.incidentTypes.filter((t: any) => t.active).sort((a: any, b: any) => a.position - b.position).map(typeRef) : [],
        // the winch book is not linked to equipment here, so there is no logbook entry
        winch: null,
        logbookEntryId: null,
        editable: isToday,
        remarksEditable: isToday || (manage && !!day),
        training: trainingSection(date, isToday, !!day),
        direction: { id: day?.direction?.id ?? null, name: day?.direction?.name ?? null, setBy: day?.direction?.setBy ?? null, setAt: day?.direction?.setAt ?? null,
          flightDirector: isToday ? w.flightDirection : null, options: isToday ? w.directions : [] },
      }
    }
    let m: RegExpMatchArray | null

    if (key === 'GET /settings') return settings()
    if (key === 'PUT /direction') {
      const direction = w.directions.find((option: any) => option.id === body.directionId)
      if (body.directionId && !direction) return new HttpError(400)
      touch(today()).direction = direction ? { ...direction, setBy: me, setAt: new Date().toISOString() } : null
      return detail(today())
    }
    if (key === 'PUT /settings/winch-driver-service') {
      if (!manage) return new HttpError(403)
      w.driverService = body.serviceId ? serviceOptions().find(service => service.id === body.serviceId) ?? null : null
      return settings()
    }
    if (key === 'PUT /settings/logbook-texts') {
      if (!manage) return new HttpError(403)
      if (w.logbookTexts.some((text: any) => typeof body.texts?.[text.key] !== 'string' || !body.texts[text.key].trim())) return new HttpError(400)
      w.logbookTexts.forEach((text: any) => { text.template = body.texts[text.key] })
      return settings()
    }
    if ((m = key.match(/^POST \/settings\/ropes\/([^/]+)\/retire$/))) {
      if (!manage) return new HttpError(403)
      const rope = w.ropes.find((o: any) => o.id === m![1] && !o.retiredOn)
      if (!rope) return new HttpError(404)
      const dates = datesOf(rope)
      const incidents = Object.values<any>(w.days).flatMap(day => day.incidents.filter((i: any) => i.ropeId === rope.id))
      w.retiredRopes.unshift({ id: rope.id, name: rope.name, usedFrom: dates[0] ?? today(), usedTo: today(), days: dates.length, launches: Math.max(0, total(rope)),
        incidents: [...w.incidentTypes].sort((a, b) => a.position - b.position)
          .map(type => ({ typeId: type.id, typeName: type.name, incidents: incidents.filter((i: any) => i.typeId === type.id).length }))
          .filter(row => row.incidents > 0),
        comment: body?.comment || null, retiredBy: me, retiredAt: new Date().toISOString() })
      Object.assign(rope, { retiredOn: today(), active: false })
      w.ropes.push({ id: `${rope.id}-${w.ropes.length + 1}`, name: rope.name, position: rope.position, active: true, launchOffset: 0 })
      return settings()
    }
    if ((m = key.match(/^PUT \/settings\/ropes\/([^/]+)\/launch-total$/))) {
      if (!manage) return new HttpError(403)
      if (!Number.isInteger(body.launchTotal) || body.launchTotal < 0) return new HttpError(400)
      const rope = w.ropes.find((o: any) => o.id === m![1])
      rope.launchOffset = body.launchTotal - counted(rope)
      return settings()
    }
    if ((m = key.match(/^PUT \/settings\/incident-types\/([^/]+)\/questions$/))) {
      if (!manage) return new HttpError(403)
      const type = w.incidentTypes.find((o: any) => o.id === m![1])
      type.questions = body.questions.map((q: any, index: number) => ({ ...q, id: q.id ?? `q-${type.id}-${Date.now()}-${index}` }))
      return settings()
    }
    if ((m = key.match(/^PUT \/settings\/incident-types\/([^/]+)\/materials$/))) {
      if (!manage) return new HttpError(403)
      const type = w.incidentTypes.find((o: any) => o.id === m![1])
      type.materials = body.itemIds.map((id: string) => ({ id, name: this.state.inventory.find((item: any) => item.id === id)?.name ?? id }))
      return settings()
    }
    if ((m = key.match(/^(POST|PUT|DELETE) \/settings\/(ropes|incident-types)(?:\/([^/]+))?$/))) {
      if (!manage) return new HttpError(403)
      const list = m[2] === 'ropes' ? w.ropes : w.incidentTypes
      if (m[1] === 'POST') {
        if (list.some((o: any) => o.name.toLowerCase() === body.name.trim().toLowerCase())) return new HttpError(409)
        list.push({ id: `${m[2]}-${list.length + 1}`, name: body.name.trim(), position: list.length, active: true, questions: [] })
      } else if (m[3] === 'order') {
        list.forEach((o: any) => { o.position = body.ids.indexOf(o.id) })
      } else if (m[1] === 'PUT') {
        Object.assign(list.find((o: any) => o.id === m![3]), { name: body.name, active: body.active })
      } else {
        const index = list.findIndex((o: any) => o.id === m![3])
        if (used(m[2]!, m[3]!)) list[index].active = false
        else list.splice(index, 1)
      }
      return settings()
    }
    if (key === 'GET /days/today') return detail(today())
    if ((m = key.match(/^GET \/days\/(\d{4}-\d{2}-\d{2})$/))) return w.days[m[1]!] || m[1] === today() ? detail(m[1]!) : new HttpError(404)
    if ((m = key.match(/^PUT \/days\/(\d{4}-\d{2}-\d{2})(?:\/ropes\/([^/]+))?\/remark$/))) {
      const date = m[1]!
      if (date !== today() && (!manage || !w.days[date])) return new HttpError(date !== today() && !manage ? 403 : 404)
      const day = date === today() ? touch(date) : w.days[date]
      const text = body.text?.trim() || null
      if (m[2]) {
        const current = day.ropeRemarks[m[2]]
        if (current && current.version !== body.version) return new HttpError(409)
        if (text) day.ropeRemarks[m[2]] = { text, version: (current?.version ?? -1) + 1, by: me }
        else delete day.ropeRemarks[m[2]]
      } else {
        if (day.remark && day.remarkVersion !== body.version) return new HttpError(409)
        Object.assign(day, { remark: text, remarkVersion: day.remarkVersion + 1, remarkUpdatedBy: me })
      }
      return detail(date)
    }
    if ((m = key.match(/^PUT \/days\/(\d{4}-\d{2}-\d{2})\/ropes\/([^/]+)\/launches$/))) {
      const date = m[1]!
      if (date !== today() && (!manage || !w.days[date])) return new HttpError(date !== today() && !manage ? 403 : 404)
      if (!Number.isInteger(body.launches) || body.launches < 0 || body.launches > 9999) return new HttpError(400)
      const day = date === today() ? touch(date) : w.days[date]
      day.launches ??= {}
      if (body.launches) day.launches[m[2]!] = { count: body.launches, by: me }
      else delete day.launches[m[2]!]
      return detail(date)
    }
    if ((m = key.match(/^POST \/ropes\/([^/]+)\/launches$/))) {
      const day = touch(today())
      day.launches[m[1]!] = { count: (day.launches[m[1]!]?.count ?? 0) + 1, by: me }
      return detail(today())
    }
    if ((m = key.match(/^POST \/days\/(\d{4}-\d{2}-\d{2})\/trainings$/))) {
      const date = m[1]!
      const instructorId = body.instructorId ?? caller?.id
      if (instructorId === caller?.id ? !instructs(caller?.id) : !manage) return new HttpError(403)
      if (date !== today() && !manage) return new HttpError(403)
      if (!t.students.includes(body.studentId) || !instructs(instructorId)) return new HttpError(400)
      if (!Number.isInteger(body.launches) || body.launches < 1 || body.launches > 999) return new HttpError(400)
      if (t.trainings.some((row: any) => row.date === date && row.instructorId === instructorId && row.studentId === body.studentId)) return new HttpError(409)
      if (date === today()) {
        if (instructorId === caller?.id) touch(date)
        else w.days[date] ??= { remark: null, remarkVersion: 0, remarkUpdatedBy: null, ropeRemarks: {}, drivers: [], photos: [], incidents: [], launches: {} }
      } else if (!w.days[date]) {
        return new HttpError(404)
      }
      t.trainings.push({ id: `wtr-${Date.now()}`, date, instructorId, studentId: body.studentId, launches: body.launches })
      return detail(date)
    }
    if ((m = key.match(/^(PUT|DELETE) \/trainings\/([^/]+)$/))) {
      const row = t.trainings.find((candidate: any) => candidate.id === m![2])
      if (!row) return new HttpError(404)
      if (!manage && !(row.date === today() && row.instructorId === caller?.id)) return new HttpError(403)
      if (m[1] === 'PUT') row.launches = body.launches
      else t.trainings.splice(t.trainings.indexOf(row), 1)
      return detail(row.date)
    }
    if (key === 'POST /incidents') {
      // required questions have to be answered, as in the backend
      const type = w.incidentTypes.find((t: any) => t.id === body.typeId)
      const answers = (body.answers ?? []).map((a: any) => {
        const question = type.questions.find((q: any) => q.id === a.questionId)
        return { question: question.question, answerType: question.answerType, answer: a.answer }
      })
      if (type.questions.some((q: any) => q.required && !(body.answers ?? []).some((a: any) => a.questionId === q.id))) return new HttpError(400)
      touch(today()).incidents.push({ id: `wi-${Date.now()}`, ropeId: body.ropeId, typeId: body.typeId, driver: me, createdAt: new Date().toISOString(), comment: body.comment,
        answers, materials: [] })
      return detail(today())
    }
    if ((m = key.match(/^DELETE \/(incidents|photos)\/([^/]+)$/))) {
      const kind = m[1]!
      for (const [date, day] of Object.entries<any>(w.days)) {
        const index = day[kind].findIndex((e: any) => e.id === m![2])
        if (index < 0) continue
        const author = kind === 'incidents' ? day[kind][index].driver : day[kind][index].uploadedBy
        if (!manage && (date !== today() || author?.id !== me.id)) return new HttpError(403)
        day[kind].splice(index, 1)
        return detail(date)
      }
      return new HttpError(404)
    }
    if ((m = key.match(/^POST \/ropes\/([^/]+)\/photos$/))) {
      const filename = String(body ?? '').match(/filename="([^"]+)"/)?.[1] ?? null
      touch(today()).photos.push({ id: `wp-${Date.now()}`, ropeId: m[1], filename, contentType: 'image/jpeg', size: 100, uploadedBy: me, uploadedAt: new Date().toISOString() })
      return detail(today())
    }
    if ((m = key.match(/^GET \/photos\/([^/]+)$/))) {
      return new RawResponse('image/svg+xml', '<svg xmlns="http://www.w3.org/2000/svg" width="40" height="40"><rect width="40" height="40" fill="#0d9488"/></svg>')
    }
    return undefined
  }
}

class RawResponse {
  constructor(public contentType: string, public body: string | Buffer) {}
}

/** Small evaluations per area for the statistics page; the period is echoed back. */
function statisticsOf(area: string, query: URLSearchParams, retiredRopes: any[] = []) {
  const period = { from: query.get('from'), to: query.get('to') }
  const months = ['01', '02', '03', '04', '05', '06'].map(month => `${(query.get('from') ?? '2026').slice(0, 4)}-${month}`)
  const monthRows = (keys: string[]) => months.map((month, index) => ({ month, counts: Object.fromEntries(keys.map((key, k) => [key, (index + k) % 4])) }))
  const anna = { id: 'u-anna', name: 'Albers, Anna' }
  switch (area) {
    case 'winch': return {
      ...period, days: 12, launches: 340,
      incidentTypes: [{ id: 't1', name: 'Seilriss', active: true }, { id: 't2', name: 'Schlaufe', active: true }],
      incidents: { t1: 4, t2: 2 },
      ropes: [{ rope: { id: 'r1', name: 'Seil 1', active: true }, days: 12, launches: 200, incidents: { t1: 3, t2: 1 }, retiredOn: null },
        { rope: { id: 'r2', name: 'Seil 2', active: true }, days: 9, launches: 140, incidents: { t1: 1, t2: 1 }, retiredOn: null }],
      // the ropes retired in the winch book (every one, without looking at the period)
      retiredRopes,
      drivers: [{ driver: anna, days: 8, launches: 230, incidents: { t1: 3, t2: 0 } }],
      months: months.map((month, index) => ({ month, days: 2, launches: 40 + index * 10, incidents: { t1: index % 2, t2: index % 3 === 0 ? 1 : 0 } })),
    }
    case 'checklists': return {
      ...period, total: 20, completed: 18, approved: 15, inProgress: 2, averageApprovalHours: 5.5,
      aircraft: [{ aircraftId: 'a1', label: 'D-1234 · ASK 21', startCompleted: 9, endCompleted: 9, total: 20, notOkItems: 2 }],
      people: [{ person: anna, started: 10, submitted: 9, checkedItems: 80, approved: 0 }],
      notOkItems: [{ aircraftId: 'a1', label: 'D-1234 · ASK 21', text: 'Reifendruck prüfen', count: 2 }],
      months: monthRows(['START', 'END']),
    }
    case 'defects': return {
      ...period, reported: 6, resolved: 4, rejected: 1, signed: 3, openNow: 2, averageResolutionHours: 80, averageSignOffHours: 120,
      reportedByPriority: { LOW: 2, NORMAL: 3, HIGH: 1 }, resolutionHoursByPriority: { LOW: 100, NORMAL: 80, HIGH: 20 },
      aircraft: [{ aircraftId: 'a1', label: 'D-1234 · ASK 21', reported: 6, resolved: 4, openNow: 2, averageResolutionHours: 80 }],
      months: monthRows(['REPORTED', 'RESOLVED']), openAges: { UNDER_7: 1, UNDER_30: 1, UNDER_90: 0, OVER_90: 0 },
      oldestOpen: [{ id: 'd1', aircraftId: 'a1', label: 'D-1234 · ASK 21', title: 'Riss in der Haube', priority: 'HIGH', status: 'OPEN', reportedAt: '2026-05-01T10:00:00Z', ageDays: 20 }],
      reporters: [{ person: anna, count: 4 }], resolvers: [{ person: anna, count: 4 }],
    }
    case 'inventory': return {
      ...period, items: 4, byStatus: { OK: 2, LOW: 1, EMPTY: 1 },
      shortages: [{ id: 'i1', name: 'Öl', kind: 'CONSUMABLE', counting: 'COUNT', quantity: 1, minQuantity: 2, unit: 'l', status: 'LOW' }],
      consumption: [{ id: 'i1', name: 'Öl', unit: 'l', consumed: 6, consumedBooked: 2, restocked: 4 }],
      counters: [{ person: anna, count: 5 }], months: monthRows(['COUNTED', 'CONSUMED']),
    }
    case 'maintenance': return {
      ...period,
      totals: { visits: 1, workshopDays: 10, averagePlannedDays: 10, averageActualDays: 8, tasksDone: 5, averageTaskHours: 30, logbookRepairs: 2, logbookMaintenance: 3 },
      aircraft: [{ aircraftId: 'a1', label: 'D-1234 · ASK 21', visits: 1, workshopDays: 10, averagePlannedDays: 10, averageActualDays: 8, tasksDone: 5, averageTaskHours: 30, logbookRepairs: 2, logbookMaintenance: 3 }],
      visits: [{ id: 'w1', aircraftId: 'a1', label: 'D-1234 · ASK 21', startDate: '2026-03-01', endDate: '2026-03-10', plannedDays: 10, actualStart: '2026-03-02', actualEnd: '2026-03-09', actualDays: 8, taskCount: 5, doneCount: 5 }],
      taskPeople: [{ person: anna, count: 5 }], logbookPeople: [{ person: anna, count: 5 }],
      months: monthRows(['TASKS_DONE', 'REPAIR', 'MAINTENANCE', 'WORKSHOP_DAYS']),
    }
    case 'alarm': return {
      ...period, keyEvents: 30, keyEventsByStatus: { UNAUTHORIZED_KEY: 2, AUTHORIZED_KEY: 27, UNKNOWN_KEY: 1, NOT_IMPLEMENTED: 0 },
      armings: 25, disarmings: 26, alarms: 1, sabotages: 0, faults: 0, armedHours: 900,
      zoneAlarms: { zone1: 1, zone2: 0, zone3: 0, zone4: 0, zone5: 0, zone6: 0, zone7: 0, zone8: 0 },
      months: monthRows(['ARMED', 'DISARMED', 'ALARM', 'KEY']),
      activity: Array.from({ length: 7 }, (_, d) => Array.from({ length: 24 }, (_, h) => d >= 5 && h >= 8 && h <= 18 ? (h % 5) + 1 : 0)),
      keys: [{ key: 'XXXXXF1234', total: 27, byStatus: { UNAUTHORIZED_KEY: 0, AUTHORIZED_KEY: 27, UNKNOWN_KEY: 0, NOT_IMPLEMENTED: 0 }, lastUsed: '2026-05-01T18:00:00' }],
    }
    default: return query.get('planId') ? {
      from: '2026-05-01', to: '2026-09-30', publishedOnly: false, planId: query.get('planId'),
      services: [{ id: 's1', name: 'Frühdienst', active: true }, { id: 's2', name: 'Spätdienst', active: true }],
      entries: 6, activeParticipants: 2, averagePerActiveParticipant: 3,
      participants: [{ id: 'p1', name: 'Anna Albers', active: true, removed: false, total: 4, services: { s1: 3, s2: 1 }, first: '2026-05-02', last: '2026-06-20', availabilities: 6, deviation: 1 },
        { id: 'p2', name: 'Ben Becker', active: true, removed: false, total: 2, services: { s1: 2, s2: 0 }, first: '2026-05-03', last: '2026-06-13', availabilities: 4, deviation: -1 }],
      plans: [{ id: query.get('planId'), name: 'Sommer', published: true, serviceDays: 6, required: 8, assigned: 6, missing: 2 }],
      planOptions: [{ id: 'plan-published', name: 'Sommer', published: true, from: '2026-05-01', to: '2026-09-30' }],
    } : {
      ...period, publishedOnly: query.get('publishedOnly') !== 'false', planId: null,
      services: [{ id: 's1', name: 'Frühdienst', active: true }, { id: 's2', name: 'Spätdienst', active: true }],
      entries: 8, activeParticipants: 2, averagePerActiveParticipant: 4,
      participants: [{ id: 'p1', name: 'Anna Albers', active: true, removed: false, total: 5, services: { s1: 3, s2: 2 }, first: '2026-05-02', last: '2026-06-20', availabilities: 6, deviation: 1 },
        { id: 'p3', name: 'Clara Christ', active: true, removed: false, total: 3, services: { s1: 1, s2: 2 }, first: '2026-05-03', last: '2026-06-13', availabilities: 4, deviation: -1 }],
      plans: [{ id: 'plan1', name: 'Sommer', published: true, serviceDays: 8, required: 16, assigned: 8, missing: 8 }],
      planOptions: [{ id: 'plan-published', name: 'Sommer', published: true, from: '2026-05-01', to: '2026-09-30' }],
    }
  }
}

class HttpError {
  message = 'Fehler'
  constructor(public status: number) {}
}
