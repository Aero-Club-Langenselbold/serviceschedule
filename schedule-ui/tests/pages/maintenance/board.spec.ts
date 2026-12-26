import { mountSuspended } from '@nuxt/test-utils/runtime'
import { expect, it, vi } from 'vitest'
import { flushPromises } from '@vue/test-utils'
import Board from '~/pages/maintenance/[id].vue'

const mountBoard = async (username = 'testuser', route = '/maintenance/a1') => {
  await useUserStore().login({ username, password: 'howwouldiknow' })
  const page = await mountSuspended(Board, { route, global: { stubs: { ConfirmationDialog: true, MaintenanceTaskDetail: true } } })
  await vi.waitFor(() => expect(page.html()).toContain('Reifen prüfen'))
  return page
}

it ('Lets every user drag cards, except signed off ones', async () => {
  const page = await mountBoard()
  expect(page.find('li[data-task="k1"]').attributes('draggable')).toBe('true')
  expect(page.find('li[data-task="k2"]').attributes('draggable')).toBe('false')
})

it ('Accepts a dragged card only in the other columns and highlights the target', async () => {
  const page = await mountBoard()
  const [open, inProgress] = page.findAll('section')
  await page.find('li[data-task="k1"]').trigger('dragstart')

  // the own column is no drop target: without preventDefault the browser refuses the drop
  const ownColumn = new Event('dragover', { cancelable: true })
  open!.element.dispatchEvent(ownColumn)
  expect(ownColumn.defaultPrevented).toBe(false)

  const otherColumn = new Event('dragover', { cancelable: true })
  inProgress!.element.dispatchEvent(otherColumn)
  expect(otherColumn.defaultPrevented).toBe(true)
  await nextTick()
  expect(inProgress!.classes()).toContain('outline-primary')

  await page.find('li[data-task="k1"]').trigger('dragend')
  expect(inProgress!.classes()).not.toContain('outline-primary')
})

it ('Shows the board of the current workshop visit and every other visit on request', async () => {
  const page = await mountBoard()
  expect(page.html()).toContain('Workshop period:')
  expect(page.find('[data-visit-select]').text()).not.toContain('Jahresnachprüfung')
  expect(page.html()).not.toContain('Reifen wechseln')

  const other = await mountSuspended(Board, { route: '/maintenance/a1?visit=s0', global: { stubs: { ConfirmationDialog: true, MaintenanceTaskDetail: true } } })
  await vi.waitFor(() => expect(other.html()).toContain('Reifen wechseln'))
  expect(other.html()).not.toContain('Reifen prüfen')
  expect(other.find('[data-visit-select]').text()).toContain('Jahresnachprüfung')
})

it ('Lets maintenance administrators choose the templates for a visit', async () => {
  const page = await mountBoard('testmaintenanceadmin')
  const button = page.findAll('button').find(candidate => candidate.text() === 'Create from templates')!
  await button.trigger('click')

  await vi.waitFor(() => expect(document.body.querySelector('[data-template="t1"]')).not.toBeNull())
  const submit = document.body.querySelector('[data-import-submit]') as HTMLButtonElement
  // nothing is preselected
  expect(submit.disabled).toBe(true)
  // the template is already on the board of the visit
  expect(document.body.querySelector('[data-template="t2"]')?.textContent).toContain('Already on the board')
  expect((document.body.querySelector('[data-template="t2"] button') as HTMLButtonElement).disabled).toBe(true)

  ;(document.body.querySelector('[data-template="t1"] button') as HTMLButtonElement).click()
  await vi.waitFor(() => expect(submit.disabled).toBe(false))
  expect(submit.textContent).toContain('Create 1 task')
  page.unmount()
})

it ('Links to the defect book of the aircraft instead of keeping defects per visit', async () => {
  const page = await mountBoard()
  const link = page.find('[data-defect-book]')
  expect(link.attributes('href')).toBe('/maintenance/defects?aircraft=a1')
  // d1 is open, d3 done
  expect(link.text()).toContain('1')
  expect(page.html()).not.toContain('Defects & findings')
  // and to its logbook
  expect(page.find('[data-logbook-link]').attributes('href')).toBe('/maintenance/logbook?aircraft=a1')
})

