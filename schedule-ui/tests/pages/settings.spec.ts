import { mountSuspended } from '@nuxt/test-utils/runtime'
import { expect, it, vi } from 'vitest'
import Settings from '~/pages/settings.vue'

const stubs = { ConfirmationDialog: true }

const mountAs = async (username: string, route = '/settings') => {
  await useUserStore().login({ username, password: 'howwouldiknow' })
  return mountSuspended(Settings, { route, global: { stubs } })
}

const tabs = (page: Awaited<ReturnType<typeof mountAs>>) => page.findAll('[role="tab"]').map(tab => tab.text())

it ('Shows administrators every tab and starts with the club', async () => {
  const page = await mountAs('testadmin')
  expect(tabs(page)).toEqual(['Club', 'Service plan administration', 'Winch book', 'Operations', 'Events', 'Flight preparation'])
  expect(page.find('[data-club-settings]').exists()).toBe(true)
  await vi.waitFor(() => expect(page.find('[data-admin-settings]').exists()).toBe(true))
  expect(page.find('[data-winch-settings]').exists()).toBe(false)
})

it ('Shows one section at a time and keeps the others', async () => {
  const page = await mountAs('testadmin', '/settings?tab=club&section=export')
  const visible = (selector: string) => (page.find(selector).element as HTMLElement).style.display !== 'none'
  expect(page.findAll('[data-settings-section]').map(button => button.text())).toEqual(['General', 'Sign in', 'WhatsApp', 'Administrators', 'Alarm system', 'Data export', 'Log'])
  expect(visible('[data-club-export]')).toBe(true)
  expect(visible('[data-club-settings]')).toBe(false)

  await page.find('[data-settings-section="general"]').trigger('click')
  expect(visible('[data-club-settings]')).toBe(true)
  expect(visible('[data-club-export]')).toBe(false)
  expect(page.find('[data-settings-section="general"]').attributes('aria-current')).toBe('true')
})

it ('Starts with the first section for an unknown one', async () => {
  const page = await mountAs('testadmin', '/settings?tab=winch&section=export')
  await vi.waitFor(() => expect(page.find('[data-option-list="ropes"]').exists()).toBe(true))
  expect(page.find('[data-settings-section="links"]').attributes('aria-current')).toBe('true')
  expect((page.find('[data-option-list="ropes"]').element as HTMLElement).style.display).toBe('none')
})

it ('Opens the tab named in the URL', async () => {
  const page = await mountAs('testadmin', '/settings?tab=winch')
  await vi.waitFor(() => expect(page.find('[data-option-list="ropes"]').exists()).toBe(true))
  expect(page.find('[data-admin-settings]').exists()).toBe(false)
})

it.each([['testoperationsadmin', ['Winch book', 'Operations']], ['testmaintenanceadmin', ['Winch book']]])('Shows %s only the winch book and the operations', async (username, expected) => {
  // even when the URL asks for the administration
  const page = await mountAs(username, '/settings?tab=admin')
  expect(tabs(page)).toEqual(expected)
  await vi.waitFor(() => expect(page.find('[data-option-list="ropes"]').exists()).toBe(true))
  expect(page.find('[data-admin-settings]').exists()).toBe(false)
})

it ('Shows schedule administrators only the service plan administration', async () => {
  const page = await mountAs('testscheduleadmin', '/settings?tab=admin')
  expect(tabs(page)).toEqual(['Service plan administration'])
  await vi.waitFor(() => expect(page.find('[data-schedule-settings]').exists()).toBe(true))
  expect(page.find('[data-admin-settings]').exists()).toBe(false)
  expect(page.find('[data-winch-settings]').exists()).toBe(false)
})

it ('Shows flight preparation administrators only the interfaces', async () => {
  const page = await mountAs('testflightprepadmin', '/settings?tab=admin')
  expect(tabs(page)).toEqual(['Flight preparation'])
  await vi.waitFor(() => expect(page.find('[data-flight-preparation-settings] h2').exists()).toBe(true))
  expect(page.findAll('[data-settings-section]').map(button => button.text())).toEqual(['Aviation data', 'Aircraft', 'Weather', 'Maps'])
})

it ('Lets operations administrators choose the services of flight directors and flight instructors', async () => {
  const page = await mountAs('testoperationsadmin', '/settings?tab=operations')
  await vi.waitFor(() => expect(page.find('[data-operations-roles]').exists()).toBe(true))
  expect(page.find('[data-flight-director-services]').exists()).toBe(true)
  expect(page.find('[data-flight-instructor-services]').exists()).toBe(true)
})
