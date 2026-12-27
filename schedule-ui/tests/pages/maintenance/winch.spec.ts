import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { beforeEach, expect, it, vi } from 'vitest'
import Winch from '~/pages/maintenance/winch/index.vue'

// The tooltip of the confirmation dialog needs the provider of UApp, which the test mount lacks.
const stubs = { ConfirmationDialog: true }

const calls = () => ((globalThis as any).__apiCalls ??= []) as { url: string, options: any }[]
const lastCall = (url: string) => calls().filter(call => call.url === url).at(-1)

const mountWinch = async (username = 'testuser') => {
  await useUserStore().login({ username, password: 'howwouldiknow' })
  const page = await mountSuspended(Winch, { route: '/maintenance/winch', global: { stubs } })
  await vi.waitFor(() => expect(page.find('[data-winch-header]').exists()).toBe(true))
  return page
}

beforeEach(() => {
  calls().length = 0
  // jsdom has no object URLs for the blobs of the photos
  URL.createObjectURL = vi.fn(() => 'blob:photo')
  URL.revokeObjectURL = vi.fn()
})

it ('Shows the page of today with the winch drivers and every rope', async () => {
  const page = await mountWinch()
  expect(page.find('[data-winch-header]').text()).toContain('Today')
  expect(page.find('[data-drivers]').text()).toContain('Albers, Anna, testuser')
  expect(page.findAll('[data-rope]').map(rope => rope.attributes('data-rope'))).toEqual(['r1', 'r2'])

  const seil1 = page.find('[data-rope="r1"]')
  expect(seil1.text()).toContain('Seil 1')
  expect(seil1.find('[data-incident-counts]').text()).toContain('Seilriss × 1')
  expect(seil1.find('[data-incident="wi1"]').text()).toContain('Winch driver: testuser')
  expect(seil1.find('[data-incident="wi1"]').text()).toContain('am Startplatz')
  // the photo is loaded with the token and offered for deletion only to its uploader
  await vi.waitFor(() => expect(seil1.find('[data-photo="wp1"] img').exists()).toBe(true))
  expect(seil1.find('[data-photo="wp1"] [data-delete-photo]').exists()).toBe(false)
  expect(lastCall('/maintenance/winch/photos/wp1')!.options.responseType).toBe('blob')

  expect(page.find('[data-rope="r2"]').text()).toContain('No incidents.')
})

it ('Shows the ropes side by side and the remark of the day below them', async () => {
  const page = await mountWinch()
  const ropes = page.find('[data-ropes]')
  expect(ropes.classes()).toContain('md:grid-cols-2')
  expect(ropes.findAll('[data-rope]')).toHaveLength(2)
  const html = page.html()
  expect(html.indexOf('data-day-remark')).toBeGreaterThan(html.indexOf('data-ropes'))
})

it ('Records an incident of a rope with an optional comment', async () => {
  const page = await mountWinch()
  const buttons = page.find('[data-rope="r2"]').findAll('[data-add-incident]')
  expect(buttons.map(button => button.text())).toEqual(['Seilriss', 'Schlaufe'])

  await page.find('[data-rope="r2"] [data-add-incident="wt2"]').trigger('click')
  await vi.waitFor(() => expect(document.querySelector('[data-incident-form]')).not.toBeNull())
  expect(document.body.textContent).toContain('Record Schlaufe on Seil 2')
  const comment = document.querySelector('[data-incident-comment]') as HTMLTextAreaElement
  comment.value = ' am Seilende '
  comment.dispatchEvent(new Event('input'))
  ;(document.querySelector('[data-confirm-incident]') as HTMLButtonElement).click()

  await vi.waitFor(() => expect(page.find('[data-rope="r2"] [data-incident="wi-new"]').exists()).toBe(true))
  expect(lastCall('/maintenance/winch/incidents')!.options).toMatchObject({ method: 'POST', body: { ropeId: 'r2', typeId: 'wt2', comment: 'am Seilende', answers: [], materials: [] } })
  expect(page.find('[data-rope="r2"]').text()).toContain('Schlaufe × 1')
})

