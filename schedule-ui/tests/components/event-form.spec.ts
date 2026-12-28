import { mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import EventForm from '~/components/event/event-form.vue'
import { activityCalls, event, forgetEvents, organized, refuse, useEventsOf } from '../support-events'

beforeEach(async () => { await useUserStore().login({ username: 'testeventadmin', password: 'x' }) })
afterEach(() => {
  forgetEvents()
  document.body.innerHTML = ''
})

const choose = async (kind: 'MEETING' | 'ACTIVITY') => {
  await vi.waitFor(() => expect(document.querySelector('[data-event-kind]')).not.toBeNull())
  expect(document.querySelector('[data-event-name]')).toBeNull()
  document.querySelector<HTMLElement>(`[data-event-kind] [value="${kind}"]`)!.click()
  await nextTick()
}
const open = async (props: object = {}) => {
  const form = await mountSuspended(EventForm, { props: { open: true, ...props } })
  // a new one asks for the kind first
  if (!('event' in props)) await choose('MEETING')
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

it('asks for what an activity needs instead of quorum and code', async () => {
  const form = await mountSuspended(EventForm, { props: { open: true } })
  await choose('ACTIVITY')
  await vi.waitFor(() => expect(document.querySelector('[data-event-type]')).not.toBeNull())
  expect(document.querySelector('[data-event-join-mode]')).toBeNull()
  expect(document.querySelector('[data-event-quorum-type]')).toBeNull()
  expect(get('[data-event-add-hint]').textContent).toContain('Nobody is notified yet')
  const save = get<HTMLButtonElement>('[data-save-event]')
  await type('[data-event-name]', 'Camp')
  await type('[data-event-starts]', '2027-07-05T10:00')
  await type('[data-registration-until]', '2027-07-06')
  expect(save.disabled).toBe(true)
  await type('[data-registration-until]', '2027-07-05')
  await type('[data-max-participants]', '0')
  expect(save.disabled).toBe(true)
  await type('[data-max-participants]', '20')
  submit()
  await vi.waitFor(() => expect(form.emitted('saved')).toHaveLength(1))
  // nothing of a meeting: the backend refuses it
  expect((form.emitted('saved')![0] as any)[0]).toMatchObject({ kind: 'ACTIVITY', name: 'Camp', typeId: null, selfRegistration: true, registrationUntil: '2027-07-05', maxParticipants: 20,
    joinMode: null, quorumType: null, quorumValue: null, chairperson: null, dulyConvened: false })
})

it('keeps every field of an activity that is changed', async () => {
  const stored = organized('a1', { type: { id: 'type-camp', name: 'Camp' }, selfRegistration: false, registrationUntil: '2027-07-01', maxParticipants: 12 })
  useEventsOf(stored)
  const form = await open({ event: stored })
  expect(document.querySelector('[data-event-kind]')).toBeNull()
  submit()
  await vi.waitFor(() => expect(form.emitted('saved')).toHaveLength(1))
  expect(activityCalls()[0]).toMatchObject({ method: 'PUT', url: '/events/a1', body: { version: 3, kind: 'ACTIVITY', name: 'Activity a1', startsAt: '2027-07-05T10:00', description: 'Bring a tent', typeId: 'type-camp',
    selfRegistration: false, registrationUntil: '2027-07-01', maxParticipants: 12, joinMode: null } })
})
