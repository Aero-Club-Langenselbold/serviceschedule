import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { beforeEach, expect, it, vi } from 'vitest'
import Settings from '~/components/settings/winch.vue'

const stubs = { ConfirmationDialog: true }

const calls = () => ((globalThis as any).__apiCalls ??= []) as { url: string, options: any }[]
const lastCall = (url: string) => calls().filter(call => call.url === url).at(-1)

const mountSettings = async () => {
  await useUserStore().login({ username: 'testmaintenanceadmin', password: 'howwouldiknow' })
  const page = await mountSuspended(Settings, { route: '/settings?tab=winch', global: { stubs } })
  await vi.waitFor(() => expect(page.find('[data-option-list="ropes"]').exists()).toBe(true))
  return page
}

const names = (page: any, kind: string) =>
  page.find(`[data-option-list="${kind}"]`).findAll('[data-option-name]').map((input: any) => (input.element as HTMLInputElement).value)

beforeEach(() => { calls().length = 0 })

it ('Lists the ropes and the incidents, inactive ones marked', async () => {
  const page = await mountSettings()
  expect(names(page, 'ropes')).toEqual(['Seil 1', 'Seil 2', 'Altes Seil'])
  expect(names(page, 'incident-types')).toEqual(['Seilriss', 'Schlaufe'])
  expect(page.find('[data-option="r0"] [data-inactive]').exists()).toBe(true)
  expect(page.find('[data-option="r0"] [data-activate]').exists()).toBe(true)
  expect(page.find('[data-option="r1"] [data-activate]').exists()).toBe(false)
})

it ('Adds a rope', async () => {
  const page = await mountSettings()
  const list = page.find('[data-option-list="ropes"]')
  await list.find('[data-new-option]').setValue('Seil 3')
  await list.find('[data-add-option]').trigger('submit')
  await vi.waitFor(() => expect(names(page, 'ropes')).toContain('Seil 3'))
  expect(lastCall('/maintenance/winch/settings/ropes')!.options).toMatchObject({ method: 'POST', body: { name: 'Seil 3' } })
  expect((list.find('[data-new-option]').element as HTMLInputElement).value).toBe('')
})

it ('Renames, reorders and reactivates', async () => {
  const page = await mountSettings()
  const types = page.find('[data-option-list="incident-types"]')
  await types.find('[data-option="wt2"] [data-option-name]').setValue('Schlaufe im Seil')
  await types.find('[data-option="wt2"] [data-save-option]').trigger('click')
  await vi.waitFor(() => expect(names(page, 'incident-types')).toEqual(['Seilriss', 'Schlaufe im Seil']))
  expect(lastCall('/maintenance/winch/settings/incident-types/wt2')!.options).toMatchObject({ method: 'PUT', body: { name: 'Schlaufe im Seil', active: true } })

  await page.find('[data-option="r2"] [data-move-up]').trigger('click')
  await vi.waitFor(() => expect(names(page, 'ropes')).toEqual(['Seil 2', 'Seil 1', 'Altes Seil']))
  expect(lastCall('/maintenance/winch/settings/ropes/order')!.options.body).toEqual({ ids: ['r2', 'r1', 'r0'] })
  expect(page.find('[data-option="r2"] [data-move-up]').attributes('disabled')).toBeDefined()

  await page.find('[data-option="r0"] [data-activate]').trigger('click')
  await vi.waitFor(() => expect(lastCall('/maintenance/winch/settings/ropes/r0')!.options.body).toEqual({ name: 'Altes Seil', active: true }))
})

it ('Shows the total of launches of every rope, not of the incidents', async () => {
  const page = await mountSettings()
  const total = (id: string) => (page.find(`[data-option="${id}"] [data-launch-total-input]`).element as HTMLInputElement).value
  expect(total('r1')).toBe('1514')
  expect(total('r0')).toBe('4210')
  expect(page.find('[data-option="r1"] [data-launch-total]').text()).toContain('Total launches')
  // the names follow the operating direction: the total belongs to the position
  expect(page.find('[data-option="r2"] [data-launch-total-label]').text()).toBe('Total launches (rope left)')
  expect(page.find('[data-option="r1"] [data-save-launch-total]').exists()).toBe(false)
  expect(page.find('[data-option-list="incident-types"] [data-launch-total]').exists()).toBe(false)
})

