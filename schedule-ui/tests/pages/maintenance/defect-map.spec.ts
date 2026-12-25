import { mountSuspended } from '@nuxt/test-utils/runtime'
import { expect, it, vi } from 'vitest'
import Defects from '~/pages/maintenance/defects.vue'

const stubs = { ConfirmationDialog: true }

const mountDefects = async (route: string) => {
  await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
  const page = await mountSuspended(Defects, { route, global: { stubs } })
  await vi.waitFor(() => expect(page.find('[data-aircraft-filter]').exists()).toBe(true))
  return page
}

it ('Shows the open defects of an aircraft with a schema on its damage map', async () => {
  const page = await mountDefects('/maintenance/defects?aircraft=a1&show=map')
  await vi.waitFor(() => expect(page.find('[data-defect-map]').exists()).toBe(true))
  // d1 is open and marked, d3 is done
  await vi.waitFor(() => expect(page.find('[data-pin="d1"]').exists()).toBe(true))
  expect(page.find('[data-pin="d3"]').exists()).toBe(false)
  expect(page.find('[data-view-button="TOP"]').text()).toContain('1')
  // the map takes the place of the list and its status filter
  expect(page.findAll('[data-defect]')).toHaveLength(0)
  expect(page.find('[data-status-filter="OPEN"]').exists()).toBe(false)

  await page.find('[data-pin="d1"]').trigger('click')
  await vi.waitFor(() => expect(useRoute().query.defect).toBe('d1'))
})

it ('Switches between list and map, and only for aircraft with a schema', async () => {
  const page = await mountDefects('/maintenance/defects?aircraft=a1')
  await vi.waitFor(() => expect(page.findAll('[data-defect]').length).toBeGreaterThan(0))
  // the list names the place of a marked defect
  expect(page.find('[data-defect="d1"] [data-defect-location]').text()).toBe('Left wing · Top')
  await page.find('[data-show-map]').trigger('click')
  await vi.waitFor(() => expect(useRoute().query.show).toBe('map'))

  const other = await mountDefects('/maintenance/defects?aircraft=a2&show=map')
  await vi.waitFor(() => expect(other.findAll('[data-defect]').length + other.findAll('p').length).toBeGreaterThan(0))
  expect(other.find('[data-show-map]').exists()).toBe(false)
  expect(other.find('[data-defect-map]').exists()).toBe(false)

  const all = await mountDefects('/maintenance/defects')
  await vi.waitFor(() => expect(all.findAll('[data-defect]').length).toBeGreaterThan(0))
  expect(all.find('[data-show-map]').exists()).toBe(false)
})
