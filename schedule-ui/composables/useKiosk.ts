// Kiosk mode: members sign in on a shared tablet with e-mail address and PIN. The session is a plain member limited
// to the maintenance and operations pages; the backend enforces the same limits.

export type LoginMode = 'regular' | 'kiosk'

const LOGIN_MODE_KEY = 'loginMode'

/** The kiosk start page with the tiles. */
export const KIOSK_HOME = '/kiosk'

// Pages a kiosk session may open: maintenance and operations as far as plain members reach them.
const KIOSK_PATHS: RegExp[] = [
  /^\/kiosk$/,
  /^\/login$/,
  /^\/permission-denied$/,
  // the own trophies (the toast links there)
  /^\/achievements$/,
  /^\/help(\/.+)?$/,
  /^\/maintenance$/,
  /^\/maintenance\/(defects|logbook|schedule|inventory)$/,
  /^\/maintenance\/winch(\/history|\/days\/[^/]+)?$/,
  /^\/operations$/,
  /^\/operations\/flight$/,
  /^\/operations\/checklist\/[^/]+\/[^/]+$/,
  /^\/operations\/checklists\/[^/]+$/
]
// the maintenance board of an aircraft, but not the administration pages next to it (the winch book settings are a tab
// of /settings, the former path /maintenance/winch/settings only redirects there)
const KIOSK_EXCLUDED = /^\/maintenance\/(templates|defect-overview)$/

// pages every kiosk session opens whatever operation was chosen
const KIOSK_ALWAYS = /^\/(kiosk|login|permission-denied|achievements|help(\/.+)?)$/

const normalize = (path: string) => path.length > 1 ? path.replace(/\/+$/, '') : path

/**
 * Whether a kiosk session may open the path: the maintenance and operations pages a plain member reaches and, once an
 * operation was chosen on the device, only the areas of that operation.
 */
export function isKioskPath(path: string, operation: KioskOperation | null = null) {
  const normalized = normalize(path)
  if (KIOSK_EXCLUDED.test(normalized)) {
    return false
  }
  if (!KIOSK_PATHS.some(pattern => pattern.test(normalized)) && !/^\/maintenance\/[^/]+$/.test(normalized)) {
    return false
  }
  if (!operation || KIOSK_ALWAYS.test(normalized)) {
    return true
  }
  const destination = activeKioskDestination(normalized)
  return !!destination && kioskOperation(operation).destinations.includes(destination)
}

/** The sign in mode chosen on this device (kept in the browser, regular by default). */
export function storedLoginMode(): LoginMode {
  try {
    return import.meta.client && localStorage.getItem(LOGIN_MODE_KEY) === 'kiosk' ? 'kiosk' : 'regular'
  } catch {
    return 'regular'
  }
}

export function storeLoginMode(mode: LoginMode) {
  try {
    if (import.meta.client) {
      localStorage.setItem(LOGIN_MODE_KEY, mode)
    }
  } catch {
    // private mode or blocked storage: the choice is just not remembered
  }
}


/** The areas of the kiosk mode (start page tiles and header navigation); `label`/`hint` are i18n keys. */
export const KIOSK_DESTINATIONS = [
  { to: '/maintenance/winch', icon: 'i-lucide-truck', label: 'nav.operations.winch', hint: 'kiosk.hints.winch', modules: ['WINCH'] },
  { to: '/operations/flight', icon: 'i-lucide-plane-takeoff', label: 'nav.operations.flight', hint: 'kiosk.hints.flight', modules: ['CHECKLISTS', 'WINCH'] },
  { to: '/operations', icon: 'i-lucide-clipboard-check', label: 'nav.operations.checklists', hint: 'kiosk.hints.checklists', modules: ['CHECKLISTS'] },
  { to: '/maintenance', icon: 'i-lucide-plane', label: 'nav.maintenance.overview', hint: 'kiosk.hints.maintenance', modules: ['MAINTENANCE'] },
  { to: '/maintenance/defects', icon: 'i-lucide-triangle-alert', label: 'nav.maintenance.defects', hint: 'kiosk.hints.defects', modules: ['DEFECTS'] },
  { to: '/maintenance/logbook', icon: 'i-lucide-notebook-pen', label: 'nav.logbook', hint: 'kiosk.hints.logbook', modules: EQUIPMENT_MODULES },
  { to: '/maintenance/schedule', icon: 'i-lucide-chart-gantt', label: 'nav.maintenance.schedule', hint: 'kiosk.hints.schedule', modules: ['MAINTENANCE'] },
  { to: '/maintenance/inventory', icon: 'i-lucide-package', label: 'nav.maintenance.inventory', hint: 'kiosk.hints.inventory', modules: ['INVENTORY'] }
] as const

export type KioskOperation = 'winch' | 'flight' | 'workshop'
export type KioskDestination = typeof KIOSK_DESTINATIONS[number]['to']

/**
 * The operations ("Betrieb") a kiosk tablet is used for, chosen per device: the page a kiosk session starts on and the
 * areas it reaches (in this order in the header and on the start page). `label`/`hint` are i18n keys.
 */
