import { mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import Event from '~/pages/events/[id]/index.vue'
import Join from '~/pages/events/join.vue'
import { event, forgetEvents, poll, pollCall, refuse, useEventsOf, usePollsOf } from '../support-events'

const PART = { joinedAt: '2027-03-05T18:05:00Z', leftAt: null, description: 'Agenda', present: 2, votingReason: 'ELIGIBLE', eligibleFrom: null, youthVote: 'JOINT', youthRepresentative: null, representsYouth: false }

/** The live channel under the hands of the test: `signal` sends one to the page. */
let signal: (name: string, data?: string) => void
let channels = 0
beforeEach(async () => {
  channels = 0
  vi.stubGlobal('fetch', vi.fn(async () => {
    channels++
    const body = new ReadableStream({ start: (controller) => { signal = (name, data = '') => controller.enqueue(new TextEncoder().encode(`event:${name}\ndata:${data}\n\n`)) } })
    return { ok: true, body }
  }))
  await useUserStore().login({ username: 'testuser', password: 'x' })
})
afterEach(() => {
  vi.unstubAllGlobals()
  forgetEvents()
  delete (globalThis as any).__ownClubs
  document.body.innerHTML = ''
})

const open = async (status: string, more: object = {}) => {
  useEventsOf(event('e1', status, { management: null, ...more }))
  const page = await mountSuspended(Event, { route: '/events/e1' })
  await vi.waitFor(() => expect(page.find('[data-event-status]').exists()).toBe(true))
  return page
}

it('joins with a code while the event runs, after reading about the data', async () => {
  const page = await open('RUNNING')
  await vi.waitFor(() => expect(page.find('[data-join-privacy] a').attributes('href')).toBe('https://verein.de/datenschutz'))
  expect(page.find('[data-join-submit]').attributes('disabled')).toBeDefined()
  expect(page.find('[data-join-from-list]').exists()).toBe(false)
  await page.find('[data-join-code]').setValue('abcd 2345')
  await page.find('[data-join-form]').trigger('submit')
  await vi.waitFor(() => expect(page.find('[data-participation]').text()).toContain('You are taking part'))
  expect(page.find('[data-present-count]').text()).toContain('12 members')
  expect(page.find('[data-event-join]').exists()).toBe(false)
  // participants get another channel than members
  expect(channels).toBe(2)
})

it.each([[403, 'member list'], [404, 'does not exist'], [409, 'not running'], [429, '15 minutes'], [500, 'did not work']])('tells why joining was refused (%i)', async (status, text) => {
  const page = await open('RUNNING', { joinFromList: true })
  refuse(status)
  await page.find('[data-join-from-list]').trigger('click')
  await vi.waitFor(() => expect(page.find('[data-join-error]').text()).toContain(text))
})

it('cannot be joined before the start, after the end or for somebody else', async () => {
  for (const [status, text] of [['PLANNED', 'once the event has started'], ['ENDED', 'Only participants']] as const) {
    const page = await open(status)
    expect(page.find('[data-event-join]').text()).toContain(text)
    expect(page.find('[data-join-form]').exists()).toBe(false)
  }
  const user = useUserStore()
  user.user!.impersonator = 'admin'
  const page = await open('RUNNING')
  expect(page.find('[data-join-blocked]').text()).toContain('cannot join here')
  expect(page.find('[data-join-form]').exists()).toBe(false)
})

it.each([
  [{}, 'You may vote'],
  [{ representsYouth: true }, 'also cast the vote of the youth'],
  [{ votingReason: 'YOUTH', representsYouth: true }, 'no vote of your own'],
  [{ votingReason: 'YOUTH', youthRepresentative: 'Albers, Anna' }, 'Albers, Anna casts its vote'],
  [{ votingReason: 'YOUTH' }, 'not been decided'],
  [{ votingReason: 'YOUTH', youthVote: 'NONE' }, 'no vote in your club'],
  [{ votingReason: 'WAITING', eligibleFrom: '2027-06-01' }, '06/01/2027'],
  [{ votingReason: 'NO_ENTRY_DATE' }, 'entry date is missing'],
  [{ votingReason: 'STATUS' }, 'member status']
])('explains the right to vote %j', async (more, text) => {
  expect((await open('RUNNING', { participation: { ...PART, ...more } })).find('[data-voting-right]').text()).toContain(text)
})

it('leaves after asking and can come back', async () => {
  const page = await open('RUNNING', { participation: PART })
  await page.find('[data-leave]').trigger('click')
  await vi.waitFor(() => expect(document.querySelector('[data-confirm-leave]')).not.toBeNull())
  document.querySelector<HTMLElement>('[data-confirm-leave]')!.click()
  await vi.waitFor(() => expect(page.find('[data-participation]').text()).toContain('You have left'))
  expect(page.find('[data-join-form]').exists()).toBe(true)
})

it('follows the event live', async () => {
  const page = await open('RUNNING', { participation: PART })
  await vi.waitFor(() => expect(channels).toBe(1))
  signal('attendance', '7')
  await vi.waitFor(() => expect(page.find('[data-present-count]').text()).toContain('7 members'))
  useEventsOf(event('e1', 'ENDED', { management: null, participation: PART }))
  signal('event')
  await vi.waitFor(() => expect(page.find('[data-participation]').text()).toContain('You took part'), 3000)
  expect(page.find('[data-leave]').exists()).toBe(false)
})

it('offers the other club when the QR code is the one of another one', async () => {
  (globalThis as any).__ownClubs = [{ id: 't9', slug: 'b', name: 'Other club', shortName: 'O', current: false, open: true }]
  const own = await mountSuspended(Join, { route: '/events/join?club=t9&code=ABCD2345' })
  expect(own.find('[data-other-club]').text()).toContain('Other club')
  expect(own.find('[data-change-club]').text()).toBe('Change club')
  const foreign = await mountSuspended(Join, { route: '/events/join?club=t8&code=ABCD2345' })
  expect(foreign.find('[data-change-club]').text()).toBe('Sign in to the other club')
  const here = await mountSuspended(Join, { route: '/events/join?code=ABCD2345' })
  expect((here.find('[data-join-code]').element as HTMLInputElement).value).toBe('ABCD 2345')
})

it('brings a poll as soon as it is opened and votes in it', async () => {
  const page = await open('RUNNING', { participation: PART })
  expect(page.find('[data-no-polls]').exists()).toBe(true)
  await vi.waitFor(() => expect(channels).toBe(1))
  usePollsOf(poll('p', 'OPEN', { management: null }))
  signal('polls')
  await vi.waitFor(() => expect(page.find('[data-poll="p"]').exists()).toBe(true), { timeout: 2000 })
  expect(page.find('[data-event-polls] [aria-live]').text()).toContain('Question p')
  await page.find('[data-option="yes"]').trigger('click')
  await vi.waitFor(() => expect(pollCall()).toEqual({ url: '/events/e1/polls/p/vote', method: 'PUT', body: { optionIds: ['yes'], youth: false } }))
  // before the body is emptied, the page still changes
  page.unmount()
})

it('asks for no polls without taking part, and does not vote for somebody else', async () => {
  usePollsOf(poll('p', 'OPEN', { management: null }))
  expect((await open('RUNNING')).find('[data-event-polls]').exists()).toBe(false)
  useUserStore().user!.impersonator = 'admin'
  const page = await open('RUNNING', { participation: PART })
  await vi.waitFor(() => expect(page.find('[data-not-own]').exists()).toBe(true))
  expect(page.find('[data-option]').exists()).toBe(false)
})
