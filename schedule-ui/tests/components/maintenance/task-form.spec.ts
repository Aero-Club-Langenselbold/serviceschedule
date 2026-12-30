import { mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, expect, it, vi } from 'vitest'
import TaskForm from '~/components/maintenance/task-form.vue'
import { tasksWaitingFor } from '~/composables/useMaintenance'

const k1 = { id: 'k1', title: 'Reifen prüfen', status: 'OPEN' }
const elsewhere = { id: 'k0', title: 'Reifen wechseln', status: 'DONE' }
const task = { id: 'k3', title: 'Rad ausbauen', description: null, documents: [], templateDocuments: [], level: 'BEGINNER', durationMinutes: null, deadline: null,
  defect: null, workshopId: 's1', checklist: [], prerequisites: [k1, elsewhere] }
const slot = { id: 's1', aircraftId: 'a1', startDate: '2026-11-01', endDate: '2026-11-20', note: null } as any

afterEach(() => { delete (globalThis as any).__boardTasks })

it ('Finds every task that waits for a task, also over several ones', () => {
  const ref = (id: string) => ({ id, title: id, status: 'OPEN' as const })
  const tasks = [{ id: 'a', prerequisites: [] }, { id: 'b', prerequisites: [ref('a')] }, { id: 'c', prerequisites: [ref('b')] }, { id: 'd', prerequisites: [] }]
  expect([...tasksWaitingFor('a', tasks)]).toEqual(['a', 'b', 'c'])
  expect([...tasksWaitingFor('c', tasks)]).toEqual(['c'])
})

it ('Offers the tasks that may come first and saves the chosen ones', async () => {
  await useUserStore().login({ username: 'testmaintenanceadmin', password: 'howwouldiknow' })
  // k4 waits for the edited task, so it cannot come before it
  // the same title in two task categories
  const twin = (id: string, name: string) => ({ id, title: 'Reinigen', status: 'OPEN', taskCategory: { id: name, name, color: 'BLUE' } })
  ;(globalThis as any).__boardTasks = [twin('k5', 'Tragflächen'), twin('k6', 'Rumpf'), { id: 'k3', title: 'Rad ausbauen', status: 'OPEN' }, { id: 'k4', title: 'Rad einbauen', status: 'OPEN', prerequisites: [{ id: 'k3', title: 'Rad ausbauen', status: 'OPEN' }] }]
  const wrapper = await mountSuspended(TaskForm, { props: { open: true, task: task as any, aircraftId: 'a1', defects: [], workshops: [slot], workshopId: 's1' } })
  const select = () => wrapper.findAllComponents({ name: 'USelectMenu' }).find(menu => menu.attributes('data-testid') === 'task-prerequisites' || menu.props('icon') === 'i-lucide-list-ordered')!
  await vi.waitFor(() => expect((select().props('items') as { label: string }[]).map(item => item.label)).toEqual(['Haube polieren', 'Reifen wechseln', 'Rumpf · Reifen prüfen', 'Rumpf · Reinigen', 'Tragflächen · Reinigen']))
  // the one of another board stays chosen
  expect(select().props('modelValue')).toEqual(['k1', 'k0'])

  select().vm.$emit('update:modelValue', ['k1', 'k2'])
  await nextTick()
  document.body.querySelector<HTMLFormElement>('form#task-form')!.requestSubmit()
  const calls = (globalThis as any).__apiCalls as { url: string, options: any }[]
  await vi.waitFor(() => expect(calls.filter(call => call.url === '/maintenance/tasks/k3' && call.options?.method === 'PUT').at(-1)?.options.body.prerequisiteIds).toEqual(['k1', 'k2']))
  wrapper.unmount()
})
