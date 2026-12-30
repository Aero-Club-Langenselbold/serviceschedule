import { mockNuxtImport, mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { beforeEach, expect, it, vi } from 'vitest'
import NotificationBell from '~/components/notification-bell.vue'

const mockNavigateTo = vi.hoisted(() => vi.fn())
mockNuxtImport('navigateTo', () => mockNavigateTo)

beforeEach(async () => {
  mockNavigateTo.mockClear()
  ;(globalThis as any).__notifications = undefined
  await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
})

const mountBell = async () => {
  const wrapper = await mountSuspended(NotificationBell)
  await flushPromises()
  return wrapper
}
const openList = async (wrapper: Awaited<ReturnType<typeof mountBell>>) => {
  await wrapper.find('[data-notification-bell]').trigger('click')
  await vi.waitFor(() => expect(document.body.querySelector('[data-notification-list]')).not.toBeNull())
}

it ('Shows the number of unread notifications at the bell', async () => {
  const wrapper = await mountBell()
  expect(wrapper.find('[data-notification-bell]').text()).toContain('1')
  expect(wrapper.find('[data-notification-bell]').attributes('aria-label')).toContain('1 unread')
  wrapper.unmount()
})

it ('Lists the notifications with the assigned defect', async () => {
  const wrapper = await mountBell()
  await openList(wrapper)
  const list = document.body.querySelector('[data-notification-list]')!
  expect(list.textContent).toContain('testadmin assigned a defect to you')
  expect(list.textContent).toContain('D-1234 · Riss in der Haube')
  // without a known actor
  expect(list.textContent).toContain('Someone assigned a defect to you')
  wrapper.unmount()
})

it ('Jumps to the defect and marks the notification read', async () => {
  const wrapper = await mountBell()
  await openList(wrapper)
  ;(document.body.querySelector('[data-notification="n1"]') as HTMLButtonElement).click()
  await flushPromises()

  expect(mockNavigateTo).toHaveBeenCalledWith({ path: '/maintenance/defects', query: { defect: 'd1' } })
  expect(wrapper.find('[data-notification-bell]').attributes('aria-label')).toContain('No unread')
  wrapper.unmount()
})

it ('Marks all notifications read at once', async () => {
  const wrapper = await mountBell()
  await openList(wrapper)
  ;(document.body.querySelector('[data-mark-all-read]') as HTMLButtonElement).click()
  await flushPromises()

  expect(wrapper.find('[data-notification-bell]').attributes('aria-label')).toContain('No unread')
  wrapper.unmount()
})

it ('Lists a submitted checklist and opens it', async () => {
  const wrapper = await mountBell()
  await openList(wrapper)
  const list = document.body.querySelector('[data-notification-list]')!
  expect(list.textContent).toContain('Albers, Anna completed a checklist that is waiting for approval')
  expect(list.textContent).toContain('D-1234 · Start of operations')

  document.body.querySelector<HTMLButtonElement>('[data-notification="n2"]')!.click()
  await vi.waitFor(() => expect(mockNavigateTo).toHaveBeenCalledWith('/operations/checklists/c1'))
  wrapper.unmount()
})

it ('Lists events and opens the page they are about', async () => {
  const item = (id: string, type: string, question: string | null = null) => ({ id, type, createdAt: '2026-11-10T11:00:00Z', read: true, actor: null, defect: null,
    event: { id: 'ev1', name: 'Jahreshauptversammlung', startsAt: '2027-03-05T19:00:00', question } })
  ;(globalThis as any).__notifications = [item('e1', 'EVENT_PUBLISHED'), item('e2', 'EVENT_POLL_OPENED', 'Entlastung des Vorstands?'), item('e3', 'EVENT_DELETION_DUE'),
    item('e4', 'EVENT_PROTOCOL_MISSING'), item('e5', 'EVENT_NOT_ENDED')]
  for (const [id, title, line, target] of [
    ['e1', 'New event', '03/05/2027', '/events/ev1'],
    ['e2', 'A vote is open', 'JahreshauptversammlungEntlastung des Vorstands?', '/events/ev1'],
    ['e3', 'will be deleted soon', 'Jahreshauptversammlung', '/events/ev1/manage'],
    ['e4', 'minutes of an event are not saved', 'Jahreshauptversammlung', '/events/ev1/manage'],
    ['e5', 'has not been ended', 'Jahreshauptversammlung', '/events/ev1/manage']
  ] as const) {
    const wrapper = await mountBell()
    await openList(wrapper)
    const button = document.body.querySelector<HTMLButtonElement>(`[data-notification="${id}"]`)!
    expect(button.textContent).toContain(title)
    expect(button.querySelector('[data-notification-event]')!.textContent).toContain(line)
    button.click()
    await vi.waitFor(() => expect(mockNavigateTo).toHaveBeenLastCalledWith(target))
    wrapper.unmount()
  }
})

it ('Leads from a failing source of the flight preparation to its settings', async () => {
  ;(globalThis as any).__notifications = [{ id: 'f1', type: 'FLIGHT_DATA_MISSING', createdAt: '2026-11-10T11:00:00Z', read: true, actor: null, defect: null }]
  const wrapper = await mountBell()
  await openList(wrapper)
  const button = document.body.querySelector<HTMLButtonElement>('[data-notification="f1"]')!
  expect(button.textContent).toContain('has not answered for about a day')
  button.click()
  await vi.waitFor(() => expect(mockNavigateTo).toHaveBeenLastCalledWith('/settings?tab=flightPreparation'))
  wrapper.unmount()
})

it ('Leads from an activity to its page, its administration or the task', async () => {
  const item = (id: string, type: string, task: object | null = null) => ({ id, type, createdAt: '2026-11-10T11:00:00Z', read: true, actor: { id: 'u', name: 'Eva Muster' }, defect: null,
    event: { id: 'ev1', name: 'Sommerlager', startsAt: '2027-07-05T10:00:00', question: null, task } })
  ;(globalThis as any).__notifications = [item('a1', 'EVENT_INVITED'), item('a2', 'EVENT_ORGANIZER_ADDED'), item('a3', 'EVENT_CANCELLED'), item('a4', 'EVENT_TASK_ASSIGNED', { id: 't1', title: 'Essen bestellen' })]
  for (const [id, line, target] of [
    ['a1', '07/05/2027', '/events/ev1'], ['a2', 'Sommerlager', '/events/ev1/manage'], ['a3', 'Sommerlager', '/events/ev1'],
    ['a4', 'SommerlagerEssen bestellen', { path: '/events/ev1/board', query: { task: 't1' } }]
  ] as const) {
    const wrapper = await mountBell()
    await openList(wrapper)
    const button = document.body.querySelector<HTMLButtonElement>(`[data-notification="${id}"]`)!
    expect(button.querySelector('[data-notification-event]')!.textContent).toContain(line)
    button.click()
    await vi.waitFor(() => expect(mockNavigateTo).toHaveBeenLastCalledWith(target))
    wrapper.unmount()
  }
})

it ('Lists new and changed bug reports and feature requests and opens them', async () => {
  const wrapper = await mountBell()
  await openList(wrapper)
  const list = document.body.querySelector('[data-notification-list]')!
  expect(list.querySelector('[data-notification="n3"]')!.textContent).toContain('Albers, Anna reported a new bug/feature request')
  expect(list.querySelector('[data-notification="n3"] [data-notification-request]')!.textContent).toContain('Feature · Dunkles Design')
  expect(list.querySelector('[data-notification="n4"]')!.textContent).toContain('testadmin set your bug/feature request to “Closed”')
  expect(list.querySelector('[data-notification="n4"] [data-notification-request]')!.textContent).toContain('Bug · Login hängt')

  document.body.querySelector<HTMLButtonElement>('[data-notification="n4"]')!.click()
  await vi.waitFor(() => expect(mockNavigateTo).toHaveBeenCalledWith({ path: '/request/list', query: { request: 'rq1' } }))
  wrapper.unmount()
})
