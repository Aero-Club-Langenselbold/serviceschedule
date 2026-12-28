import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import EventPage from '~/pages/events/[id]/index.vue'
import Events from '~/pages/events/index.vue'
import ManagePage from '~/pages/events/[id]/manage.vue'
import { activity, activityCalls, event, forgetEvents, organized, refuse, registration, useEventsOf, useRegistrations } from '../support-events'

// the live channel stays closed here
const realFetch = globalThis.fetch
beforeEach(async () => {
  globalThis.fetch = vi.fn(() => Promise.reject(new Error('offline'))) as any
  await useUserStore().login({ username: 'testuser', password: 'x' })
})
// a page left open would follow the address of the next test
const mounted: { unmount: () => void }[] = []
afterEach(() => {
  mounted.splice(0).forEach(page => page.unmount())
  globalThis.fetch = realFetch
  forgetEvents()
})

const stubs = { ConfirmationDialog: { props: ['onConfirm', 'modalTitle'], template: '<button data-confirm :data-title="modalTitle" @click="onConfirm()" />' } }
const mount = async (page: any, id: string, path: string) => {
  const wrapper = await mountSuspended(page, { route: `/events/${id}${path}`, global: { stubs } })
  mounted.push(wrapper)
  await flushPromises()
  return wrapper
}
const body = <T extends HTMLElement = HTMLElement>(selector: string) => document.body.querySelector<T>(selector)
const shown = async (selector: string) => {
  await vi.waitFor(() => expect(body(selector)).not.toBeNull())
  return body(selector)!
}

it('shows meetings and activities in one list, with a filter only when there are both', async () => {
  useEventsOf(activity('camp', {}, { type: { id: 't', name: 'Camp' }, ownStatus: 'ACCEPTED', organizes: true }), activity('party', {}, { cancelled: true, status: 'RUNNING' }))
  let page = await mount(Events, '', '')
  expect(page.find('[data-kind-filter]').exists()).toBe(false)
  expect(page.find('[data-event="camp"] [data-event-type]').text()).toBe('Camp')
  expect(page.find('[data-event="camp"] [data-own-answer]').text()).toBe('You are coming')
  expect(page.find('[data-event="party"] [data-event-type]').text()).toBe('Activity')
  expect(page.find('[data-event="party"] [data-event-cancelled]').text()).toBe('Cancelled')
  // only what the user organizes, and an activity taking place is not joined with a code
  expect(page.findAll('[data-manage-event]').map(link => link.attributes('href'))).toEqual(['/events/camp/manage'])
  expect(page.find('[data-event-join]').exists()).toBe(false)

  useEventsOf(activity('camp'), event('agm', 'PLANNED'))
  page = await mount(Events, '', '')
  await page.find('[data-kind="ACTIVITY"]').trigger('click')
  await vi.waitFor(() => expect(page.findAll('[data-event]').map(card => card.attributes('data-event'))).toEqual(['camp']))
})

it('lets members answer an invitation with companions', async () => {
  useEventsOf(activity('a1', { own: { status: 'INVITED', companions: 0, invited: true }, organizers: [{ id: 'o', name: 'Otto Organizer' }], maxParticipants: 10, accepted: 3, companions: 2 }))
  const page = await mount(EventPage, 'a1', '')
  expect(page.text()).toContain('Bring a tent')
  expect(page.find('[data-organizers]').text()).toContain('Otto Organizer')
  expect(page.find('[data-places]').text()).toContain('5 places left')
  expect(page.find('[data-names-hidden]').exists()).toBe(true)
  expect(page.findAll('[data-answer]').map(button => button.attributes('data-answer'))).toEqual(['ACCEPTED', 'MAYBE', 'DECLINED'])
  expect(page.find('[data-withdraw]').exists()).toBe(false)
  await page.find('input[data-companions]').setValue('2')
  await page.find('[data-answer="ACCEPTED"]').trigger('click')
  await flushPromises()
  expect(activityCalls()).toEqual([{ method: 'PUT', url: '/events/a1/registrations/me', body: { status: 'ACCEPTED', companions: 2 } }])
  expect(page.find('[data-own-status]').text()).toContain('You are coming · with 2 companions')
})

it('registers without invitation, withdraws, and tells when it is refused', async () => {
  useEventsOf(activity('a1'))
  const page = await mount(EventPage, 'a1', '')
  // nothing to decline
  expect(page.findAll('[data-answer]').map(button => button.attributes('data-answer'))).toEqual(['ACCEPTED', 'MAYBE'])
  refuse(409)
  await page.find('[data-answer="ACCEPTED"]').trigger('click')
  await flushPromises()
  expect(page.find('[data-answer-error]').text()).toContain('not enough places')
  delete (globalThis as any).__eventsStatus
  await page.find('[data-answer="MAYBE"]').trigger('click')
  await flushPromises()
  expect(page.find('[data-answer-error]').exists()).toBe(false)
  await page.find('[data-withdraw]').trigger('click')
  await flushPromises()
  expect(activityCalls().at(-1)).toMatchObject({ method: 'DELETE', url: '/events/a1/registrations/me' })
  expect(page.find('[data-own-status]').exists()).toBe(false)
})