export const KIOSK_OPERATIONS: readonly {
  value: KioskOperation, icon: string, label: string, hint: string, start: KioskDestination, destinations: readonly KioskDestination[],
  // the bar of areas in the kiosk header; the winch operation has none, the winch book links checklists, defects,
  // logbook and inventory itself and the logo leads back to it
  areaMenu: boolean,
  // the module of its start page: the operation is only offered to clubs that use it
  module: string
}[] = [
  { value: 'winch', icon: 'i-lucide-truck', label: 'kiosk.operations.winch', hint: 'kiosk.operations.winchHint', start: '/maintenance/winch',
    destinations: ['/maintenance/winch', '/operations', '/maintenance/defects', '/maintenance/logbook', '/maintenance/inventory'], areaMenu: false, module: 'WINCH' },
  { value: 'flight', icon: 'i-lucide-plane-takeoff', label: 'kiosk.operations.flight', hint: 'kiosk.operations.flightHint', start: '/operations',
    destinations: ['/operations', '/operations/flight', '/maintenance/defects', '/maintenance/logbook'], areaMenu: true, module: 'CHECKLISTS' },
  { value: 'workshop', icon: 'i-lucide-wrench', label: 'kiosk.operations.workshop', hint: 'kiosk.operations.workshopHint', start: '/maintenance/schedule',
    destinations: ['/maintenance/schedule', '/maintenance', '/maintenance/defects', '/maintenance/logbook', '/maintenance/inventory'], areaMenu: true, module: 'MAINTENANCE' }
]

/** The operations of a club by its modules; all while they are unknown. */
export const availableKioskOperations = (modules: string[] | null | undefined) => KIOSK_OPERATIONS.filter(item => usesOneOf(modules, [item.module]))

export const kioskOperation = (value: KioskOperation) => KIOSK_OPERATIONS.find(item => item.value === value)!

const isKioskOperation = (value: unknown): value is KioskOperation => KIOSK_OPERATIONS.some(item => item.value === value)

/** The cookie keeping the operation of this device (not of the user): a year, the longest browsers keep a cookie anyway. */
export const KIOSK_OPERATION_COOKIE = 'kioskOperation'
const KIOSK_OPERATION_MAX_AGE = 60 * 60 * 24 * 365

/** The operation chosen on this device, null if none was chosen yet. */
export function storedKioskOperation(): KioskOperation | null {
  if (!import.meta.client) {
    return null
  }
  const value = document.cookie.split(';').map(part => part.trim().split('='))
    .find(([name]) => name === KIOSK_OPERATION_COOKIE)?.[1]
  return isKioskOperation(value) ? value : null
}

/** Keeps the operation on this device; null forgets it. */
export function storeKioskOperation(operation: KioskOperation | null) {
  if (import.meta.client) {
    document.cookie = `${KIOSK_OPERATION_COOKIE}=${operation ?? ''}; path=/; max-age=${operation ? KIOSK_OPERATION_MAX_AGE : 0}; SameSite=Lax`
  }
}

/** The operation of this device, shared by the header, the start page and the middleware; setting it stores the cookie. */
export function useKioskOperation() {
  const state = useState<KioskOperation | null>('kioskOperation', () => storedKioskOperation())
  return computed<KioskOperation | null>({
    get: () => state.value,
    set: (value) => {
      state.value = value
      storeKioskOperation(value)
    }
  })
}

/**
 * The areas of the kiosk for the operation (all without one); the winch book only for those who may use it (winch
 * drivers, winch book administrators), the flight operations only for flight directors, the others only if the club
 * uses their module.
 */
export function kioskDestinations(operation: KioskOperation | null, canUseWinch: boolean, modules: string[] | null = null, canRunFlightOperations = false) {
  const allowed = operation ? kioskOperation(operation).destinations : KIOSK_DESTINATIONS.map(item => item.to)
  return allowed.map(to => KIOSK_DESTINATIONS.find(item => item.to === to)!)
    .filter(item => (canUseWinch || item.to !== '/maintenance/winch') && (canRunFlightOperations || item.to !== '/operations/flight')
      && usesOneOf(modules, item.modules))
}

/**
 * Where a kiosk session starts: the start page of the operation; the tiles if none was chosen or the winch book is
 * closed to the user (the tiles explain why) or the club does not use the operation any more.
 */
export function kioskStartPath(operation: KioskOperation | null, canUseWinch: boolean, modules: string[] | null = null): string {
  if (!operation) {
    return KIOSK_HOME
  }
  const { start, module } = kioskOperation(operation)
  return (start === '/maintenance/winch' && !canUseWinch) || !usesOneOf(modules, [module]) ? KIOSK_HOME : start
}

/** The destination a path belongs to: the longest matching one (an aircraft board belongs to the maintenance overview). */
export function activeKioskDestination(path: string) {
  return [...KIOSK_DESTINATIONS]
    .filter(item => path === item.to || path.startsWith(`${item.to}/`))
    .sort((a, b) => b.to.length - a.to.length)[0]?.to ?? null
}
