import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { beforeEach, expect, it, vi } from 'vitest'
import DefectClassifications from '~/components/maintenance/defect-classifications.vue'

const calls = () => (globalThis as any).__apiCalls as { url: string, options: any }[]
const names = () => [...document.body.querySelectorAll<HTMLInputElement>('[data-classification-name] input, input[data-classification-name]')].map(input => input.value)
const saveButton = () => document.body.querySelector<HTMLButtonElement>('button[form="defect-classifications-form"]')!

beforeEach(() => {
  document.body.innerHTML = ''
  delete (globalThis as any).__defectClassifications
})

it ('Lists the classifications with their priority and saves the changed list in its order', async () => {
  const wrapper = await mountSuspended(DefectClassifications, { props: { open: true } })
  await vi.waitFor(() => expect(names()).toEqual(['Lackschäden', 'Unklar', 'Piloteninfos']))
  expect(document.body.textContent).toContain('Given to 1 defect')

  // the last one goes up, the first one is removed, a new one is added
  const rows = () => document.body.querySelectorAll('[data-classification-row]')
  ;(rows()[2]!.querySelector('button[aria-label="Move up"]') as HTMLButtonElement).click()
  await flushPromises()
  ;(rows()[0]!.querySelector('[data-remove-classification]') as HTMLButtonElement).click()
  await flushPromises()
  ;(document.body.querySelector('[data-add-classification]') as HTMLButtonElement).click()
  await flushPromises()
  // a new row needs a name before it can be saved
  await vi.waitFor(() => expect(document.body.querySelector('[data-classification-error]')?.textContent).toContain('needs a name'))
  expect(saveButton().disabled).toBe(true)
  const input = document.body.querySelectorAll<HTMLInputElement>('[data-classification-row] input')
  const newName = [...input].filter(element => element.getAttribute('aria-label') === 'Classification').at(-1)!
  newName.value = 'Reifen'
  newName.dispatchEvent(new Event('input'))
  await vi.waitFor(() => expect(saveButton().disabled).toBe(false))

  saveButton().click()
  await vi.waitFor(() => expect(calls().some(call => call.url === '/maintenance/defect-classifications' && call.options.method === 'PUT')).toBe(true))
  const sent = calls().filter(call => call.url === '/maintenance/defect-classifications' && call.options.method === 'PUT').at(-1)!.options.body
  expect(sent.classifications).toEqual([
    { id: 'dc3', name: 'Piloteninfos', priority: 'NORMAL' },
    { id: 'dc2', name: 'Unklar', priority: 'HIGH' },
    { id: null, name: 'Reifen', priority: 'NORMAL' }
  ])
  wrapper.unmount()
})

it ('Refuses a name that is there twice', async () => {
  const wrapper = await mountSuspended(DefectClassifications, { props: { open: true } })
  await vi.waitFor(() => expect(names()).toHaveLength(3))
  const input = [...document.body.querySelectorAll<HTMLInputElement>('[data-classification-row] input')].filter(element => element.getAttribute('aria-label') === 'Classification')
  input[1]!.value = 'lackschäden '
  input[1]!.dispatchEvent(new Event('input'))
  await vi.waitFor(() => expect(document.body.querySelector('[data-classification-error]')?.textContent).toContain('only once'))
  expect(saveButton().disabled).toBe(true)
  wrapper.unmount()
})
