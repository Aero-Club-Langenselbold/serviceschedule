import { afterEach, describe, expect, it } from 'vitest'
import { activeKioskDestination, isKioskPath, kioskDestinations, kioskStartPath, KIOSK_DESTINATIONS, KIOSK_OPERATIONS, storedKioskOperation, storedLoginMode, storeKioskOperation, storeLoginMode } from '~/composables/useKiosk'

describe('isKioskPath', () => {
  it.each([
    '/kiosk', '/login', '/maintenance', '/maintenance/', '/maintenance/defects', '/maintenance/logbook', '/maintenance/schedule', '/maintenance/inventory',
    '/maintenance/a1', '/operations', '/operations/flight', '/operations/checklist/a1/start', '/operations/checklists/c1',
    '/maintenance/winch', '/maintenance/stocktaking', '/maintenance/winch/days/2026-11-20', '/achievements'
  ])('opens %s', path => expect(isKioskPath(path)).toBe(true))

  it.each([
    '/', '/profile', '/request/list', '/settings', '/users/list', '/plan/mine', '/plan/list', '/members/list', '/alarm/list',
    '/maintenance/templates', '/maintenance/defect-overview', '/operations/archive', '/operations/print/a1/START', '/maintenance/winch/settings'
  ])('closes %s', path => expect(isKioskPath(path)).toBe(false))
})

describe('activeKioskDestination', () => {
  it('picks the most specific area', () => {
    expect(activeKioskDestination('/maintenance')).toBe('/maintenance')
    expect(activeKioskDestination('/maintenance/a1')).toBe('/maintenance')
    expect(activeKioskDestination('/maintenance/defects')).toBe('/maintenance/defects')
    expect(activeKioskDestination('/maintenance/logbook')).toBe('/maintenance/logbook')
    expect(activeKioskDestination('/maintenance/winch/days/2026-11-20')).toBe('/maintenance/winch')
    expect(activeKioskDestination('/operations/checklist/a1/start')).toBe('/operations')
    expect(activeKioskDestination('/operations/flight')).toBe('/operations/flight')
    expect(activeKioskDestination('/kiosk')).toBeNull()
  })
})

describe('login mode', () => {
  afterEach(() => localStorage.removeItem('loginMode'))

  it('is regular until kiosk is chosen on the device', () => {
    expect(storedLoginMode()).toBe('regular')
    storeLoginMode('kiosk')
    expect(storedLoginMode()).toBe('kiosk')
    storeLoginMode('regular')
    expect(storedLoginMode()).toBe('regular')
  })
})


describe('operation of the device', () => {
  afterEach(() => storeKioskOperation(null))

  it('is kept in a cookie for a year, not in the storage of the user', () => {
    expect(storedKioskOperation()).toBeNull()
    storeKioskOperation('flight')
    expect(storedKioskOperation()).toBe('flight')
    expect(document.cookie).toContain('kioskOperation=flight')
    expect(localStorage.getItem('kioskOperation')).toBeNull()
    storeKioskOperation('workshop')
    expect(storedKioskOperation()).toBe('workshop')
    storeKioskOperation(null)
    expect(storedKioskOperation()).toBeNull()
  })

  it('ignores values it does not know', () => {
    document.cookie = 'kioskOperation=party; path=/'
    expect(storedKioskOperation()).toBeNull()
  })

  it('survives a sign out (it belongs to the device)', async () => {
    useKioskOperation().value = 'winch'
    await useUserStore().loginKiosk({ username: 'anna@example.org', pin: '123456' })
    await useUserStore().logout()
    expect(storedKioskOperation()).toBe('winch')
  })

  it('shares the choice between the components of the app', () => {
    const header = useKioskOperation()
    const page = useKioskOperation()
    header.value = 'workshop'
    expect(page.value).toBe('workshop')
    expect(storedKioskOperation()).toBe('workshop')
  })
})

describe('operations', () => {
  it('start on winch book, checklists and workshop schedule', () => {
    expect(kioskStartPath('winch', true)).toBe('/maintenance/winch')
    expect(kioskStartPath('flight', true)).toBe('/operations')
    expect(kioskStartPath('workshop', true)).toBe('/maintenance/schedule')
    expect(kioskStartPath(null, true)).toBe('/kiosk')
  })

  it('start on the tiles when the winch book is closed to the member', () => {
    expect(kioskStartPath('winch', false)).toBe('/kiosk')
    expect(kioskStartPath('flight', false)).toBe('/operations')
  })

  it('offer their areas, the winch book only to winch drivers, the flight operations only to flight directors', () => {
    const paths = (operation: Parameters<typeof kioskDestinations>[0], canUseWinch = true, canRunFlight = true) =>
      kioskDestinations(operation, canUseWinch, null, canRunFlight).map(item => item.to)
    expect(paths('winch')).toEqual(['/maintenance/winch', '/operations', '/maintenance/defects', '/maintenance/logbook', '/maintenance/inventory'])
    expect(paths('winch', false)).toEqual(['/operations', '/maintenance/defects', '/maintenance/logbook', '/maintenance/inventory'])
    expect(paths('flight')).toEqual(['/operations', '/operations/flight', '/maintenance/defects', '/maintenance/logbook'])
    expect(paths('flight', true, false)).toEqual(['/operations', '/maintenance/defects', '/maintenance/logbook'])
    expect(paths('workshop')).toEqual(['/maintenance/schedule', '/maintenance', '/maintenance/defects', '/maintenance/logbook', '/maintenance/inventory'])
    expect(paths(null)).toEqual(KIOSK_DESTINATIONS.map(item => item.to))
    expect(paths(null, false)).not.toContain('/maintenance/winch')
  })

  it('start on one of their own areas', () => {
    for (const operation of KIOSK_OPERATIONS) {
      expect(operation.destinations).toContain(operation.start)
      expect(isKioskPath(operation.start, operation.value)).toBe(true)
    }
  })

  it('limit the paths of a kiosk session', () => {
    expect(isKioskPath('/maintenance/winch/days/2026-11-20', 'winch')).toBe(true)
    expect(isKioskPath('/maintenance/winch/days/2026-11-20', 'flight')).toBe(false)
    expect(isKioskPath('/maintenance/a1', 'workshop')).toBe(true)
    expect(isKioskPath('/maintenance/a1', 'winch')).toBe(false)
    expect(isKioskPath('/maintenance/inventory', 'winch')).toBe(true)
    expect(isKioskPath('/maintenance/inventory', 'flight')).toBe(false)
    expect(isKioskPath('/operations/checklist/a1/start', 'flight')).toBe(true)
    expect(isKioskPath('/operations/checklist/a1/start', 'workshop')).toBe(false)
    // pages outside the kiosk stay closed in every operation, the start page and the trophies open in every one
    for (const operation of KIOSK_OPERATIONS) {
      expect(isKioskPath('/maintenance/templates', operation.value)).toBe(false)
      expect(isKioskPath('/profile', operation.value)).toBe(false)
      expect(isKioskPath('/kiosk', operation.value)).toBe(true)
      expect(isKioskPath('/achievements', operation.value)).toBe(true)
      expect(isKioskPath('/login', operation.value)).toBe(true)
    }
  })
})
