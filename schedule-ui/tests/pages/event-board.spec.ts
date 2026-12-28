import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import BoardPage from '~/pages/events/[id]/board.vue'
import Templates from '~/pages/events/templates.vue'
import { activityCalls, forgetEvents, organized, useEventCategories, useEventsOf, useEventTasks, useEventTemplates } from '../support-events'

const realFetch = globalThis.fetch
beforeEach(async () => {
  globalThis.fetch = vi.fn(() => Promise.reject(new Error('offline'))) as any
  await useUserStore().login({ username: 'testuser', password: 'x' })
  useEventsOf(organized('a1', { organizers: [{ id: 'u-anna', name: 'Albers, Anna' }, { id: String(useUserStore().user!.id), name: 'Me' }] }))
})
// a page left open would follow the address of the next test
const mounted: { unmount: () => void }[] = []
afterEach(() => {
  mounted.splice(0).forEach(page => page.unmount())
  globalThis.fetch = realFetch
  forgetEvents()
})

const task = (id: string, more: object = {}) => ({
  id, aircraftId: null, workshopId: null, templateId: null, title: `Task ${id}`, description: null, level: null, status: 'OPEN', durationMinutes: null, deadline: null, fromTemplate: false, defect: null,
  checklistTotal: 0, checklistDone: 0, noteCount: 0, doneBy: null, doneAt: null, signedBy: null, signedAt: null, taskCategory: null, prerequisites: [], assignees: [], ...more
})
const stubs = { ConfirmationDialog: true }
const mount = async (query = '') => {
  const page = await mountSuspended(BoardPage, { route: `/events/a1/board${query}`, global: { stubs } })
  mounted.push(page)
  await flushPromises()
  return page
}
const cards = (page: any) => page.findAll('[data-task]').map((card: any) => card.attributes('data-task'))
const catering = { id: 'cat', name: 'Catering', color: 'BLUE', position: 0, taskCount: 1, templateCount: 0 }

it('shows cards with who is responsible and filters by area and own tasks', async () => {
  useEventCategories(catering)
  useEventTasks(task('t1', { taskCategory: catering, assignees: [{ id: 'u-anna', name: 'Albers, Anna' }] }),
    task('t2', { status: 'DONE', assignees: [{ id: String(useUserStore().user!.id), name: 'Me' }], doneBy: { id: 'u-anna', name: 'Albers, Anna' }, doneAt: '2027-07-01T10:00:00Z' }))
  const page = await mount()
  expect(cards(page)).toEqual(['t1', 't2'])
  expect(page.find('[data-task="t1"] [data-card-assignees]').text()).toBe('Albers, Anna')
  // nothing is signed off here
  expect(page.find('[data-task="t2"]').text()).not.toContain('sign')
  expect(cards(await mount('?mine=1'))).toEqual(['t2'])
  expect(cards(await mount('?category=cat'))).toEqual(['t1'])
})

it('moves a card on the board of the activity', async () => {
  useEventTasks(task('t1'))
  const page = await mount()
  await page.find('[data-task="t1"]').trigger('dragstart')
  const columns = page.findAll('section[aria-label]')
  await columns[1]!.trigger('dragover')
  await columns[1]!.trigger('drop')
  await flushPromises()
  expect(activityCalls()).toEqual([{ method: 'PUT', url: '/events/a1/tasks/t1/status', body: { status: 'IN_PROGRESS' } }])
})

it('creates a task without level, visit and defect', async () => {
  const page = await mount()
  await page.find('[data-add-task]').trigger('click')
  await vi.waitFor(() => expect(document.querySelector('#task-form')).not.toBeNull())
  expect(document.querySelector('[data-testid="task-assignees"]')).not.toBeNull()
  expect(document.querySelector('#task-form')!.textContent).not.toContain('Beginner')
  const title = document.querySelector<HTMLInputElement>('#task-form input')!
  title.value = 'Order food'
  title.dispatchEvent(new Event('input', { bubbles: true }))
  await nextTick()
  document.querySelector('#task-form')!.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
  await vi.waitFor(() => expect(activityCalls()).toHaveLength(1))
  const { method, url, body } = activityCalls()[0]!
  expect([method, url]).toEqual(['POST', '/events/a1/tasks'])
  expect(body).toMatchObject({ title: 'Order food', assigneeIds: [], prerequisiteIds: [] })
  for (const field of ['level', 'workshopId', 'defectId']) expect(body).not.toHaveProperty(field)
})

it('opens a task with everything organizers may do, without signing it off', async () => {
  useEventTasks(task('t1', { status: 'DONE', assignees: [{ id: 'u-anna', name: 'Albers, Anna' }] }))
  await mount('?task=t1')
  await vi.waitFor(() => expect(document.querySelector('[data-detail-assignees]')?.textContent).toContain('Responsible: Albers, Anna'))
  expect(document.querySelector('[data-duplicate]')).not.toBeNull()
  const dialog = document.querySelector('[role="dialog"]')!.textContent!
  expect(dialog).toContain('Back to work')
  expect(dialog).not.toContain('Sign off')
  expect(dialog).not.toContain('Material')
})

it('keeps the templates of the activities with types and own areas', async () => {
  await useUserStore().login({ username: 'testeventadmin', password: 'x' })
  useEventCategories(catering)
  const template = { id: 'tpl', title: 'Order food', description: null, documents: [], durationMinutes: 30, types: [{ id: 'type-camp', name: 'Camp' }], checklist: ['Bread'], taskCategory: catering, prerequisites: [] }
  useEventTemplates(template, { ...template, id: 'all', title: 'Mow', types: [], taskCategory: null })
  const page = await mountSuspended(Templates, { global: { stubs } })
  mounted.push(page)
  await flushPromises()
  expect(page.findAll('[data-testid="template-applies"]').map(label => label.text())).toEqual(['Camp', 'Every type'])
  await page.find('[data-template-group="cat"] button[aria-label="Edit template"]').trigger('click')
  await vi.waitFor(() => expect(document.querySelector('[data-testid="template-event-types"]')?.textContent).toContain('Camp'))
  document.querySelector('#template-form')!.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
  await vi.waitFor(() => expect(activityCalls()).toHaveLength(1))
  const { url, body } = activityCalls()[0]!
  expect(url).toBe('/events/task-templates/tpl')
  expect(body).toEqual({ title: 'Order food', description: '', documents: [], durationMinutes: 30, typeIds: ['type-camp'], checklist: ['Bread'], taskCategoryId: 'cat', prerequisiteIds: [] })
})
