import { mountSuspended } from '@nuxt/test-utils/runtime'
import { expect, it, vi } from 'vitest'
import MaintenanceIndex from '~/pages/maintenance/index.vue'

const login = (username: string) => useUserStore().login({ username, password: 'howwouldiknow' })

it ('Lists the aircraft with their progress for every user', async () => {
  await login('testuser')
  const page = await mountSuspended(MaintenanceIndex)

  await vi.waitFor(() => expect(page.html()).toContain('D-1234'))
  expect(page.html()).toContain('ASK 21')
  expect(page.html()).toContain('1 of 4 done')
  expect(page.html()).toContain('2 open defects')
  expect(page.html()).toContain('3 tasks without workshop period')
  expect(page.html()).toContain('href="/maintenance/a2?visit=none"')
  // only aircraft: one group without a category heading
  expect(page.findAll('[data-category]').map(group => group.attributes('data-category'))).toEqual(['AIRCRAFT'])
  expect(page.find('[data-category] h2').exists()).toBe(false)
})

it ('Links every running or upcoming workshop visit and finished ones only on request', async () => {
  await login('testuser')
  const page = await mountSuspended(MaintenanceIndex)
  await vi.waitFor(() => expect(page.find('[data-visit="s1"]').exists()).toBe(true))

  expect(page.find('[data-visit="s1"]').attributes('href')).toBe('/maintenance/a1?visit=s1')
  expect(page.find('[data-visit="s1"]').text()).toContain('Running')
  expect(page.find('[data-visit="s2"]').attributes('href')).toBe('/maintenance/a2?visit=s2')
  expect(page.find('[data-visit="s0"]').exists()).toBe(false)

  const toggle = page.find('[data-aircraft="a1"] [data-show-past]')
  expect(toggle.text()).toBe('Show 1 finished visit')
  await toggle.trigger('click')
  await vi.waitFor(() => expect(page.find('[data-visit="s0"]').exists()).toBe(true))
  expect(page.find('[data-visit="s0"]').attributes('href')).toBe('/maintenance/a1?visit=s0')
  expect(page.find('[data-visit="s0"]').text()).toContain('Jahresnachprüfung')
  // no finished visits, no toggle
  expect(page.find('[data-aircraft="a2"] [data-show-past]').exists()).toBe(false)
})

it ('Offers the administration only to maintenance administrators', async () => {
  await login('testuser')
  const userPage = await mountSuspended(MaintenanceIndex)
  expect(userPage.html()).not.toContain('Add aircraft')
  expect(userPage.html()).not.toContain('/maintenance/templates')

  await login('testmaintenanceadmin')
  const adminPage = await mountSuspended(MaintenanceIndex)
  expect(adminPage.html()).toContain('Add aircraft')
  expect(adminPage.html()).toContain('/maintenance/templates')
})

it ('Leads from the cards to the defects and the damage map of an aircraft', async () => {
  await login('testuser')
  const page = await mountSuspended(MaintenanceIndex, { route: '/maintenance' })
  await vi.waitFor(() => expect(page.find('[data-aircraft="a1"] [data-card-defects]').exists()).toBe(true))
  expect(page.find('[data-aircraft="a1"] [data-card-defects]').attributes('href')).toBe('/maintenance/defects?aircraft=a1')
  expect(page.find('[data-aircraft="a1"] [data-card-map]').attributes('href')).toBe('/maintenance/defects?aircraft=a1&show=map')
  // also without open defects; a map only with a schema
  expect(page.find('[data-aircraft="a2"] [data-card-defects]').text()).toBe('No open defects')
  expect(page.find('[data-aircraft="a2"] [data-card-map]').exists()).toBe(false)
  expect(page.find('[data-edit-aircraft]').exists()).toBe(false)
  expect(page.html()).not.toContain('/maintenance/defect-overview')
})

it ('Edits an aircraft from its card and stays on the page', async () => {
  await login('testmaintenanceadmin')
  const page = await mountSuspended(MaintenanceIndex, { route: '/maintenance' })
  await vi.waitFor(() => expect(page.find('[data-aircraft="a1"] [data-edit-aircraft]').exists()).toBe(true))
  expect(page.html()).toContain('/maintenance/defect-overview')
  await page.find('[data-aircraft="a1"] [data-edit-aircraft]').trigger('click')
  const form = page.findComponent({ name: 'MaintenanceAircraftForm' })
  expect(form.props()).toMatchObject({ open: true, aircraft: { id: 'a1' } })
  form.vm.$emit('saved', form.props('aircraft'))
  await new Promise(resolve => setTimeout(resolve, 50))
  expect(useRoute().path).toBe('/maintenance')
  page.unmount()
})

it ('Shows the photo and the manual on the cards', async () => {
  await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
  const page = await mountSuspended(MaintenanceIndex, { route: '/maintenance' })
  await vi.waitFor(() => expect(page.find('[data-aircraft="a1"] [data-aircraft-photo="ph-a1"]').exists()).toBe(true))
  expect(page.find('[data-aircraft="a1"] [data-manual-link]').attributes('href')).toBe('https://example.com/ask21.pdf')
  expect(page.find('[data-aircraft="a2"] [data-aircraft-photo]').exists()).toBe(false)
})
