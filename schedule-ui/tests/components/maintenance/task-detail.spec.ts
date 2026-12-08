import { mountSuspended } from '@nuxt/test-utils/runtime'
import { expect, it, vi } from 'vitest'
import TaskDetail from '~/components/maintenance/task-detail.vue'

const stubs = { ConfirmationDialog: true }

const mountDetail = async (taskId: string, username = 'testuser') => {
  await useUserStore().login({ username, password: 'howwouldiknow' })
  const wrapper = await mountSuspended(TaskDetail, { props: { taskId, open: true }, global: { stubs } })
  await vi.waitFor(() => expect(document.body.textContent).toContain('Vorne'))
  return wrapper
}
const duplicateButton = () => document.body.querySelector<HTMLButtonElement>('[data-duplicate]')

it ('Offers duplicating a task only to maintenance administrators', async () => {
  const wrapper = await mountDetail('k1')
  expect(duplicateButton()).toBeNull()
  wrapper.unmount()
})

it ('Duplicates a task, also a signed off one, and hands the copy over for editing', async () => {
  const wrapper = await mountDetail('k2', 'testmaintenanceadmin')
  // signed off: it cannot be edited any more, but copied
  expect(document.body.querySelector('[aria-label="Edit task"]')).toBeNull()
  duplicateButton()!.click()

  await vi.waitFor(() => expect(wrapper.emitted('duplicated')).toHaveLength(1))
  const calls = (globalThis as any).__apiCalls as { url: string, options: any }[]
  const duplicated = calls.filter(call => call.url === '/maintenance/tasks/k2/duplicate').at(-1)!
  expect(duplicated.options).toMatchObject({ method: 'POST', body: { name: 'Haube polieren (copy)' } })

  const copy = wrapper.emitted('duplicated')![0]![0] as { id: string, title: string, status: string, signedAt: string | null, checklist: { done: boolean }[] }
  expect(copy).toMatchObject({ id: 'k-copy', title: 'Haube polieren (copy)', status: 'OPEN', signedAt: null })
  expect(copy.checklist.map(item => item.done)).toEqual([false, false])
  wrapper.unmount()
})
