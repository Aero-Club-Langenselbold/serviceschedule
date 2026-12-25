import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { expect, it, vi } from 'vitest'
import DefectForm from '~/components/maintenance/defect-form.vue'
import DefectDetail from '~/components/maintenance/defect-detail.vue'
import AircraftForm from '~/components/maintenance/aircraft-form.vue'
import AircraftSchemaViews from '~/components/maintenance/aircraft-schema-views.vue'
import type { Aircraft } from '~/types/maintenance'
import { SCHEMA_PRESETS } from '~/composables/useAircraftSchema'

const calls = () => (globalThis as any).__apiCalls as { url: string, options: any }[]
const body = () => document.body
const button = (label: string) => [...body().querySelectorAll('button')].find(candidate => candidate.textContent?.trim() === label) as HTMLButtonElement | undefined
const press = (element: Element, key: string) => element.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true }))

it ('Marks the place of a new defect on the drawing of its aircraft and sends it', async () => {
  await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
  const wrapper = await mountSuspended(DefectForm, { props: { aircraftId: 'a1', open: true } })
  await vi.waitFor(() => expect(body().querySelector('#defect-form [data-location-picker]')).not.toBeNull())
  // the other open defect of the aircraft shows, so nobody marks it twice
  expect(body().querySelector('#defect-form [data-pin="d1"]')).not.toBeNull()
  expect(body().querySelector('#defect-form [data-location-label]')).toBeNull()

  // the bottom view, the right wing chosen with the keyboard (its middle)
  ;(body().querySelector('#defect-form [data-view-button="BOTTOM"]') as HTMLButtonElement).click()
  await vi.waitFor(() => expect(body().querySelector('#defect-form [data-schema-view="BOTTOM"]')).not.toBeNull())
  press(body().querySelector('#defect-form [data-schema-view="BOTTOM"] [data-zone="WING_RIGHT"]')!, 'Enter')
  await vi.waitFor(() => expect(body().querySelector('#defect-form [data-location-label]')?.textContent).toBe('Right wing · Bottom · mid span'))
  expect(body().querySelector('#defect-form [data-pin="chosen"]')).not.toBeNull()

  const title = body().querySelector('#defect-form input') as HTMLInputElement
  title.value = 'Lackschaden'
  title.dispatchEvent(new Event('input'))
  await vi.waitFor(() => expect((body().querySelector('button[form="defect-form"]') as HTMLButtonElement).disabled).toBe(false))
  ;(body().querySelector('button[form="defect-form"]') as HTMLButtonElement).click()
  await vi.waitFor(() => expect(wrapper.emitted('saved')).toBeTruthy())
  const report = calls().filter(call => call.url === '/maintenance/aircraft/a1/defects' && call.options.method === 'POST').at(-1)!
  expect(report.options.body.location).toEqual({ view: 'BOTTOM', zone: 'WING_RIGHT', u: 0.5, v: 0.5 })
  wrapper.unmount()
})

it ('Offers no drawing for an aircraft without schema and sends no place', async () => {
  await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
  const { data } = await useAPI<Aircraft[]>('/maintenance/aircraft', { method: 'GET' })
  const wrapper = await mountSuspended(DefectForm, { props: { aircraftId: 'a2', aircraft: data.value as Aircraft[], open: true } })
  await vi.waitFor(() => expect(body().querySelector('#defect-form')).not.toBeNull())
  await flushPromises()
  expect(body().querySelector('#defect-form [data-location-picker]')).toBeNull()
  wrapper.unmount()
})

it ('Shows the place of a defect, lets every member change and remove it and names it in the activity', async () => {
  await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
  const wrapper = await mountSuspended(DefectDetail, { props: { defectId: 'd1', open: true }, global: { stubs: { ConfirmationDialog: true } } })
  await vi.waitFor(() => expect(body().querySelector('[data-defect-location] [data-location-label]')).not.toBeNull())
  expect(body().querySelector('[data-defect-location] [data-location-label]')!.textContent).toBe('Left wing · Top · near the tip · leading edge')
  expect(body().querySelector('[data-defect-location] [data-pin="d1"]')).not.toBeNull()

  button('Change the place')!.click()
  await vi.waitFor(() => expect(body().querySelector('[data-location-form]')).not.toBeNull())
  ;(body().querySelector('[data-location-form] [data-view-button="LEFT"]') as HTMLButtonElement).click()
  await vi.waitFor(() => expect(body().querySelector('[data-location-form] [data-schema-view="LEFT"]')).not.toBeNull())
  press(body().querySelector('[data-location-form] [data-zone="FIN"]')!, 'Enter')
  await vi.waitFor(() => expect(body().querySelector('[data-location-form] [data-location-label]')?.textContent).toBe('Fin · Left side · mid height'))
  ;(body().querySelector('[data-save-location]') as HTMLButtonElement).click()
  await flushPromises()
  await vi.waitFor(() => expect(body().querySelector('[data-location-form]')).toBeNull())
  const saved = calls().filter(call => call.url === '/maintenance/defects/d1/location').at(-1)!
  expect(saved.options.method).toBe('PUT')
  expect(saved.options.body).toEqual({ view: 'LEFT', zone: 'FIN', u: 0.5, v: 0.5 })
  // the activity names the place in words
  await vi.waitFor(() => expect(body().querySelector('[data-event="LOCATION_CHANGED"]')?.textContent).toContain('Fin · Left side'))
  expect(wrapper.emitted('changed')).toBeTruthy()

  ;(body().querySelector('[data-defect-location] [data-remove-location]') as HTMLButtonElement).click()
  await flushPromises()
  expect(calls().filter(call => call.url === '/maintenance/defects/d1/location').at(-1)!.options.method).toBe('DELETE')
  wrapper.unmount()
})