it ('Sets the direction of the winch driver and takes it back', async () => {
  const page = await mountWinch()
  // without an own direction the one of the flight director counts
  expect(page.find('[data-winch-direction-value]').text()).toBe('25')
  expect(page.find('[data-winch-direction-source]').text()).toBe('Set by the flight director')
  expect(page.find('[data-clear-winch-direction]').exists()).toBe(false)

  await page.find('[data-set-winch-direction="07"]').trigger('click')
  await vi.waitFor(() => expect(page.find('[data-winch-direction-value]').text()).toBe('07'))
  expect(lastCall('/maintenance/winch/direction')!.options).toMatchObject({ method: 'PUT', body: { directionId: 'dir-07' } })
  expect(page.find('[data-winch-direction-source]').text()).toContain('Set by testuser')
  expect(page.find('[data-winch-direction-differs]').text()).toContain('The flight director set 25.')

  await page.find('[data-clear-winch-direction]').trigger('click')
  await vi.waitFor(() => expect(page.find('[data-winch-direction-value]').text()).toBe('25'))
  expect(lastCall('/maintenance/winch/direction')!.options.body).toEqual({ directionId: null })
})

it ('Saves the remark of the day with the version it was loaded with', async () => {
  const page = await mountWinch()
  const save = page.find('[data-save-day-remark]')
  expect(save.attributes('disabled')).toBeDefined()
  expect(page.find('[data-day-remark]').text()).toContain('Last changed by Albers, Anna')

  await page.find('[data-day-remark-input]').setValue('Winde läuft rund, 42 Starts')
  await page.find('[data-save-day-remark]').trigger('click')
  await flushPromises()
  expect(lastCall(`/maintenance/winch/days/${winchToday()}/remark`)!.options).toMatchObject({ method: 'PUT', body: { text: 'Winde läuft rund, 42 Starts', version: 3 } })
  await vi.waitFor(() => expect(page.find('[data-day-remark]').text()).toContain('Last changed by testuser'))
})

it ('Saves the remark of a rope', async () => {
  const page = await mountWinch()
  const seil1 = page.find('[data-rope="r1"]')
  await seil1.find('[data-rope-remark-input]').setValue('Neu gespleißt')
  await seil1.find('[data-save-rope-remark]').trigger('click')
  await flushPromises()
  expect(lastCall(`/maintenance/winch/days/${winchToday()}/ropes/r1/remark`)!.options).toMatchObject({ method: 'PUT', body: { text: 'Neu gespleißt', version: null } })
})

it ('Reloads the page when somebody else changed the remark in the meantime', async () => {
  const page = await mountWinch()
  calls().length = 0
  await page.find('[data-day-remark-input]').setValue('Konflikt')
  await page.find('[data-save-day-remark]').trigger('click')
  await vi.waitFor(() => expect(lastCall('/maintenance/winch/days/today')).toBeDefined())
  await vi.waitFor(() => expect((page.find('[data-day-remark-input]').element as HTMLTextAreaElement).value).toBe('Winde läuft rund'))
})

it ('Shows the launches of today and the total per rope', async () => {
  const page = await mountWinch()
  const seil1 = page.find('[data-rope="r1"] [data-launches]')
  expect(seil1.text()).toContain('Launches today')
  expect((seil1.find('[data-launches-input]').element as HTMLInputElement).value).toBe('14')
  expect(seil1.find('[data-launch-total]').text()).toBe('Total: 1514')
  expect(seil1.find('[data-launches-meta]').text()).toContain('Last counted by Albers, Anna')
  expect(seil1.find('[data-save-launches]').exists()).toBe(false)
  const seil2 = page.find('[data-rope="r2"] [data-launches]')
  expect((seil2.find('[data-launches-input]').element as HTMLInputElement).value).toBe('0')
  expect(seil2.find('[data-launch-total]').text()).toBe('Total: 230')
  expect(seil2.find('[data-launches-meta]').exists()).toBe(false)
})

it ('Counts one more launch with "+" and the total goes up with it', async () => {
  const page = await mountWinch()
  const plus = page.find('[data-rope="r2"] [data-count-launch]')
  expect(plus.attributes('aria-label')).toBe('Count a launch on Seil 2')
  await plus.trigger('click')
  await vi.waitFor(() => expect((page.find('[data-rope="r2"] [data-launches-input]').element as HTMLInputElement).value).toBe('1'))
  expect(lastCall('/maintenance/winch/ropes/r2/launches')!.options).toMatchObject({ method: 'POST' })
  expect(page.find('[data-rope="r2"] [data-launch-total]').text()).toBe('Total: 231')
  // the other rope is not touched
  expect((page.find('[data-rope="r1"] [data-launches-input]').element as HTMLInputElement).value).toBe('14')
})

