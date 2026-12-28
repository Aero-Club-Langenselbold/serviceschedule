import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { beforeEach, expect, it, vi } from 'vitest'
import ChecklistView from '~/components/operations/checklist-view.vue'
import type { ChecklistDetail } from '~/types/operations'
import { NO_SELECTION } from '~/composables/useMaintenance'

const calls = () => (globalThis as any).__apiCalls as { url: string, options: any }[]

const detail = (overrides: Partial<ChecklistDetail> = {}, resultOfSecond: 'OK' | 'NOT_OK' | null = null): ChecklistDetail => ({
  checklist: {
    id: 'c1', aircraftId: 'a1', registration: 'D-1234', aircraftType: 'ASK 21', kind: 'START', date: '2026-11-27', status: 'IN_PROGRESS', approvalRequired: true,
    createdBy: { id: 'u1', name: 'Albers, Anna' }, createdAt: '2026-11-27T07:55:00Z', submittedBy: null, submittedAt: null, instructor: null, approvedBy: null, approvedAt: null,
    itemCount: 2, checkedCount: resultOfSecond ? 2 : 1, notOkCount: resultOfSecond === 'NOT_OK' ? 1 : 0
  },
  items: [
    { id: 'ci1', position: 0, text: 'Haube reinigen', result: 'OK', comment: null, checkedBy: { id: 'u1', name: 'Albers, Anna' }, checkedAt: '2026-11-27T08:00:00Z', defect: null },
    { id: 'ci2', position: 1, text: 'Reifendruck prüfen', result: resultOfSecond, comment: null, checkedBy: null, checkedAt: null, defect: null }
  ],
  editable: true,
  submittable: !!resultOfSecond,
  approvable: false,
  reopenable: false,
  dayInstructor: null,
  instructors: [],
  ...overrides
})

const mountView = async (value: ChecklistDetail) => {
  const wrapper = await mountSuspended(ChecklistView, { props: { detail: value } })
  await flushPromises()
  return wrapper
}

beforeEach(async () => {
  await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
})

it ('Shows the initial recorder, the progress and who checked what', async () => {
  const wrapper = await mountView(detail())
  expect(wrapper.find('[data-created-by]').text()).toContain('Recorder:')
  expect(wrapper.find('[data-created-by]').text()).toContain('Albers, Anna')
  expect(wrapper.text()).toContain('1 of 2 checked')
  expect(wrapper.find('[data-item="0"]').text()).toContain('Checked by Albers, Anna')
  expect(wrapper.find('[data-item="0"] [data-result="OK"]').attributes('aria-pressed')).toBe('true')
})

it ('Checks an item as OK or not OK and emits the answer of the server', async () => {
  const wrapper = await mountView(detail())
  await wrapper.find('[data-item="1"] [data-result="NOT_OK"]').trigger('click')
  await flushPromises()

  const call = calls().filter(entry => entry.url === '/operations/checklists/c1/items/ci2').at(-1)!
  expect(call.options).toMatchObject({ method: 'PUT', body: { result: 'NOT_OK' } })
  const updated = wrapper.emitted('update')!.at(-1)![0] as ChecklistDetail
  expect(updated.items[1]!.result).toBe('NOT_OK')
})

it ('A second click on the chosen result unchecks the item', async () => {
  const wrapper = await mountView(detail())
  await wrapper.find('[data-item="0"] [data-result="OK"]').trigger('click')
  await flushPromises()
  expect(calls().filter(entry => entry.url === '/operations/checklists/c1/items/ci1').at(-1)!.options.body.result).toBeNull()
})

it ('Saves a remark when leaving the field', async () => {
  const wrapper = await mountView(detail())
  const input = wrapper.find('[data-item="1"] input[data-comment]')
  await input.setValue('nur 1,8 bar')
  await input.trigger('blur')
  await flushPromises()
  expect(calls().filter(entry => entry.url === '/operations/checklists/c1/items/ci2').at(-1)!.options.body).toEqual({ result: null, comment: 'nur 1,8 bar' })
})

