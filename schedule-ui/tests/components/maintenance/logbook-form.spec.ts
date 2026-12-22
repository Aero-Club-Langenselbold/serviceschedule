import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { expect, it, vi } from 'vitest'
import LogbookForm from '~/components/maintenance/logbook-form.vue'
import type { Aircraft, LogbookEntry } from '~/types/maintenance'

const calls = () => (globalThis as any).__apiCalls as { url: string, options: any }[]
const lastCall = (url: string) => calls().filter(call => call.url === url).at(-1)

const aircraft: Aircraft[] = [
  { id: 'a1', type: 'ASK 21', registration: 'D-1234', workshop: null, unscheduledTaskCount: 0, openDefectCount: 2 },
  { id: 'a2', type: 'LS 8', registration: 'D-5678', workshop: null, unscheduledTaskCount: 0, openDefectCount: 0 }
]
const entryOf = async (id: string) => {
  const { data } = await useAPI<LogbookEntry>(`/maintenance/logbook/${id}`, { method: 'GET' })
  return data.value as LogbookEntry
}
const today = () => {
  const date = new Date()
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

const mountForm = async (props: Record<string, unknown> = {}) => {
  await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
  const wrapper = await mountSuspended(LogbookForm, { props: { aircraft, open: true, ...props } })
  await vi.waitFor(() => expect(document.body.querySelector('[data-logbook-form]')).not.toBeNull())
  await flushPromises()
  return wrapper
}
const input = (selector: string) => document.body.querySelector(selector) as HTMLInputElement
const type = (selector: string, value: string) => {
  const element = input(selector)
  element.value = value
  element.dispatchEvent(new Event('input'))
}
const performersOf = (wrapper: { findAllComponents: Function }) => (wrapper.findAllComponents({ name: 'USelectMenu' }) as any[])
  .find(select => select.vm.$attrs['data-logbook-performers'] !== undefined)!
const saveButton = () => document.body.querySelector('[data-save-logbook]') as HTMLButtonElement

it ('Prefills today but no performer and needs a summary and a performer', async () => {
  const wrapper = await mountForm({ aircraftId: 'a1' })
  expect(input('[data-logbook-date]').value).toBe(today())
  expect(input('[data-logbook-date]').max).toBe(today())
  const performers = performersOf(wrapper)
  expect(performers.props('modelValue')).toEqual([])
  expect(saveButton().disabled).toBe(true)

  type('[data-logbook-summary]', 'Reifen gewechselt')
  await flushPromises()
  expect(saveButton().disabled).toBe(true)
  performers.vm.$emit('update:modelValue', ['1'])
  await vi.waitFor(() => expect(saveButton().disabled).toBe(false))
  saveButton().click()
  await vi.waitFor(() => expect(wrapper.emitted('saved')).toBeTruthy())

  const body = lastCall('/maintenance/logbook')!.options.body
  expect(body).toMatchObject({ aircraftId: 'a1', date: today(), kind: 'MAINTENANCE', summary: 'Reifen gewechselt', details: null,
    performerIds: ['1'], materials: [], defectIds: [], markDefectsDone: false, version: null })
  wrapper.unmount()
})

it ('Refuses dates in the future', async () => {
  const wrapper = await mountForm({ aircraftId: 'a1' })
  type('[data-logbook-summary]', 'Zukunft')
  type('[data-logbook-date]', '2999-01-01')
  await vi.waitFor(() => expect(document.body.querySelector('[data-logbook-form]')?.textContent).toContain('Entries cannot be dated in the future.'))
  expect(saveButton().disabled).toBe(true)
  wrapper.unmount()
})

it ('Edits an entry keeping its material lines and defects, with the loaded version', async () => {
  const wrapper = await mountForm({ entry: await entryOf('lb1') })
  await vi.waitFor(() => expect(document.body.querySelectorAll('[data-material]')).toHaveLength(1))
  await vi.waitFor(() => expect(document.body.querySelector('[data-logbook-defects]')?.textContent).toContain('Riss in der Haube'))
  expect(input('[data-logbook-summary]').value).toBe('Haube geklebt')
  expect(document.body.querySelector('[data-mark-defects-done]')).not.toBeNull()

  type('[data-logbook-summary]', 'Haube neu geklebt')
  await vi.waitFor(() => expect(saveButton().disabled).toBe(false))
  saveButton().click()
  await vi.waitFor(() => expect(wrapper.emitted('saved')).toBeTruthy())

  const body = lastCall('/maintenance/logbook/lb1')!.options.body
  expect(body.summary).toBe('Haube neu geklebt')
  expect(body.materials).toEqual([{ id: 'm1', itemId: null, quantity: 1 }])
  expect(body.defectIds).toEqual(['d1'])
  expect(body.version).toBe(2)
  wrapper.unmount()
})

it ('Removes material lines and shows fill levels and deleted items as such', async () => {
  const level = await mountForm({ entry: await entryOf('lb2') })
  await vi.waitFor(() => expect(document.body.querySelector('[data-materials]')?.textContent).toContain('Fill level – not booked'))
  level.unmount()

  const wrapper = await mountForm({ entry: await entryOf('lb3') })
  await vi.waitFor(() => expect(document.body.querySelector('[data-materials]')?.textContent).toContain('No longer in the inventory'))
  ;(document.body.querySelector('[data-remove-material]') as HTMLButtonElement).click()
  await vi.waitFor(() => expect(document.body.querySelector('[data-materials]')).toBeNull())
  saveButton().click()
  await vi.waitFor(() => expect(wrapper.emitted('saved')).toBeTruthy())
  expect(lastCall('/maintenance/logbook/lb3')!.options.body.materials).toEqual([])
  wrapper.unmount()
})

it ('Uploads the chosen photos after saving', async () => {
  const wrapper = await mountForm({ aircraftId: 'a1' })
  type('[data-logbook-summary]', 'Mit Foto')
  performersOf(wrapper).vm.$emit('update:modelValue', ['1'])
  const files = input('[data-photo-input]')
  Object.defineProperty(files, 'files', { value: [new File(['jpeg'], 'rad.jpg', { type: 'image/jpeg' })], configurable: true })
  files.dispatchEvent(new Event('change'))
  await vi.waitFor(() => expect(document.body.querySelector('[data-queued-photos]')?.textContent).toContain('rad.jpg'))

  saveButton().click()
  await vi.waitFor(() => expect(wrapper.emitted('saved')).toBeTruthy())
  expect(lastCall('/maintenance/logbook/lb-new/photos')!.options.method).toBe('POST')
  const saved = wrapper.emitted('saved')![0]![0] as LogbookEntry
  expect(saved.photos.map(photo => photo.id)).toContain('lp-new')
  wrapper.unmount()
})

it ('Stays open when somebody else changed the entry meanwhile', async () => {
  const wrapper = await mountForm({ entry: { ...(await entryOf('lb1')), id: 'lb-stale' } })
  await vi.waitFor(() => expect(saveButton().disabled).toBe(false))
  saveButton().click()
  await flushPromises()
  await vi.waitFor(() => expect(lastCall('/maintenance/logbook/lb-stale')).toBeDefined())
  expect(wrapper.emitted('saved')).toBeFalsy()
  expect((wrapper.emitted('update:open') ?? []).some(args => args[0] === false)).toBe(false)
  wrapper.unmount()
})
