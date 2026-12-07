import { mockNuxtImport, mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import KioskHeader from '~/components/kiosk-header.vue'

const { mockNavigateTo } = vi.hoisted(() => ({ mockNavigateTo: vi.fn() }))
mockNuxtImport('navigateTo', () => mockNavigateTo)

beforeEach(async () => {
  mockNavigateTo.mockClear()
  useKioskOperation().value = null
  await useUserStore().loginKiosk({ username: 'anna@example.org', pin: '123456' })
})

afterEach(() => {
  delete (globalThis as any).__winchNoAccess
  useKioskOperation().value = null
})

const navLinks = (header: Awaited<ReturnType<typeof mountSuspended>>) => header.findAll('nav a').map(link => link.attributes('href'))
// the menu renders into a portal: its items are read from the component
const operationItems = (header: Awaited<ReturnType<typeof mountSuspended>>) =>
  (header.findComponent({ name: 'UDropdownMenu' }).props('items') as any[][])[0]!

it ('Offers only maintenance and operations, no bug list, notifications or personal settings', async () => {
  const header = await mountSuspended(KioskHeader, { route: '/maintenance/defects' })
  const links = header.findAll('nav a').map(link => link.attributes('href'))
  expect(links).toEqual(['/maintenance/winch', '/operations', '/maintenance', '/maintenance/defects', '/maintenance/logbook', '/maintenance/schedule', '/maintenance/inventory'])
  expect(header.html()).not.toContain('/request/list')
  expect(header.html()).not.toContain('/profile')
  expect(header.html()).not.toContain('/maintenance/templates')
  expect(header.html()).not.toContain('/operations/archive')
  expect(header.find('[data-notification-bell]').exists()).toBe(false)
  expect(header.find('[data-kiosk-user]').text()).toBe('anna@example.org')
  expect(header.text()).toContain('Kiosk')
  expect(header.find('nav a[aria-current="page"]').attributes('href')).toBe('/maintenance/defects')
})

it ('Logs out with the button', async () => {
  const header = await mountSuspended(KioskHeader, { route: '/maintenance' })
  await header.find('[data-kiosk-logout]').trigger('click')
  await vi.waitFor(() => expect(mockNavigateTo).toHaveBeenCalledWith('/login'))
  expect(useUserStore().isLoggedIn).toBe(false)
})

it ('Offers the own trophies', async () => {
  const header = await mountSuspended(KioskHeader, { route: '/achievements' })
  const button = header.find('[data-kiosk-achievements]')
  expect(button.attributes('href')).toBe('/achievements')
  expect(button.attributes('aria-label')).toBe('My trophies')
})

it ('Offers only the areas of the operation of the device', async () => {
  useKioskOperation().value = 'workshop'
  const header = await mountSuspended(KioskHeader, { route: '/maintenance/schedule' })
  expect(navLinks(header)).toEqual(['/maintenance/schedule', '/maintenance', '/maintenance/defects', '/maintenance/logbook', '/maintenance/inventory'])
  expect(header.find('[data-kiosk-operation-menu]').text()).toContain('Workshop operation')
})

it ('Has no bar of areas in the winch operation, the logo leads back to the winch book', async () => {
  useKioskOperation().value = 'winch'
  const header = await mountSuspended(KioskHeader, { route: '/maintenance/logbook' })
  expect(header.find('nav').exists()).toBe(false)
  expect(header.find('[data-kiosk-home]').attributes('href')).toBe('/maintenance/winch')
  expect(header.find('[data-kiosk-operation-menu]').text()).toContain('Winch operation')
  expect(header.find('[data-kiosk-logout]').exists()).toBe(true)
})

it ('Leads members who are no winch drivers in the winch operation to the tiles', async () => {
  (globalThis as any).__winchNoAccess = true
  await useUserStore().loginKiosk({ username: 'anna@example.org', pin: '123456' })
  useKioskOperation().value = 'winch'
  const header = await mountSuspended(KioskHeader, { route: '/kiosk' })
  expect(header.find('nav').exists()).toBe(false)
  expect(header.find('[data-kiosk-home]').attributes('href')).toBe('/kiosk')
})

it ('Keeps the logo on the tiles in the other operations', async () => {
  useKioskOperation().value = 'flight'
  const header = await mountSuspended(KioskHeader, { route: '/operations' })
  expect(header.find('[data-kiosk-home]').attributes('href')).toBe('/kiosk')
  expect(navLinks(header)).toEqual(['/operations', '/maintenance/defects', '/maintenance/logbook'])
})

it ('Changes the operation of the device and opens its start page', async () => {
  useKioskOperation().value = 'flight'
  const header = await mountSuspended(KioskHeader, { route: '/operations' })
  const items = operationItems(header)
  expect(items.map(item => item.label)).toEqual(['Winch operation', 'Flight operation', 'Workshop operation'])
  expect(items.map(item => item.checked)).toEqual([false, true, false])

  await items[0].onSelect()
  expect(useKioskOperation().value).toBe('winch')
  expect(document.cookie).toContain('kioskOperation=winch')
  expect(mockNavigateTo).toHaveBeenCalledWith('/maintenance/winch')
  await vi.waitFor(() => expect(header.find('nav').exists()).toBe(false))

  await operationItems(header)[2].onSelect()
  expect(mockNavigateTo).toHaveBeenCalledWith('/maintenance/schedule')
})

it ('Asks for an operation while none is chosen', async () => {
  const header = await mountSuspended(KioskHeader, { route: '/kiosk' })
  expect(header.find('[data-kiosk-operation-menu]').text()).toContain('Choose operation')
  expect(operationItems(header).every(item => !item.checked)).toBe(true)
})