const typeTitleAndReport = async (text: string) => {
  const title = document.body.querySelector<HTMLInputElement>('[data-defect-title]')!
  title.value = text
  title.dispatchEvent(new Event('input'))
  await vi.waitFor(() => expect(document.body.querySelector<HTMLButtonElement>('button[form="checklist-defect-form"]')!.disabled).toBe(false))
  document.body.querySelector<HTMLButtonElement>('button[form="checklist-defect-form"]')!.click()
}
const pointSelect = (wrapper: Awaited<ReturnType<typeof mountView>>) =>
  wrapper.findAllComponents({ name: 'USelect' }).find(select => select.vm.$attrs['data-defect-point'] !== undefined)!

it ('Offers one button to report a defect, not one per item', async () => {
  const wrapper = await mountView(detail())
  expect(wrapper.findAll('[data-report-defect]')).toHaveLength(1)
  expect(wrapper.find('[data-item="1"] [data-report-defect]').exists()).toBe(false)
  // it stays at the bottom of the window while the list scrolls
  expect(wrapper.find('[data-checklist-actions]').classes()).toContain('sticky')
  expect(wrapper.find('[data-checklist-actions] [data-report-defect]').exists()).toBe(true)
})

it ('Reports a defect from the item just checked as not OK', async () => {
  const wrapper = await mountView(detail({}, 'NOT_OK'))
  await wrapper.find('[data-report-defect]').trigger('click')
  await vi.waitFor(() => expect(document.body.querySelector('[data-defect-title]')).not.toBeNull())
  // suggested: the item not OK without defect
  expect(pointSelect(wrapper).props('modelValue')).toBe('ci2')

  await typeTitleAndReport('Ventil undicht')
  await vi.waitFor(() => expect(wrapper.emitted('defectReported')).toBeTruthy())
  const call = calls().filter(entry => entry.url === '/operations/checklists/c1/items/ci2/defect').at(-1)!
  expect(call.options).toMatchObject({ method: 'POST', body: { title: 'Ventil undicht', priority: 'NORMAL', assigneeIds: null } })
  const updated = wrapper.emitted('update')!.at(-1)![0] as ChecklistDetail
  expect(updated.items[1]!.defect?.title).toBe('Ventil undicht')
})

it ('Reports a defect that belongs to no item to the aircraft', async () => {
  const wrapper = await mountView(detail())
  await wrapper.find('[data-report-defect]').trigger('click')
  await vi.waitFor(() => expect(document.body.querySelector('[data-defect-title]')).not.toBeNull())
  expect(pointSelect(wrapper).props('modelValue')).toBe(NO_SELECTION)
  const before = calls().length

  await typeTitleAndReport('Kratzer an der Tragfläche')
  await vi.waitFor(() => expect(wrapper.emitted('defectReported')).toBeTruthy())
  const sent = calls().slice(before)
  expect(sent.find(entry => entry.url === '/maintenance/aircraft/a1/defects')!.options).toMatchObject({ method: 'POST', body: { title: 'Kratzer an der Tragfläche' } })
  expect(sent.some(entry => entry.url.includes('/items/'))).toBe(false)
})

it ('Links a reported defect and keeps its item not OK', async () => {
  const value = detail({}, 'NOT_OK')
  value.items[1]!.defect = { id: 'd9', title: 'Ventil undicht', status: 'OPEN' }
  const wrapper = await mountView(value)
  expect(wrapper.find('[data-item="1"] [data-defect-link]').attributes('href')).toBe('/maintenance/defects?defect=d9')
  expect(wrapper.find('[data-item="1"] [data-result="OK"]').attributes('disabled')).toBeDefined()
})

it ('Confirms the checklist only once every item is checked', async () => {
  const incomplete = await mountView(detail())
  expect(incomplete.find('[data-submit]').attributes('disabled')).toBeDefined()
  expect(incomplete.text()).toContain('once every item is checked')

  const complete = await mountView(detail({}, 'OK'))
  await complete.find('[data-submit]').trigger('click')
  await flushPromises()
  expect(calls().at(-1)).toMatchObject({ url: '/operations/checklists/c1/submit', options: { method: 'POST' } })
  expect((complete.emitted('update')!.at(-1)![0] as ChecklistDetail).checklist.status).toBe('SUBMITTED')
})

