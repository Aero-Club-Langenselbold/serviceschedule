import { mountSuspended } from '@nuxt/test-utils/runtime'
import { beforeEach, expect, it, vi } from 'vitest'
import Operations from '~/components/settings/operations.vue'

const calls = () => ((globalThis as any).__apiCalls ??= []) as { url: string, options: any }[]
const lastPut = (url: string) => calls().filter(call => call.url === url && call.options.method === 'PUT').at(-1)

beforeEach(() => { calls().length = 0 })

const mountSettings = async (section: string) => {
  await useUserStore().login({ username: 'testoperationsadmin', password: 'howwouldiknow' })
  const component = await mountSuspended(Operations, { props: { section }, global: { stubs: { ConfirmationDialog: true } } })
  await vi.waitFor(() => expect(component.find('[data-operations-list="directions"]').exists()).toBe(true))
  return component
}

const values = (component: Awaited<ReturnType<typeof mountSettings>>, list: string, field: string) =>
  component.findAll(`[data-operations-list="${list}"] [data-field="${field}"]`).map(input => (input.element as HTMLInputElement).value)

it ('Saves the directions in their order and keeps their ids', async () => {
  const component = await mountSettings('directions')
  expect(values(component, 'directions', 'name')).toEqual(['25', '07'])

  const list = component.find('[data-operations-list="directions"]')
  await list.findAll('[data-operations-list-up]')[1]!.trigger('click')
  await list.find('[data-operations-list-add]').trigger('click')
  await list.findAll('[data-field="name"]')[2]!.setValue(' 34 ')
  await list.find('form').trigger('submit')

  await vi.waitFor(() => expect(lastPut('/operations/settings/directions')).toBeDefined())
  expect(lastPut('/operations/settings/directions')!.options.body).toEqual({ directions: [{ id: 'dir-07', name: '07' }, { id: 'dir-25', name: '25' }, { id: null, name: '34' }] })
})

it ('Refuses a name used twice and an empty one, like the backend', async () => {
  const component = await mountSettings('directions')
  const list = component.find('[data-operations-list="directions"]')
  await list.findAll('[data-field="name"]')[1]!.setValue('25')
  expect(list.find('[data-operations-list-invalid]').text()).toBe('A name is in the list twice.')
  await list.findAll('[data-field="name"]')[1]!.setValue(' ')
  expect(list.find('[data-operations-list-invalid]').text()).toBe('Every row needs a name.')
  await list.find('form').trigger('submit')
  expect(lastPut('/operations/settings/directions')).toBeUndefined()
})

it ('Checks the phone numbers of the contacts', async () => {
  const component = await mountSettings('contacts')
  const list = component.find('[data-operations-list="contacts"]')
  expect(values(component, 'contacts', 'phone')).toEqual(['112'])
  await list.find('[data-field="phone"]').setValue('call me')
  expect(list.find('[data-operations-list-invalid]').text()).toBe('“Phone” is not valid.')
})

it ('Assigns the ropes per direction and refuses two ropes in one position', async () => {
  const component = await mountSettings('ropePositions')
  const assignment = component.find('[data-rope-assignment]')
  expect(assignment.find('[data-follow-direction]').attributes('aria-checked')).toBe('true')
  expect(assignment.findAll('[data-direction-position]').length).toBe(4)
  // the counter of every rope belongs to a position, also while the names follow the direction
  expect(assignment.findAll('[data-fixed-position]').length).toBe(2)
  expect(assignment.find('[data-counted-at-hint]').exists()).toBe(true)

  await assignment.find('form').trigger('submit')
  await vi.waitFor(() => expect(lastPut('/operations/settings/rope-assignment')).toBeDefined())
  expect(lastPut('/operations/settings/rope-assignment')!.options.body).toEqual({
    followDirection: true,
    fixed: [{ ropeId: 'r1', positionId: 'pos-l' }, { ropeId: 'r2', positionId: 'pos-r' }],
    directions: [
      { directionId: 'dir-25', ropes: [{ ropeId: 'r1', positionId: 'pos-l' }, { ropeId: 'r2', positionId: 'pos-r' }] },
      { directionId: 'dir-07', ropes: [{ ropeId: 'r1', positionId: 'pos-r' }, { ropeId: 'r2', positionId: 'pos-l' }] }
    ]
  })
})

it ('Lists the documents with their file', async () => {
  const component = await mountSettings('documents')
  const document_ = component.find('[data-operations-document="Betriebshandbuch"]')
  expect(document_.text()).toContain('handbuch.pdf')
  expect(document_.text()).toContain('Albers, Anna')
  expect(component.find('[data-document-upload-save]').attributes('disabled')).toBeDefined()
})
