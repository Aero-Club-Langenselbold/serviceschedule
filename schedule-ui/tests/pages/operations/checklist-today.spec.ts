import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { expect, it, vi } from 'vitest'
import Today from '~/pages/operations/checklist/[aircraftId]/[kind].vue'

const mountToday = async (route: string, username = 'testuser') => {
  await useUserStore().login({ username, password: 'howwouldiknow' })
  const page = await mountSuspended(Today, { route })
  await flushPromises()
  return page
}

it ('The fixed link opens the checklist of today', async () => {
  const page = await mountToday('/operations/checklist/a1/start')
  await vi.waitFor(() => expect(page.find('[data-checklist-header]').exists()).toBe(true))
  expect(page.text()).toContain('Start of operations')
  expect(page.text()).toContain('D-1234 · ASK 21')
  expect(page.find('[data-created-by]').text()).toContain('Albers, Anna')
  expect(page.findAll('[data-item]')).toHaveLength(2)
})

const calls = () => (globalThis as any).__apiCalls as { url: string, options: any }[]

it ('Shows a checklist not started yet ready to fill in; the first item starts it and records the starter', async () => {
  const page = await mountToday('/operations/checklist/a1/end')
  await vi.waitFor(() => expect(page.find('[data-not-started]').exists()).toBe(true))
  expect(page.find('[data-checklist-status]').text()).toBe('Not started yet')
  expect(page.find('[data-not-started]').text()).toContain('recorded as the recorder')
  expect(page.find('[data-created-by]').exists()).toBe(false)
  expect(page.find('[data-item="0"]').text()).toContain('Abdeckung drauf')
  // nothing is sent by opening it
  expect(calls().some(call => call.url.includes('/today/items/'))).toBe(false)

  await page.find('[data-item="0"] [data-result="OK"]').trigger('click')
  await vi.waitFor(() => expect(page.find('[data-created-by]').exists()).toBe(true))
  const call = calls().find(candidate => candidate.url === '/operations/aircraft/a1/checklists/END/today/items/0')!
  expect(call.options).toMatchObject({ method: 'PUT', body: { result: 'OK' } })
  expect(page.find('[data-created-by]').text()).toContain('testuser')
  expect(page.find('[data-checklist-status]').text()).toBe('In progress')
})

it ('Loads the checklist of somebody else who started it at the same moment', async () => {
  const page = await mountToday('/operations/checklist/a1/end')
  await vi.waitFor(() => expect(page.find('[data-not-started]').exists()).toBe(true))
  ;(globalThis as any).__todayStatus = 409
  const loads = calls().filter(call => call.url === '/operations/aircraft/a1/checklists/END/today').length
  await page.find('[data-item="0"] [data-result="OK"]').trigger('click')
  await vi.waitFor(() => expect(calls().filter(call => call.url === '/operations/aircraft/a1/checklists/END/today').length).toBe(loads + 1))
  delete (globalThis as any).__todayStatus
})

it ('Tells when an aircraft has no such checklist', async () => {
  const page = await mountToday('/operations/checklist/a2/start')
  await vi.waitFor(() => expect(page.find('[data-no-template]').exists()).toBe(true))
})

it ('Shows an error for unknown aircraft and kinds', async () => {
  expect((await mountToday('/operations/checklist/missing/start')).text()).toContain('Checklist not found')
  expect((await mountToday('/operations/checklist/a1/lunch')).text()).toContain('Checklist not found')
})

it ('Offers the QR code to those who maintain the checklists', async () => {
  expect((await mountToday('/operations/checklist/a1/start')).text()).not.toContain('Print QR code')
  expect((await mountToday('/operations/checklist/a1/start', 'testoperationsadmin')).text()).toContain('Print QR code')
})

it ('Shows the known open defects of the aircraft above the checklist', async () => {
  const page = await mountToday('/operations/checklist/a1/start')
  await vi.waitFor(() => expect(page.find('[data-open-defects]').exists()).toBe(true))
  // open and in progress only: the done one of the same aircraft is left out
  expect(page.findAll('[data-open-defects] [data-defect]').map(row => row.attributes('data-defect'))).toEqual(['d1'])
  expect(page.find('[data-open-defects]').text()).toContain('Riss in der Haube')
  expect(page.find('[data-open-defects] [data-defect="d1"] a').attributes('href')).toBe('/maintenance/defects?aircraft=a1&defect=d1')
  // d1 is marked on the drawing: the damage map is offered and the place named
  expect(page.find('[data-open-map]').attributes('href')).toBe('/maintenance/defects?aircraft=a1&show=map')
  expect(page.find('[data-open-defects] [data-defect="d1"]').text()).toContain('Left wing · Top')
})

it ('Shows the open defects also before the checklist is started', async () => {
  const page = await mountToday('/operations/checklist/a1/end')
  await vi.waitFor(() => expect(page.find('[data-not-started]').exists()).toBe(true))
  await vi.waitFor(() => expect(page.find('[data-open-defects]').exists()).toBe(true))
})