it ('Says the checklist is completed by confirming it when no approval is needed', async () => {
  const value = detail()
  value.checklist.approvalRequired = false
  const wrapper = await mountView(value)
  expect(wrapper.text()).toContain('The checklist can be completed once every item is checked.')
  expect(wrapper.find('[data-submit]').text()).toBe('Completed')
})

it ('Shows a submitted checklist read only', async () => {
  const wrapper = await mountView(detail({ editable: false, submittable: false }, 'OK'))
  expect(wrapper.find('input[data-comment]').exists()).toBe(false)
  expect(wrapper.find('[data-submit]').exists()).toBe(false)
  wrapper.findAll('[data-result]').forEach(button => expect(button.attributes('disabled')).toBeDefined())
})

it ('Presets the priority of a defect from its classification', async () => {
  const wrapper = await mountView(detail())
  await wrapper.find('[data-report-defect]').trigger('click')
  await vi.waitFor(() => expect(document.body.querySelector('[data-defect-classification]')).not.toBeNull())
  const select = (attribute: string) => wrapper.findAllComponents({ name: 'USelect' }).find(candidate => candidate.vm.$attrs[attribute] !== undefined)!
  select('data-defect-classification').vm.$emit('update:modelValue', 'dc1')
  await vi.waitFor(() => expect(select('data-defect-priority').props('modelValue')).toBe('LOW'))
  const before = calls().length
  await typeTitleAndReport('Lack abgeplatzt')
  await vi.waitFor(() => expect(wrapper.emitted('defectReported')).toBeTruthy())
  expect(calls().slice(before).find(entry => entry.url === '/maintenance/aircraft/a1/defects')!.options.body).toMatchObject({ priority: 'LOW', classificationId: 'dc1' })
})

const FRITZ = { id: 'u-fi1', name: 'Lehrer, Fritz' }
const OLGA = { id: 'u-fi2', name: 'Otto, Olga' }
const instructorSelect = (wrapper: Awaited<ReturnType<typeof mountView>>) =>
  wrapper.findAllComponents({ name: 'USelect' }).find(select => select.vm.$attrs['data-checklist-instructor'] !== undefined)
const submitted = () => calls().filter(entry => entry.url === '/operations/checklists/c1/submit').at(-1)!.options.body

it ('Assigns the checklist to the flight instructor chosen', async () => {
  const wrapper = await mountView(detail({ instructors: [FRITZ, OLGA] }, 'OK'))
  expect((instructorSelect(wrapper)!.props('items') as { label: string }[]).map(item => item.label)).toEqual(['No particular flight instructor', 'Lehrer, Fritz', 'Otto, Olga'])
  expect(wrapper.text()).toContain('Without a choice everybody who approves checklists is notified.')

  instructorSelect(wrapper)!.vm.$emit('update:modelValue', 'u-fi2')
  await flushPromises()
  expect(wrapper.text()).toContain('Only this flight instructor is notified.')
  await wrapper.find('[data-submit]').trigger('click')
  await flushPromises()
  expect(submitted()).toEqual({ instructorId: 'u-fi2' })
  const updated = wrapper.emitted('update')!.at(-1)![0] as ChecklistDetail
  await wrapper.setProps({ detail: { ...updated, instructors: [], dayInstructor: null } })
  expect(wrapper.find('[data-assigned-instructor]').text()).toContain('Otto, Olga')
})

it ('Presets the flight instructor of the flight operations, whom the server takes without a choice', async () => {
  const wrapper = await mountView(detail({ instructors: [FRITZ, OLGA], dayInstructor: FRITZ }, 'OK'))
  expect((instructorSelect(wrapper)!.props('items') as { label: string }[]).map(item => item.label)).toEqual(['Lehrer, Fritz (in charge today)', 'Otto, Olga'])
  await wrapper.find('[data-submit]').trigger('click')
  await flushPromises()
  expect(submitted()).toEqual({ instructorId: null })
})

it ('Asks for no flight instructor when there is none to choose', async () => {
  expect(instructorSelect(await mountView(detail({}, 'OK')))).toBeUndefined()
})