it ('Saves launches entered by hand', async () => {
  const page = await mountWinch()
  const seil1 = page.find('[data-rope="r1"]')
  await seil1.find('[data-launches-input]').setValue('20')
  expect(seil1.find('[data-save-launches]').exists()).toBe(true)
  await seil1.find('[data-launches-form]').trigger('submit')
  await vi.waitFor(() => expect(page.find('[data-rope="r1"] [data-launch-total]').text()).toBe('Total: 1520'))
  expect(lastCall(`/maintenance/winch/days/${winchToday()}/ropes/r1/launches`)!.options).toMatchObject({ method: 'PUT', body: { launches: 20 } })
  expect(page.find('[data-rope="r1"] [data-save-launches]').exists()).toBe(false)
})

it ('Does not save launches that are no whole number from 0 to 9999', async () => {
  const page = await mountWinch()
  calls().length = 0
  const seil1 = page.find('[data-rope="r1"]')
  for (const value of ['-1', '2.5', '10000']) {
    await seil1.find('[data-launches-input]').setValue(value)
    expect(seil1.find('[data-launches-invalid]').exists()).toBe(true)
    expect(seil1.find('[data-save-launches]').attributes('disabled')).toBeDefined()
    await seil1.find('[data-launches-form]').trigger('submit')
  }
  await flushPromises()
  expect(calls().some(call => call.url.endsWith('/launches'))).toBe(false)
})

it ('Reloads the page when counting clashed with somebody else', async () => {
  ;(globalThis as any).__winchCountConflict = true
  try {
    const page = await mountWinch()
    calls().length = 0
    await page.find('[data-rope="r1"] [data-count-launch]').trigger('click')
    await vi.waitFor(() => expect(lastCall('/maintenance/winch/days/today')).toBeDefined())
  } finally {
    delete (globalThis as any).__winchCountConflict
  }
})

it ('Uploads photos of a rope', async () => {
  const page = await mountWinch()
  const input = page.find('[data-rope="r2"] [data-photo-input]')
  const file = new File(['jpeg'], 'riss.jpg', { type: 'image/jpeg' })
  Object.defineProperty(input.element, 'files', { value: [file], configurable: true })
  await input.trigger('change')

  await vi.waitFor(() => expect(page.find('[data-rope="r2"] [data-photo="wp-new"]').exists()).toBe(true))
  const upload = lastCall('/maintenance/winch/ropes/r2/photos')!
  expect(upload.options.method).toBe('POST')
  expect((upload.options.body as FormData).get('file')).toBeInstanceOf(File)
  expect(page.find('[data-rope="r2"] [data-photo="wp-new"] [data-delete-photo]').exists()).toBe(true)
})

it ('Rejects files that are no images before uploading them', async () => {
  const page = await mountWinch()
  calls().length = 0
  const input = page.find('[data-rope="r2"] [data-photo-input]')
  Object.defineProperty(input.element, 'files', { value: [new File(['text'], 'notiz.txt', { type: 'text/plain' })], configurable: true })
  await input.trigger('change')
  await flushPromises()
  expect(calls().some(call => call.url.endsWith('/photos'))).toBe(false)
})

it ('Links the logbook of the winch (the earlier days) for everybody and the settings tab for maintenance and operations administrators', async () => {
  const userPage = await mountWinch()
  await flushPromises()
  expect(userPage.find('[data-winch-logbook]').attributes('href')).toBe('/maintenance/logbook?aircraft=w1')
  // next to it the inventory (material of the incidents), filtered to what fits the winch
  expect(userPage.find('[data-winch-inventory]').attributes('href')).toBe('/maintenance/inventory?aircraft=w1')
  expect(userPage.find('[data-winch-inventory]').text()).toBe('Inventory')
  expect(userPage.find('[data-history-link]').exists()).toBe(false)
  expect(userPage.find('[data-winch-unlinked]').exists()).toBe(false)
  expect(userPage.find('[data-settings-link]').exists()).toBe(false)

  for (const username of ['testmaintenanceadmin', 'testoperationsadmin']) {
    const adminPage = await mountWinch(username)
    expect(adminPage.find('[data-settings-link]').attributes('href')).toBe('/settings?tab=winch')
  }
})