it ('Opens the task form for a defect coming from the defect book', async () => {
  await mountBoard('testmaintenanceadmin', '/maintenance/a1?newTaskFor=d1')
  await vi.waitFor(() => expect((document.body.querySelector('input[placeholder]') as HTMLInputElement | null)?.value).toBe('Riss in der Haube'))
})

it ('Opens the copy of a duplicated task for editing right away', async () => {
  const page = await mountBoard('testmaintenanceadmin', '/maintenance/a1?task=k1')
  const copy = { id: 'k-copy', aircraftId: 'a1', aircraftLabel: 'ASK 21 · D-1234', aircraftType: 'ASK 21', aircraftCategory: 'AIRCRAFT', workshopId: 's1',
    title: 'Reifen prüfen (copy)', description: 'Luftdruck laut Handbuch', templateDocuments: [], documents: [], level: 'EXPERIENCED', status: 'OPEN', durationMinutes: 30, deadline: null,
    fromTemplate: false, defect: null, doneBy: null, doneAt: null, signedBy: null, signedAt: null,
    checklist: [{ id: 'c1', text: 'Vorne', done: false, doneBy: null, doneAt: null }, { id: 'c2', text: 'Hinten', done: false, doneBy: null, doneAt: null }],
    notes: [], materials: [], history: [], prerequisites: [] }

  page.findComponent({ name: 'MaintenanceTaskDetail' }).vm.$emit('duplicated', copy)

  // the detail of the original closes, the form edits the copy
  await vi.waitFor(() => expect(useRoute().query.task).toBeUndefined())
  // (a form of an earlier test may still be in the document: take the last one)
  const form = () => [...document.body.querySelectorAll<HTMLFormElement>('form#task-form')].at(-1)!
  await vi.waitFor(() => expect(form().querySelector('input')?.value).toBe('Reifen prüfen (copy)'))
  expect(document.body.textContent).toContain('Edit task')
  expect([...form().querySelectorAll('textarea')].map(area => area.value)).toContain('Vorne\nHinten')

  form().dispatchEvent(new Event('submit'))
  const calls = (globalThis as any).__apiCalls as { url: string, options: any }[]
  await vi.waitFor(() => expect(calls.some(call => call.url === '/maintenance/tasks/k-copy' && call.options.method === 'PUT')).toBe(true))
  page.unmount()
})

it ('Shows the category of a card and filters the board by it', async () => {
  const page = await mountBoard()
  expect(page.find('li[data-task="k1"] [data-card-category]').text()).toBe('Rumpf')
  expect(page.find('li[data-task="k2"] [data-card-category]').exists()).toBe(false)
  // the whole card is drawn in shades of the colour of its category, cards without one stay plain
  const card = page.find('li[data-task="k1"] [role="button"]')
  expect(card.attributes('data-card-color')).toBe('BLUE')
  expect(card.attributes('style')).toContain('--category-50: var(--color-blue-50)')
  expect(card.classes()).toContain('bg-(--category-50)')
  expect(page.find('li[data-task="k2"] [role="button"]').classes()).toContain('bg-default')
  expect(page.find('[data-category-filter]').exists()).toBe(true)

  const fuselage = await mountSuspended(Board, { route: '/maintenance/a1?category=c1', global: { stubs: { ConfirmationDialog: true, MaintenanceTaskDetail: true } } })
  await vi.waitFor(() => expect(fuselage.html()).toContain('Reifen prüfen'))
  expect(fuselage.find('li[data-task="k2"]').exists()).toBe(false)

  const without = await mountSuspended(Board, { route: '/maintenance/a1?category=none', global: { stubs: { ConfirmationDialog: true, MaintenanceTaskDetail: true } } })
  await vi.waitFor(() => expect(without.find('li[data-task="k2"]').exists()).toBe(true))
  expect(without.find('li[data-task="k1"]').exists()).toBe(false)
})

it ('Hides the category filter while the club has no categories', async () => {
  ;(globalThis as any).__taskCategories = []
  try {
    const page = await mountBoard()
    await flushPromises()
    expect(page.find('[data-category-filter]').exists()).toBe(false)
  } finally {
    delete (globalThis as any).__taskCategories
  }
})