it ('Shows nothing of a place for equipment that is no aircraft', async () => {
  await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
  const wrapper = await mountSuspended(DefectDetail, { props: { defectId: 'd2', open: true }, global: { stubs: { ConfirmationDialog: true } } })
  await vi.waitFor(() => expect(body().querySelector('[data-defect-status]')).not.toBeNull())
  expect(body().querySelector('[data-defect-location]')).toBeNull()
  wrapper.unmount()
})

it ('Lets aircraft administrators set the schema from a starting point and keep it', async () => {
  await useUserStore().login({ username: 'testadmin', password: 'howwouldiknow' })
  const { data } = await useAPI<Aircraft[]>('/maintenance/aircraft', { method: 'GET' })
  const a2 = (data.value as Aircraft[]).find(aircraft => aircraft.id === 'a2')!
  const wrapper = await mountSuspended(AircraftForm, { props: { aircraft: a2, open: true } })
  await vi.waitFor(() => expect(body().querySelector('[data-aircraft-schema]')).not.toBeNull())
  expect(body().querySelector('[data-no-schema]')).not.toBeNull()

  // a schema that does not exist yet can be saved as it is shown
  const winglets = wrapper.findAllComponents({ name: 'USwitch' }).find(item => item.vm.$attrs['data-schema-switch'] === 'winglets')!
  winglets.vm.$emit('update:modelValue', true)
  await flushPromises()
  ;(body().querySelector('[data-save-schema]') as HTMLButtonElement).click()
  await flushPromises()
  await vi.waitFor(() => expect(wrapper.emitted('changed')).toBeTruthy())
  const saved = calls().filter(call => call.url === '/maintenance/aircraft/a2/schema').at(-1)!
  expect(saved.options.method).toBe('PUT')
  expect(saved.options.body).toEqual({ ...SCHEMA_PRESETS.gliderSingle, winglets: true })
  // stored: nothing left to save
  await vi.waitFor(() => expect((body().querySelector('[data-save-schema]') as HTMLButtonElement).disabled).toBe(true))
  wrapper.unmount()
})

it ('Offers the schema only once the aircraft is saved', async () => {
  await useUserStore().login({ username: 'testadmin', password: 'howwouldiknow' })
  const wrapper = await mountSuspended(AircraftForm, { props: { aircraft: null, open: true } })
  await vi.waitFor(() => expect(body().querySelector('#aircraft-form')).not.toBeNull())
  expect(body().querySelector('[data-aircraft-schema]')).toBeNull()
  expect(body().querySelector('[data-media-after-save]')?.textContent).toContain('schema')
  wrapper.unmount()
})

it ('Counts the pins per view and switches the view', async () => {
  const pins = [
    { id: 'p1', location: { view: 'TOP' as const, zone: 'WING_LEFT' as const, u: 0.5, v: 0.5 }, color: 'error' as const, label: 'A' },
    { id: 'p2', location: { view: 'BOTTOM' as const, zone: 'FUSELAGE' as const, u: 0.5, v: 0.5 }, color: 'info' as const, label: 'B' }
  ]
  const wrapper = await mountSuspended(AircraftSchemaViews, { props: { schema: SCHEMA_PRESETS.gliderTandem!, pins, counts: { TOP: 1, BOTTOM: 1 }, pinsInteractive: true } })
  expect(wrapper.find('[data-pin="p1"]').exists()).toBe(true)
  expect(wrapper.find('[data-pin="p2"]').exists()).toBe(false)
  expect(wrapper.find('[data-view-button="BOTTOM"]').text()).toContain('1')
  await wrapper.find('[data-view-button="BOTTOM"]').trigger('click')
  expect(wrapper.find('[data-pin="p2"]').exists()).toBe(true)
  await wrapper.find('[data-pin="p2"]').trigger('click')
  expect(wrapper.emitted('pin')![0]).toEqual(['p2'])
})
