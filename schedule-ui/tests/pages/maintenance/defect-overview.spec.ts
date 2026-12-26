import { mountSuspended } from '@nuxt/test-utils/runtime'
import { expect, it, vi } from 'vitest'
import DefectOverviewCard from '~/components/maintenance/defect-overview.vue'
import DefectOverview from '~/pages/maintenance/defect-overview.vue'
import type { Aircraft, Defect } from '~/types/maintenance'

const stubs = { ConfirmationDialog: true }

it ('Shows every aircraft with its open defects, also without a schema', async () => {
  await useUserStore().login({ username: 'testmaintenanceadmin', password: 'howwouldiknow' })
  const page = await mountSuspended(DefectOverview, { route: '/maintenance/defect-overview', global: { stubs } })
  await vi.waitFor(() => expect(page.findAll('[data-overview]').map(card => card.attributes('data-overview'))).toEqual(['a1', 'a2']))
  const first = page.find('[data-overview="a1"]')
  expect(first.findAll('[data-schema-view]').map(view => view.attributes('data-schema-view'))).toEqual(['TOP', 'BOTTOM', 'LEFT', 'RIGHT'])
  expect(first.find('[data-open-count]').text()).toBe('1 open defect')
  // d3 is done
  expect(first.findAll('[data-pin]').map(pin => pin.attributes('data-pin'))).toEqual(['d1'])

  await first.find('[data-pin="d1"]').trigger('click')
  expect(page.findComponent({ name: 'MaintenanceDefectDetail' }).props()).toMatchObject({ open: true, defectId: 'd1' })

  await page.find('[data-overview="a2"] [data-create-schema]').trigger('click')
  expect(page.findComponent({ name: 'MaintenanceAircraftForm' }).props()).toMatchObject({ open: true, aircraft: { id: 'a2' } })
  page.unmount()
})

it ('Lists the open defects that cannot be drawn', async () => {
  const { data: aircraft } = await useAPI<Aircraft[]>('/maintenance/aircraft', { method: 'GET' })
  const { data: defects } = await useAPI<Defect[]>('/maintenance/defects', { method: 'GET' })
  const [a1] = aircraft.value as Aircraft[]
  const marked = (defects.value as Defect[]).find(defect => defect.id === 'd1')!
  const unmarked = { ...marked, id: 'd9', title: 'Geräusch', location: null }
  const card = await mountSuspended(DefectOverviewCard, { props: { aircraft: a1!, defects: [marked, unmarked] } })
  expect(card.findAll('[data-unplaced-defect]').map(button => button.attributes('data-unplaced-defect'))).toEqual(['d9'])
  await card.find('[data-unplaced-defect="d9"]').trigger('click')
  expect(card.emitted('open')).toEqual([['d9']])

  // without schema nothing is drawn, so all of them are listed
  const plain = await mountSuspended(DefectOverviewCard, { props: { aircraft: { ...a1!, schema: null }, defects: [marked, unmarked] } })
  expect(plain.findAll('[data-unplaced-defect]')).toHaveLength(2)
})
