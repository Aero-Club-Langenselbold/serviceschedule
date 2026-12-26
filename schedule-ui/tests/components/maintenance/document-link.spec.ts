import { mountSuspended } from '@nuxt/test-utils/runtime'
import { expect, it, vi } from 'vitest'
import TaskForm from '~/components/maintenance/task-form.vue'
import TemplateForm from '~/components/maintenance/template-form.vue'

const manual = { title: 'Handbuch', url: 'https://www.example.com/handbuch.pdf' }
const template = { id: 't1', title: 'Rumpf reinigen', description: null, documents: [manual], level: 'BEGINNER' as const,
  durationMinutes: null, category: 'AIRCRAFT' as const, aircraftTypes: [], checklist: [], taskCategory: null, prerequisites: [] }
const task = { id: 'k1', title: 'Reifen prüfen', description: null, documents: [manual], templateDocuments: [{ title: 'Aus Vorlage', url: 'https://www.example.com/v.pdf' }],
  level: 'BEGINNER', durationMinutes: null, deadline: null, defect: null, workshopId: null, checklist: [], prerequisites: [] }

const forms = [
  { name: 'template', url: '/maintenance/templates/t1', mount: () => mountSuspended(TemplateForm, { props: { open: true, template, aircraftTypes: [], templates: [] } }) },
  { name: 'task', url: '/maintenance/tasks/k1', mount: () => mountSuspended(TaskForm, { props: { open: true, task: task as any, aircraftId: 'a1', defects: [], workshops: [], workshopId: null } }) }
]
const inputs = (kind: 'title' | 'url') => [...document.body.querySelectorAll<HTMLInputElement>(`input[data-document-${kind}], [data-document-${kind}] input`)]
const click = async (selector: string, index = 0) => {
  document.body.querySelectorAll<HTMLButtonElement>(selector)[index]!.click()
  await nextTick()
}
const enter = async (input: HTMLInputElement, value: string) => {
  input.value = value
  input.dispatchEvent(new Event('input', { bubbles: true }))
  await nextTick()
}
const submit = () => document.body.querySelector<HTMLButtonElement>('button[type="submit"]')!

it.each(forms)('Edits any number of document links of a $name and refuses what is no web address', async ({ name, url, mount }) => {
  await useUserStore().login({ username: 'testmaintenanceadmin', password: 'howwouldiknow' })
  const wrapper = await mount()
  await vi.waitFor(() => expect(inputs('url').map(input => input.value)).toEqual([manual.url]))
  // the ones of the template are only named in the task
  expect(document.body.querySelector('[data-template-documents]')?.textContent?.includes('Aus Vorlage') ?? false).toBe(name === 'task')

  await click('[data-add-document]')
  await click('[data-add-document]')
  await vi.waitFor(() => expect(inputs('url')).toHaveLength(3))
  // a name without address is incomplete, an empty row is not
  expect(submit().disabled).toBe(false)
  await enter(inputs('title')[1]!, 'Neu')
  await vi.waitFor(() => expect(submit().disabled).toBe(true))
  await enter(inputs('url')[1]!, 'javascript:alert(1)')
  await vi.waitFor(() => expect(document.body.textContent).toContain('Not a valid link.'))
  expect(submit().disabled).toBe(true)
  await enter(inputs('url')[1]!, ' www.example.com/neu.pdf ')
  await vi.waitFor(() => expect(submit().disabled).toBe(false))

  const save = async () => {
    document.body.querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }))
    await nextTick()
  }
  await click('[data-remove-document]', 0)
  await vi.waitFor(() => expect(inputs('url')).toHaveLength(2))
  await save()
  await vi.waitFor(() => {
    const saved = ((globalThis as any).__apiCalls as { url: string, options: any }[]).filter(call => call.url === url && call.options?.method === 'PUT').at(-1)
    expect(saved?.options.body.documents).toEqual([{ title: 'Neu', url: 'www.example.com/neu.pdf' }])
  })
  wrapper.unmount()
})
