import { mockNuxtImport, mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import Kiosk from '~/pages/kiosk.vue'

const { mockNavigateTo } = vi.hoisted(() => ({ mockNavigateTo: vi.fn() }))
mockNuxtImport('navigateTo', () => mockNavigateTo)

const tiles = (page: Awaited<ReturnType<typeof mountSuspended>>) => page.findAll('[data-kiosk-tiles] a').map(tile => tile.attributes('href'))

beforeEach(() => {
  mockNavigateTo.mockClear()
  useKioskOperation().value = null
})

afterEach(() => {
  delete (globalThis as any).__winchNoAccess
  useKioskOperation().value = null
})

it ('Shows large tiles for every area while no operation is chosen and offers to choose one', async () => {
  await useUserStore().loginKiosk({ username: 'anna@example.org', pin: '123456' })
  const page = await mountSuspended(Kiosk, { route: '/kiosk' })

  expect(page.text()).toContain('anna@example.org')
  expect(tiles(page)).toEqual(['/maintenance/winch', '/operations', '/maintenance', '/maintenance/defects', '/maintenance/logbook', '/maintenance/schedule', '/maintenance/inventory'])
  expect(page.text()).toContain('Checklists')
  expect(page.text()).toContain('Report and work on defects')
  expect(page.html()).not.toContain('/request/list')

  expect(page.find('[data-kiosk-no-operation]').text()).toContain('No operation has been chosen for this device yet')
  await page.find('[data-kiosk-operation="workshop"]').trigger('click')
  expect(useKioskOperation().value).toBe('workshop')
  expect(document.cookie).toContain('kioskOperation=workshop')
  await vi.waitFor(() => expect(mockNavigateTo).toHaveBeenCalledWith('/maintenance/schedule'))
})

it ('Shows only the tiles of the operation of the device', async () => {
  useKioskOperation().value = 'flight'
  await useUserStore().loginKiosk({ username: 'anna@example.org', pin: '123456' })
  const page = await mountSuspended(Kiosk, { route: '/kiosk' })
  expect(tiles(page)).toEqual(['/operations', '/maintenance/defects', '/maintenance/logbook'])
  expect(page.find('[data-kiosk-no-operation]').exists()).toBe(false)
  expect(page.find('[data-kiosk-winch-closed]').exists()).toBe(false)
})

it ('Explains a missing winch book to members who are no winch drivers', async () => {
  useKioskOperation().value = 'winch'
  ;(globalThis as any).__winchNoAccess = true
  await useUserStore().loginKiosk({ username: 'anna@example.org', pin: '123456' })
  const page = await mountSuspended(Kiosk, { route: '/kiosk' })
  expect(tiles(page)).toEqual(['/operations', '/maintenance/defects', '/maintenance/logbook', '/maintenance/inventory'])
  expect(page.find('[data-kiosk-winch-closed]').text()).toContain('open to winch drivers and maintenance and operations administrators only')
})

it ('Shows the winch book first to winch drivers in the winch operation', async () => {
  useKioskOperation().value = 'winch'
  await useUserStore().loginKiosk({ username: 'anna@example.org', pin: '123456' })
  const page = await mountSuspended(Kiosk, { route: '/kiosk' })
  expect(tiles(page)).toEqual(['/maintenance/winch', '/operations', '/maintenance/defects', '/maintenance/logbook', '/maintenance/inventory'])
  expect(page.find('[data-kiosk-winch-closed]').exists()).toBe(false)
})