it ('Chooses every template of a category at once', async () => {
  const page = await mountBoard('testmaintenanceadmin')
  const button = page.findAll('button').find(candidate => candidate.text() === 'Create from templates')!
  await button.trigger('click')

  // (a dialog of an earlier test may still be in the document: take the last one)
  const group = (id: string) => [...document.body.querySelectorAll(`[data-template-group="${id}"]`)].at(-1)!
  await vi.waitFor(() => expect(document.body.querySelector('[data-template-group="c1"]')).not.toBeNull())
  // in the order of the categories, the templates without one last
  const groups = [...document.body.querySelectorAll('[data-template-group]')].slice(-2).map(element => element.getAttribute('data-template-group'))
  expect(groups).toEqual(['c1', 'none'])
  expect(group('c1').textContent).toContain('Rumpf')
  expect(group('none').textContent).toContain('Without task area')
  // t2 (without category) is already on the board: nothing left to choose there
  expect((group('none').querySelector('[data-group-toggle]') as HTMLButtonElement).disabled).toBe(true)

  ;(group('c1').querySelector('[data-group-toggle]') as HTMLButtonElement).click()
  const submit = [...document.body.querySelectorAll<HTMLButtonElement>('[data-import-submit]')].at(-1)!
  await vi.waitFor(() => expect(submit.textContent).toContain('Create 1 task'))
  expect(group('c1').textContent).toContain('1 of 1 selected')
  page.unmount()
})

it ('Keeps the category of a task when it is edited', async () => {
  const page = await mountBoard('testmaintenanceadmin', '/maintenance/a1?task=k1')
  const task = { id: 'k1', aircraftId: 'a1', aircraftLabel: 'ASK 21 · D-1234', aircraftType: 'ASK 21', aircraftCategory: 'AIRCRAFT', workshopId: 's1',
    title: 'Reifen prüfen', description: null, templateDocuments: [], documents: [], level: 'BEGINNER', status: 'OPEN', durationMinutes: null, deadline: null,
    fromTemplate: false, defect: null, doneBy: null, doneAt: null, signedBy: null, signedAt: null, checklist: [], notes: [], materials: [], history: [], prerequisites: [],
    taskCategory: { id: 'c1', name: 'Rumpf', color: 'BLUE' } }

  page.findComponent({ name: 'MaintenanceTaskDetail' }).vm.$emit('edit', task)

  const form = () => [...document.body.querySelectorAll<HTMLFormElement>('form#task-form')].at(-1)!
  await vi.waitFor(() => expect(form().querySelector('[data-testid="task-category"]')?.textContent).toContain('Rumpf'))
  form().requestSubmit()

  const calls = (globalThis as any).__apiCalls as { url: string, options: any }[]
  await vi.waitFor(() => expect(calls.some(call => call.url === '/maintenance/tasks/k1' && call.options?.method === 'PUT')).toBe(true))
  expect(calls.filter(call => call.url === '/maintenance/tasks/k1' && call.options?.method === 'PUT').at(-1)!.options.body.taskCategoryId).toBe('c1')
})

it ('Shows what a task waits for and does not move it forward until then', async () => {
  const waiting = [{ id: 'k1', title: 'Reifen prüfen', status: 'OPEN' }, { id: 'k2', title: 'Haube polieren', status: 'DONE' }]
  ;(globalThis as any).__boardTasks = [{ id: 'k3', title: 'Reifen montieren', status: 'IN_PROGRESS', prerequisites: waiting }]
  const page = await mountBoard()
  delete (globalThis as any).__boardTasks
  // only what is not done yet
  expect(page.find('li[data-task="k3"] [data-card-blocked]').text()).toBe('Waits for: Reifen prüfen')
  expect(page.find('li[data-task="k1"] [data-card-blocked]').exists()).toBe(false)

  const moves = () => ((globalThis as any).__apiCalls as { url: string }[]).filter(call => call.url === '/maintenance/tasks/k3/status').length
  const drop = async (column: number) => {
    await page.find('li[data-task="k3"]').trigger('dragstart')
    await page.findAll('section')[column]!.trigger('drop')
    await flushPromises()
  }
  const before = moves()
  await drop(2)
  expect(moves()).toBe(before)
  // back is always possible
  await drop(0)
  expect(moves()).toBe(before + 1)
  page.unmount()
})