it('says why nobody can answer', async () => {
  for (const [details, hint] of [[{ selfRegistration: false }, 'data-invited-only'], [{ registrationOpen: false }, 'data-registration-closed'], [{ cancelledAt: '2027-03-01T10:00:00Z', registrationOpen: false }, 'data-activity-cancelled']] as const) {
    useEventsOf(activity('a1', details))
    const page = await mount(EventPage, 'a1', '')
    expect(page.find(`[${hint}]`).exists()).toBe(true)
    expect(page.find('[data-answer]').exists()).toBe(false)
    mounted.splice(0).forEach(other => other.unmount())
  }
})

it('shows the names to who is coming, without anything only organizers may know', async () => {
  useEventsOf(activity('a1', { namesVisible: true, accepted: 1, own: { status: 'ACCEPTED', companions: 0, invited: true } }))
  useRegistrations(registration('r1', 'Albers, Anna', 'ACCEPTED', { companions: 1, invited: null, reachable: null }))
  const page = await mount(EventPage, 'a1', '')
  expect(page.find('[data-registration="r1"]').text()).toContain('Albers, Anna')
  for (const selector of ['[data-invite]', '[data-edit-registration]', '[data-count]', '[data-unreachable]']) expect(page.find(selector).exists()).toBe(false)
})

it('lets organizers manage an activity, but neither name organizers nor delete it', async () => {
  useEventsOf(organized('a1', { organizers: [{ id: '1234', name: 'Albers, Anna' }], accepted: 1 }))
  useRegistrations(registration('r2', 'Becker, Ben', 'DECLINED'), registration('r3', 'Conrad, Carl', 'INVITED', { reachable: false }), registration('r1', 'Albers, Anna', 'ACCEPTED'))
  const page = await mount(ManagePage, 'a1', '/manage')
  expect(page.find('[data-open-board]').attributes('href')).toBe('/events/a1/board')
  expect(page.find('[data-edit-event]').exists()).toBe(true)
  expect(page.find('[data-edit-organizers]').exists()).toBe(false)
  expect(page.findAll('[data-title]').some(button => button.attributes('data-title')!.startsWith('Delete'))).toBe(false)
  // nothing of a meeting
  for (const selector of ['[data-event-step]', '[data-event-progress]', '[data-event-quorum]']) expect(page.find(selector).exists()).toBe(false)
  expect(page.findAll('[data-registration]').map(row => row.attributes('data-registration'))).toEqual(['r1', 'r3', 'r2'])
  expect(page.find('[data-count="INVITED"]').text()).toContain('1')
  expect(page.find('[data-unreachable]').text()).toContain('1 member has never signed in')

  await page.find('[data-invite]').trigger('click')
  await shown('[data-invite-mode]')
  expect((body<HTMLButtonElement>('[data-confirm-invite]'))!.disabled).toBe(true)
  body('[data-invite-mode] [value="STATUSES"]')!.click()
  ;(await shown('[data-invite-status="Passiv"]')).click()
  await nextTick()
  body('[data-confirm-invite]')!.click()
  await vi.waitFor(() => expect(activityCalls().at(-1)).toEqual({ method: 'POST', url: '/events/a1/invitations', body: { memberStatuses: ['Passiv'] } }))

  await page.find('[data-registration="r3"] [data-edit-registration]').trigger('click')
  await shown('[data-edit-companions]')
  const companions = body<HTMLInputElement>('input[data-edit-companions]')!
  companions.value = '3'
  companions.dispatchEvent(new Event('input', { bubbles: true }))
  await nextTick()
  body('#registration-form')!.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
  await vi.waitFor(() => expect(activityCalls().at(-1)).toEqual({ method: 'PUT', url: '/events/a1/registrations/r3', body: { status: 'ACCEPTED', companions: 3 } }))
})

it('lets event administrators name organizers, cancel and delete', async () => {
  await useUserStore().login({ username: 'testeventadmin', password: 'x' })
  useEventsOf(organized('a1', { organizers: [{ id: '1234', name: 'Albers, Anna' }] }, { status: 'RUNNING' }))
  const page = await mount(ManagePage, 'a1', '/manage')
  // while it takes place it is cancelled first
  expect(page.find('[data-title^="Delete the activity"]').exists()).toBe(false)
  await page.find('[data-edit-organizers]').trigger('click')
  await shown('[data-save-organizers]')
  await vi.waitFor(() => expect(body<HTMLButtonElement>('[data-save-organizers]')!.disabled).toBe(false))
  body('[data-save-organizers]')!.click()
  await vi.waitFor(() => expect(activityCalls().at(-1)).toEqual({ method: 'PUT', url: '/events/a1/organizers', body: { userIds: ['1234'] } }))
  await page.find('[data-cancel-activity]').trigger('click')
  ;(await shown('[data-confirm-cancel]')).click()
  await vi.waitFor(() => expect(page.find('[data-event-cancelled]').exists()).toBe(true))
  expect(activityCalls().at(-1)).toMatchObject({ method: 'POST', url: '/events/a1/cancel' })
  expect(page.find('[data-title^="Delete the activity"]').exists()).toBe(true)
  expect(page.find('[data-invite]').exists()).toBe(false)
})
