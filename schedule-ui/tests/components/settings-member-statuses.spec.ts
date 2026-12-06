import { mountSuspended } from '@nuxt/test-utils/runtime'
import { beforeEach, expect, it, vi } from 'vitest'
import MemberStatuses from '~/components/settings/member-statuses.vue'

const calls = () => ((globalThis as any).__apiCalls ??= []) as { url: string, options: any }[]
const lastPut = () => calls().filter(call => call.url === '/settings/member-statuses' && call.options.method === 'PUT').at(-1)

beforeEach(() => { calls().length = 0 })

const mountStatuses = async () => {
  await useUserStore().login({ username: 'testscheduleadmin', password: 'howwouldiknow' })
  const component = await mountSuspended(MemberStatuses)
  await vi.waitFor(() => expect(component.find('[data-member-status="Aktiv"]').exists()).toBe(true))
  return component
}

it ('Lists the statuses with their meaning and the statuses only members have', async () => {
  const component = await mountStatuses()

  const active = component.find('[data-member-status="Aktiv"]')
  expect((active.find('[data-member-status-name]').element as HTMLInputElement).value).toBe('Aktiv')
  expect(active.text()).toContain('12 members')
  expect(active.find('[data-member-status-add]').attributes('aria-checked')).toBe('true')
  expect(component.find('[data-member-status="Passiv"] [data-member-status-available]').attributes('aria-checked')).toBe('false')
  // not set up: no switches, can be set up
  const honorary = component.find('[data-member-status="Ehrenmitglied"]')
  expect(honorary.text()).toContain('not set up')
  expect(honorary.find('[data-member-status-add]').exists()).toBe(false)
  expect(honorary.find('[data-member-status-configure]').exists()).toBe(true)
})

it ('Saves the set up statuses in their order', async () => {
  const component = await mountStatuses()
  await component.find('[data-member-status="Passiv"] [data-member-status-available]').trigger('click')
  await component.find('[data-member-status="Fördernd"] [data-member-status-remove]').trigger('click')
  await component.find('[data-member-status="Ehrenmitglied"] [data-member-status-configure]').trigger('click')

  await component.find('form').trigger('submit')

  await vi.waitFor(() => expect(component.text()).toContain('Member statuses saved'))
  expect(lastPut()!.options.body).toEqual({ statuses: [
    { name: 'Aktiv', addToSchedule: true, defaultAvailable: true },
    { name: 'Passiv', addToSchedule: true, defaultAvailable: true },
    { name: 'Ehrenmitglied', addToSchedule: false, defaultAvailable: false }
  ] })
})

it ('Adds a status, which is added to the plans and can by default', async () => {
  const component = await mountStatuses()
  await component.find('[data-member-status-new]').trigger('click')
  const inputs = component.findAll('[data-member-status-name]')
  await inputs.at(-1)!.setValue(' Schnupper ')

  await component.find('form').trigger('submit')

  await vi.waitFor(() => expect(lastPut()).toBeDefined())
  expect(lastPut()!.options.body.statuses.at(-1)).toEqual({ name: 'Schnupper', addToSchedule: true, defaultAvailable: true })
})

it ('Refuses blank and duplicate names before saving', async () => {
  const component = await mountStatuses()
  await component.find('[data-member-status-new]').trigger('click')
  await component.find('form').trigger('submit')
  await vi.waitFor(() => expect(component.text()).toContain('Every status needs a name'))

  await component.findAll('[data-member-status-name]').at(-1)!.setValue(' AKTIV')
  await component.find('form').trigger('submit')
  await vi.waitFor(() => expect(component.text()).toContain('every name may appear only once'))
  expect(lastPut()).toBeUndefined()
})