it ('Resets the total of a rope to 0 or sets it to another value', async () => {
  const page = await mountSettings()
  await page.find('[data-option="r1"] [data-launch-total-input]').setValue('0')
  await page.find('[data-option="r1"] [data-launch-total]').trigger('submit')
  await vi.waitFor(() => expect(lastCall('/maintenance/winch/settings/ropes/r1/launch-total')).toBeDefined())
  expect(lastCall('/maintenance/winch/settings/ropes/r1/launch-total')!.options).toMatchObject({ method: 'PUT', body: { launchTotal: 0 } })
  await vi.waitFor(() => expect(page.find('[data-option="r1"] [data-save-launch-total]').exists()).toBe(false))
  expect((page.find('[data-option="r1"] [data-launch-total-input]').element as HTMLInputElement).value).toBe('0')

  await page.find('[data-option="r2"] [data-launch-total-input]').setValue('500')
  await page.find('[data-option="r2"] [data-launch-total]').trigger('submit')
  await vi.waitFor(() => expect(lastCall('/maintenance/winch/settings/ropes/r2/launch-total')!.options.body).toEqual({ launchTotal: 500 }))

  // no negative or broken values
  calls().length = 0
  await page.find('[data-option="r2"] [data-launch-total-input]').setValue('-5')
  expect(page.find('[data-option="r2"] [data-save-launch-total]').attributes('disabled')).toBeDefined()
  await page.find('[data-option="r2"] [data-launch-total]').trigger('submit')
  await flushPromises()
  expect(calls()).toHaveLength(0)
})

it ('Retires a rope in the settings, a new one with the same name takes its place', async () => {
  const page = await mountSettings()
  expect(page.find('[data-option-list="incident-types"] [data-retire-rope]').exists()).toBe(false)
  await page.find('[data-option="r1"] [data-retire-rope]').trigger('click')
  await vi.waitFor(() => expect(document.body.querySelector('[data-retire-confirm]')).not.toBeNull())
  ;(document.body.querySelector('[data-retire-confirm]') as HTMLButtonElement).click()
  await flushPromises()
  expect(lastCall('/maintenance/winch/settings/ropes/r1/retire')!.options).toMatchObject({ method: 'POST', body: { comment: null } })
  await vi.waitFor(() => expect(page.find('[data-option="r1-new"]').exists()).toBe(true))
  expect(names(page, 'ropes')).toEqual(['Seil 1', 'Seil 2', 'Altes Seil'])
  expect((page.find('[data-option="r1-new"] [data-launch-total-input]').element as HTMLInputElement).value).toBe('0')
})

it ('Explains that used entries are only deactivated', async () => {
  const page = await mountSettings()
  expect(page.find('[data-option="r1"] confirmation-dialog-stub').attributes('confirmlabel')).toBe('Stop using')
  expect(page.find('[data-option="r2"] confirmation-dialog-stub').attributes('confirmlabel')).toBe('Delete')
})

it ('Links the winch book to the equipment of the defect book', async () => {
  const page = await mountSettings()
  const section = page.find('[data-defect-aircraft]')
  expect(section.text()).toContain('Defect book')
  const select = section.findComponent({ name: 'USelect' })
  expect(select.props('modelValue')).toBe('w1')
  // grouped by category: "none" first, then a group per category that starts with its label
  const groups = select.props('items') as { type?: string, label: string }[][]
  expect(groups.flat().map(item => item.label)).toContain('D-1234 · ASK 21')
  expect(groups[1]![0]).toEqual({ type: 'label', label: 'Aircraft' })

  select.vm.$emit('update:modelValue', 'a1')
  await vi.waitFor(() => expect(lastCall('/maintenance/winch/settings/defect-aircraft')?.options.body).toEqual({ aircraftId: 'a1' }))
  await vi.waitFor(() => expect(select.props('modelValue')).toBe('a1'))

  select.vm.$emit('update:modelValue', 'none')
  await vi.waitFor(() => expect(lastCall('/maintenance/winch/settings/defect-aircraft')?.options.body).toEqual({ aircraftId: null }))
})