function winchToday() {
  const date = new Date()
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

it ('Reports a defect of the winch and lists its open defects', async () => {
  const page = await mountWinch()
  await vi.waitFor(() => expect(page.find('[data-open-defects]').exists()).toBe(true))
  // only the defects of the linked winch (w1), filtered to the open ones
  expect(lastCall('/maintenance/defects?aircraftId=w1')).toBeDefined()
  expect(page.findAll('[data-open-defects] [data-defect]').map(item => item.attributes('data-defect'))).toEqual(['d2'])
  expect(page.find('[data-defect="d2"] a').attributes('href')).toBe('/maintenance/defects?aircraft=w1&defect=d2')
  expect(page.find('[data-winch-defects]').attributes('href')).toBe('/maintenance/defects?aircraft=w1')
  expect(page.find('[data-winch-defects]').text()).toContain('1')
  expect(page.find('[data-winch-logbook]').attributes('href')).toBe('/maintenance/logbook?aircraft=w1')

  // the report dialog is the one of the defect book, preset to the winch
  const form = page.findComponent({ name: 'MaintenanceDefectForm' })
  expect(form.props('aircraftId')).toBe('w1')
  expect(form.props('open')).toBe(false)
  await page.find('[data-report-defect]').trigger('click')
  expect(form.props('open')).toBe(true)
})

it ('Links the checklists of the winch that have a template with the state of today', async () => {
  const page = await mountWinch()
  await vi.waitFor(() => expect(page.find('[data-winch-checklists]').exists()).toBe(true))
  expect(page.findAll('[data-checklist-kind]').map(item => item.attributes('data-checklist-kind'))).toEqual(['START'])
  const start = page.find('[data-checklist-kind="START"]')
  expect(start.text()).toContain('Start of operations')
  expect(start.text()).toContain('Not started today')
  expect(start.find('[data-open-checklist]').attributes('href')).toBe('/operations/checklist/w1/start')
})

it ('Hides the defect part while the winch book is not linked to the defect book', async () => {
  ;(globalThis as any).__winchUnlinked = true
  try {
    const page = await mountWinch()
    await flushPromises()
    expect(page.find('[data-report-defect]').exists()).toBe(false)
    expect(page.find('[data-winch-defects]').exists()).toBe(false)
    expect(page.find('[data-winch-logbook]').exists()).toBe(false)
    // the inventory does not need the link, but without it there is nothing to filter by
    expect(page.find('[data-winch-inventory]').attributes('href')).toBe('/maintenance/inventory')
    expect(page.find('[data-open-defects]').exists()).toBe(false)
    expect(page.find('[data-winch-checklists]').exists()).toBe(false)
    // without the link there is no logbook for the earlier days, which the page tells
    expect(page.find('[data-winch-unlinked]').text()).toContain('logbook of the winch')
  } finally {
    delete (globalThis as any).__winchUnlinked
  }
})

it ('Asks the questions of the incident type and requires the required ones', async () => {
  const page = await mountWinch()
  await page.find('[data-rope="r2"] [data-add-incident="wt1"]').trigger('click')
  await vi.waitFor(() => expect(document.querySelector('[data-incident-form]')).not.toBeNull())
  const form = document.querySelector('[data-incident-form]')!
  expect(form.textContent).toContain('Wurde der Seilriss behoben?')
  expect(form.querySelectorAll('[data-question]')).toHaveLength(3)

  // the required yes/no question is not answered yet
  calls().length = 0
  ;(document.querySelector('[data-confirm-incident]') as HTMLButtonElement).click()
  await vi.waitFor(() => expect(document.querySelector('[data-question="q1"]')!.textContent).toContain('Please answer.'))
  expect(calls().some(call => call.url === '/maintenance/winch/incidents')).toBe(false)

  ;(document.querySelector('[data-question="q1"] [data-answer="NO"]') as HTMLButtonElement).click()
  ;(document.querySelector('[data-question="q2"] [data-answer="Mitte"]') as HTMLButtonElement).click()
  const length = document.querySelector('[data-question="q3"] input') as HTMLInputElement
  length.value = 'viel'
  length.dispatchEvent(new Event('input'))
  await flushPromises()
  ;(document.querySelector('[data-confirm-incident]') as HTMLButtonElement).click()
  await vi.waitFor(() => expect(document.querySelector('[data-question="q3"]')!.textContent).toContain('Please enter a number.'))
  expect(calls().some(call => call.url === '/maintenance/winch/incidents')).toBe(false)

  length.value = '812,5'
  length.dispatchEvent(new Event('input'))
  await flushPromises()
  ;(document.querySelector('[data-confirm-incident]') as HTMLButtonElement).click()
  await vi.waitFor(() => expect(page.find('[data-rope="r2"] [data-incident="wi-new"]').exists()).toBe(true))
  expect(lastCall('/maintenance/winch/incidents')!.options.body.answers).toEqual([
    { questionId: 'q1', answer: 'NO' }, { questionId: 'q2', answer: 'Mitte' }, { questionId: 'q3', answer: '812,5' }
  ])
  // the answers show with the incident, yes/no in the language of the page
  expect(page.find('[data-rope="r2"] [data-incident="wi-new"] [data-incident-answers]').text()).toContain('Wurde der Seilriss behoben?No')
})

it ('Shows the answers and the material of an incident', async () => {
  const page = await mountWinch()
  const incident = page.find('[data-incident="wi1"]')
  expect(incident.find('[data-incident-answers]').text()).toContain('Wurde der Seilriss behoben?Yes')
  expect(incident.find('[data-incident-materials]').text()).toContain('1 Dosen Politur')
})

it ('Records material of the inventory with the incident', async () => {
  const page = await mountWinch()
  await page.find('[data-rope="r2"] [data-add-incident="wt2"]').trigger('click')
  await vi.waitFor(() => expect(document.querySelector('[data-incident-form]')).not.toBeNull())
  // the inventory is offered, spare parts only when they fit the winch
  await vi.waitFor(() => expect(lastCall('/maintenance/inventory')).toBeDefined())
  const form = page.findComponent({ name: 'MaintenanceWinchIncidentForm' })
  const state = (form.vm as any).$.setupState
  await vi.waitFor(() => expect(state.itemChoices.map((choice: any) => choice.label)).toEqual(['Politur', 'Mehrzweckfett']))

  // picking an item adds a line with one unit, which can be changed
  state.materialToAdd = 'i1'
  await vi.waitFor(() => expect(document.querySelectorAll('[data-material]')).toHaveLength(1))
  expect(document.querySelector('[data-material]')!.textContent).toContain('Stock: 2 Dosen')
  state.materials[0].quantity = 2
  ;(document.querySelector('[data-confirm-incident]') as HTMLButtonElement).click()
  await vi.waitFor(() => expect(page.find('[data-rope="r2"] [data-incident="wi-new"]').exists()).toBe(true))
  expect(lastCall('/maintenance/winch/incidents')!.options.body.materials).toEqual([{ itemId: 'i1', quantity: 2 }])
})

it ('Offers only the material set for the incident type', async () => {
  const page = await mountWinch()
  await page.find('[data-rope="r2"] [data-add-incident="wt1"]').trigger('click')
  await vi.waitFor(() => expect(document.querySelector('[data-incident-form]')).not.toBeNull())
  const state = (page.findComponent({ name: 'MaintenanceWinchIncidentForm' }).vm as any).$.setupState
  await vi.waitFor(() => expect(state.itemChoices.map((choice: any) => choice.label)).toEqual(['Mehrzweckfett']))
  expect(document.querySelector('[data-incident-materials]')!.textContent).toContain('Only the material set for this incident.')
  // the modal would stay in the body for the next test
  page.unmount()
})

it ('Warns when material of different compounds is used together and records it anyway', async () => {
  const page = await mountWinch()
  await page.find('[data-rope="r2"] [data-add-incident="wt2"]').trigger('click')
  await vi.waitFor(() => expect(document.querySelector('[data-incident-form]')).not.toBeNull())
  // the form just opened (a modal of a test before may still be in the body)
  const form = () => [...document.querySelectorAll('[data-incident-form]')].at(-1)!
  const state = (page.findComponent({ name: 'MaintenanceWinchIncidentForm' }).vm as any).$.setupState
  await vi.waitFor(() => expect(state.itemChoices).toHaveLength(2))

  // Politur works with the inner tube, Mehrzweckfett with the battery: each alone is fine
  state.materialToAdd = 'i1'
  await vi.waitFor(() => expect(form().querySelectorAll('[data-material]')).toHaveLength(1))
  expect(form().querySelector('[data-incompatible-warning]')).toBeNull()
  state.materialToAdd = 'i2'
  await vi.waitFor(() => expect(form().querySelectorAll('[data-material]')).toHaveLength(2))
  await vi.waitFor(() => expect(form().querySelector('[data-incompatible-warning]')).not.toBeNull())
  expect(form().querySelector('[data-incompatible-warning]')!.textContent).toContain('Politur, Mehrzweckfett')
  expect(form().querySelectorAll('[data-material][data-incompatible]')).toHaveLength(2)

  ;(form().querySelector('[data-confirm-incident]') as HTMLButtonElement).click()
  await vi.waitFor(() => expect(page.find('[data-rope="r2"] [data-incident="wi-new"]').exists()).toBe(true))
  expect(lastCall('/maintenance/winch/incidents')!.options.body.materials).toEqual([{ itemId: 'i1', quantity: 1 }, { itemId: 'i2', quantity: null }])
  // the recorded incident shows which material does not fit
  expect(page.find('[data-incident="wi-new"] [data-incident-incompatible]').text()).toContain('Material that does not work together: i1, i2')
  expect(page.find('[data-incident="wi1"] [data-incident-incompatible]').exists()).toBe(false)
})

it ('Opens the camera first on phones and tablets, the gallery as second choice', async () => {
  const matchMedia = window.matchMedia
  window.matchMedia = vi.fn((query: string) => ({ matches: query === '(pointer: coarse)', media: query, addEventListener: vi.fn(), removeEventListener: vi.fn() })) as any
  try {
    const page = await mountWinch()
    await flushPromises()
    const picker = page.find('[data-rope="r2"] [data-photo-picker]')
    expect(picker.find('[data-take-photo]').text()).toBe('Take photo')
    expect(picker.find('[data-choose-photo]').text()).toBe('From gallery')
    expect(picker.find('[data-camera-input]').attributes('capture')).toBe('environment')
    expect(picker.find('[data-photo-input]').attributes('capture')).toBeUndefined()
  } finally {
    window.matchMedia = matchMedia
  }
})

it ('Offers only the file dialog on computers', async () => {
  const page = await mountWinch()
  await flushPromises()
  const picker = page.find('[data-rope="r2"] [data-photo-picker]')
  expect(picker.find('[data-take-photo]').exists()).toBe(false)
  expect(picker.find('[data-choose-photo]').text()).toBe('Upload photo')
})

// --- winch students at the side of an instructor

const trainingSelects = (page: any) => page.find('[data-add-training]').findAllComponents({ name: 'USelect' })

it ('Lets an instructor enter a student with the launches of today', async () => {
  const page = await mountWinch()
  const section = page.find('[data-training]')
  const entry = section.find('[data-training-entry="wtr1"]')
  expect(entry.find('[data-training-student]').text()).toBe('Schüler, Sven')
  expect(entry.text()).toContain('Instructor: Test, Tina')

  // instructors enter only for themselves: no choice of the instructor
  expect(trainingSelects(page)).toHaveLength(1)
  expect(section.find('[data-confirm-training]').attributes('disabled')).toBeDefined()
  trainingSelects(page)[0].vm.$emit('update:modelValue', 'p-sara')
  await flushPromises()
  const launches = section.find('input[data-training-new-launches]')
  await launches.setValue('3')
  await launches.trigger('blur')
  await flushPromises()
  await section.find('[data-add-training]').trigger('submit')
  await flushPromises()
  const call = calls().filter(candidate => /\/trainings$/.test(candidate.url)).at(-1)!
  expect(call.options).toMatchObject({ method: 'POST', body: { studentId: 'p-sara', instructorId: 'p-tina', launches: 3 } })
  await vi.waitFor(() => expect(page.find('[data-training-entry="wtr-new"]').exists()).toBe(true))
  expect(page.find('[data-training-entry="wtr-new"] [data-training-student]').text()).toBe('Anfang, Sara')
})

it ('Corrects the launches of a student', async () => {
  const page = await mountWinch()
  const entry = page.find('[data-training-entry="wtr1"]')
  expect(entry.find('[data-save-training]').attributes('disabled')).toBeDefined()
  const input = entry.find('input[data-training-launches]')
  await input.setValue('6')
  await input.trigger('blur')
  await flushPromises()
  await entry.find('[data-save-training]').trigger('click')
  await flushPromises()
  expect(lastCall('/maintenance/winch/trainings/wtr1')!.options).toMatchObject({ method: 'PUT', body: { launches: 6 } })
})

it ('Shows the students of the day read only to members who do not instruct', async () => {
  ;(globalThis as any).__winchTraining = {
    trainings: [{ id: 'wtr1', instructor: { id: 'p-tina', name: 'Test, Tina' }, student: { id: 'p-sven', name: 'Schüler, Sven' }, launches: 4, editable: false }],
    addable: false, instructors: [], students: []
  }
  try {
    const page = await mountWinch()
    expect(page.find('[data-training-entry="wtr1"] [data-training-count]').text()).toBe('4 launches')
    expect(page.find('[data-training-launches]').exists()).toBe(false)
    expect(page.find('[data-add-training]').exists()).toBe(false)

    // nothing entered and nothing to enter: no section at all
    ;(globalThis as any).__winchTraining = { trainings: [], addable: false, instructors: [], students: [] }
    const empty = await mountWinch()
    expect(empty.find('[data-training]').exists()).toBe(false)
  } finally {
    delete (globalThis as any).__winchTraining
  }
})

it ('Lets winch book administrators choose the instructor', async () => {
  ;(globalThis as any).__winchTraining = {
    trainings: [], addable: true,
    instructors: [{ id: 'p-ivo', name: 'Instruktor, Ivo' }, { id: 'p-tina', name: 'Test, Tina' }],
    students: [{ id: 'p-sven', name: 'Schüler, Sven' }]
  }
  try {
    const page = await mountWinch('testoperationsadmin')
    expect(page.find('[data-no-trainings]').text()).toBe('No student entered yet.')
    const [instructor, student] = trainingSelects(page)
    instructor.vm.$emit('update:modelValue', 'p-tina')
    student.vm.$emit('update:modelValue', 'p-sven')
    await flushPromises()
    await page.find('[data-add-training]').trigger('submit')
    await flushPromises()
    const call = calls().filter(candidate => /\/trainings$/.test(candidate.url)).at(-1)!
    expect(call.options.body).toEqual({ studentId: 'p-sven', instructorId: 'p-tina', launches: 1 })
  } finally {
    delete (globalThis as any).__winchTraining
  }
})

it ('Warns when a student is entered twice for the same instructor', async () => {
  const page = await mountWinch()
  trainingSelects(page)[0].vm.$emit('update:modelValue', 'p-sven')
  await flushPromises()
  await page.find('[data-add-training]').trigger('submit')
  await flushPromises()
  // the entry stays as it was
  expect(page.findAll('[data-training-entry]')).toHaveLength(1)
})

it ('Lets winch book administrators retire a rope of today, a new one takes its place', async () => {
  // members do not retire ropes
  let page = await mountWinch()
  expect(page.find('[data-retire-rope]').exists()).toBe(false)
  expect(page.find('[data-retired]').exists()).toBe(false)

  page = await mountWinch('testoperationsadmin')
  await page.find('[data-rope="r1"] [data-retire-rope]').trigger('click')
  await vi.waitFor(() => expect(document.body.querySelector('[data-retire-total]')).not.toBeNull())
  expect(document.body.querySelector('[data-retire-total]')!.textContent).toBe('Launches in total: 1514')
  expect(document.body.textContent).toContain('A new rope “Seil 1” without launches and incidents takes its place.')
  const comment = document.body.querySelector('[data-retire-comment]') as HTMLTextAreaElement
  comment.value = 'Verschlissen'
  comment.dispatchEvent(new Event('input'))
  const loads = calls().filter(call => call.url === '/maintenance/winch/days/today').length
  ;(document.body.querySelector('[data-retire-confirm]') as HTMLButtonElement).click()
  await flushPromises()
  expect(lastCall('/maintenance/winch/settings/ropes/r1/retire')!.options).toMatchObject({ method: 'POST', body: { comment: 'Verschlissen' } })
  // the page of today is loaded again
  await vi.waitFor(() => expect(calls().filter(call => call.url === '/maintenance/winch/days/today').length).toBeGreaterThan(loads))
})
