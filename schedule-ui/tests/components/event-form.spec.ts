import { mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import EventForm from '~/components/event/event-form.vue'
import { event, forgetEvents, refuse, useEventsOf } from '../support-events'

beforeEach(async () => { await useUserStore().login({ username: 'testeventadmin', password: 'x' }) })
afterEach(() => {
  forgetEvents()
  document.body.innerHTML = ''
})

const open = async (props: object = {}) => {
  const form = await mountSuspended(EventForm, { props: { open: true, ...props } })
  await vi.waitFor(() => expect(document.querySelector('[data-event-name]')).not.toBeNull())
  return form
}
const get = <T extends HTMLElement>(selector: string) => document.querySelector<T>(selector)!
const type = async (selector: string, value: string) => {
  const input = get<HTMLInputElement>(selector)
  input.value = value
  input.dispatchEvent(new Event('input', { bubbles: true }))
  input.dispatchEvent(new Event('change', { bubbles: true }))
  await nextTick()
}
const submit = () => get('#event-form').dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))

it('needs a title and a start, the end has to be later', async () => {
  const form = await open()
  const save = get<HTMLButtonElement>('[data-save-event]')
  expect(save.disabled).toBe(true)
  await type('[data-event-name]', 'AGM')
  await type('[data-event-starts]', '2027-03-05T19:00')
  expect(save.disabled).toBe(false)
  await type('[data-event-ends]', '2027-03-05T19:00')
  expect(save.disabled).toBe(true)
  expect(document.body.textContent).toContain('The end has to be after the start.')
  await type('[data-event-ends]', '')
  submit()
  await vi.waitFor(() => expect(form.emitted('saved')).toHaveLength(1))
  expect((form.emitted('saved')![0] as any)[0]).toMatchObject({ name: 'AGM', startsAt: '2027-03-05T19:00', endsAt: null, joinMode: 'CODE', quorumType: null, quorumValue: null })
})

it('explains what joining without the code needs', async () => {
  const listed = { ...event('e1', 'PLANNED'), management: { version: 1, joinMode: 'LIST', quorumType: null, quorumValue: null } }
  await open({ event: listed })
  expect(get('[data-event-list-hint]').textContent).toContain('bylaws')
})

it('keeps the minutes when the details change and stays open after a conflict', async () => {
  const stored = event('e1', 'PLANNED', { management: { version: 4, joinMode: 'CODE', quorumType: 'COUNT', quorumValue: 20, chairperson: 'Anna Albers', dulyConvened: true } })
  useEventsOf(stored)
  const form = await open({ event: stored })
  expect(get<HTMLInputElement>('[data-event-starts]').value).toBe('2027-03-05T19:00')
  expect(get<HTMLInputElement>('[data-event-quorum-value]').value).toBe('20')
  refuse(409)
  submit()
  await vi.waitFor(() => expect(get('[data-event-form-error]').textContent).toContain('Somebody else'))
  expect(form.emitted('saved')).toBeUndefined()
  delete (globalThis as any).__eventsStatus
  await type('[data-event-quorum-value]', '30')
  submit()
  await vi.waitFor(() => expect(form.emitted('saved')).toHaveLength(1))
  expect((form.emitted('saved')![0] as any)[0].management).toMatchObject({ quorumType: 'COUNT', quorumValue: 30, chairperson: 'Anna Albers', dulyConvened: true })
})