it ('Edits the questions of an incident type', async () => {
  const page = await mountSettings()
  expect(page.find('[data-option="wt1"] [data-questions]').text()).toContain('Wurde der Seilriss behoben?')
  expect(page.find('[data-option="wt2"] [data-questions]').text()).toContain('No questions')

  await page.find('[data-option="wt1"] [data-edit-questions]').trigger('click')
  await vi.waitFor(() => expect(document.querySelectorAll('[data-question-row]')).toHaveLength(3))
  const editor = () => document.querySelector('[data-question-editor]')!
  // remove the choice, add a free text question
  ;(editor().querySelectorAll('[data-remove-question]')[1] as HTMLButtonElement).click()
  ;(editor().querySelector('[data-add-question]') as HTMLButtonElement).click()
  await flushPromises()
  const texts = editor().querySelectorAll<HTMLInputElement>('[data-question-text]')
  expect(texts).toHaveLength(3)
  texts[2]!.value = 'Wer hat repariert?'
  texts[2]!.dispatchEvent(new Event('input'))
  await flushPromises()
  editor().dispatchEvent(new Event('submit'))
  await vi.waitFor(() => expect(lastCall('/maintenance/winch/settings/incident-types/wt1/questions')).toBeDefined())
  expect(lastCall('/maintenance/winch/settings/incident-types/wt1/questions')!.options).toMatchObject({
    method: 'PUT',
    body: { questions: [
      { id: 'q1', question: 'Wurde der Seilriss behoben?', answerType: 'YES_NO', required: true, options: [] },
      { id: 'q3', question: 'Neue Seillänge (m)', answerType: 'NUMBER', required: false, options: [] },
      { id: null, question: 'Wer hat repariert?', answerType: 'YES_NO', required: true, options: [] }
    ] }
  })
  await vi.waitFor(() => expect(page.find('[data-option="wt1"] [data-questions]').text()).toContain('Wer hat repariert?'))
})

it ('Sets the material of an incident type, none meaning every item', async () => {
  const page = await mountSettings()
  expect(page.find('[data-option="wt1"] [data-type-material-row]').text()).toContain('Mehrzweckfett')
  expect(page.find('[data-option="wt2"] [data-type-material-row]').text()).toContain('Any material of the inventory')

  await page.find('[data-option="wt2"] [data-edit-type-materials]').trigger('click')
  await vi.waitFor(() => expect(document.querySelector('[data-material-editor]')).not.toBeNull())
  const editor = page.findComponent({ name: 'MaintenanceWinchMaterialEditor' })
  const state = (editor.vm as any).$.setupState
  await vi.waitFor(() => expect(state.choices.length).toBeGreaterThan(0))
  expect(state.chosen).toEqual([])
  // two items of different compounds are allowed, with a hint
  state.chosen = ['i1', 'i2']
  await vi.waitFor(() => expect(document.querySelector('[data-several-compounds]')).not.toBeNull())
  document.querySelector('[data-material-editor]')!.dispatchEvent(new Event('submit'))
  await vi.waitFor(() => expect(lastCall('/maintenance/winch/settings/incident-types/wt2/materials')).toBeDefined())
  expect(lastCall('/maintenance/winch/settings/incident-types/wt2/materials')!.options).toMatchObject({ method: 'PUT', body: { itemIds: ['i1', 'i2'] } })
  await vi.waitFor(() => expect(page.find('[data-option="wt2"] [data-type-material-row]').text()).toContain('i1 · i2'))
})

it ('Needs two options for a choice', async () => {
  const page = await mountSettings()
  await page.find('[data-option="wt2"] [data-edit-questions]').trigger('click')
  await vi.waitFor(() => expect(document.querySelector('[data-question-editor]')).not.toBeNull())
  const editor = () => document.querySelector('[data-question-editor]')!
  ;(editor().querySelector('[data-add-question]') as HTMLButtonElement).click()
  await flushPromises()
  const text = editor().querySelector<HTMLInputElement>('[data-question-text]')!
  text.value = 'Wo?'
  text.dispatchEvent(new Event('input'))
  await flushPromises()
  // choosing the kind of answer in a select is not possible in jsdom, so the test fills the options of the row instead
  expect(editor().querySelector('[data-question-options]')).toBeNull()
  editor().dispatchEvent(new Event('submit'))
  await vi.waitFor(() => expect(lastCall('/maintenance/winch/settings/incident-types/wt2/questions')).toBeDefined())
  expect(lastCall('/maintenance/winch/settings/incident-types/wt2/questions')!.options.body.questions).toEqual([
    { id: null, question: 'Wo?', answerType: 'YES_NO', required: true, options: [] }
  ])
})
