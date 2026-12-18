import { mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import Manage from '~/pages/events/[id]/manage.vue'
import { event, forgetEvents, poll, refuse, useEventsOf, usePollsOf } from '../support-events'

beforeEach(async () => { await useUserStore().login({ username: 'testeventadmin', password: 'x' }) })
afterEach(() => {
  forgetEvents()
  document.body.innerHTML = ''
})

const open = async (status: string, more: object = {}) => {
  useEventsOf(event('e1', status, more))
  const page = await mountSuspended(Manage, { route: '/events/e1/manage', global: { stubs: { ConfirmationDialog: { props: ['modalTitle'], template: '<b data-delete>{{ modalTitle }}</b>' } } } })
  await vi.waitFor(() => expect(page.find('[data-event-progress]').exists()).toBe(true))
  return page
}
const inBody = (selector: string) => vi.waitFor(() => {
  const found = document.querySelector<HTMLElement>(selector)
  expect(found).not.toBeNull()
  return found!
})

it('shows the state, the quorum and what is still missing', async () => {
  const page = await open('PLANNED')
  expect(page.findAll('[data-event-progress] li').map(step => step.text())).toEqual(['Planned', 'Running', 'Ended'])
  expect(page.find('[aria-current="step"]').text()).toBe('Planned')
  expect(page.find('[data-member-view]').exists()).toBe(true)
  expect(page.find('[data-event-quorum]').text()).toContain('3 votes or more (25 %)')
  expect(page.find('[data-event-quorum]').text()).toContain('11 votes')
  expect(page.find('[data-no-voting-status]').exists()).toBe(false)
  expect(page.find('[data-no-privacy-url] a').attributes('href')).toBe('/settings?tab=events&section=eventData')
})

it('takes the next step only after asking', async () => {
  const page = await open('PLANNED')
  await page.find('[data-event-step]').trigger('click')
  const confirm = await inBody('[data-confirm-step]')
  expect(page.find('[aria-current="step"]').text()).toBe('Planned')
  confirm.click()
  await vi.waitFor(() => expect(page.find('[aria-current="step"]').text()).toBe('Running'))
})

it('saves the minutes with the rest of the event unchanged', async () => {
  const page = await open('RUNNING')
  expect(page.find('[data-save-minutes]').attributes('disabled')).toBeDefined()
  await page.find('[data-event-minute-taker]').setValue('Ben Becker')
  expect(page.find('[data-save-minutes]').attributes('disabled')).toBeUndefined()
  await page.find('[data-event-minutes] form').trigger('submit')
  await vi.waitFor(() => expect(page.find('[data-save-minutes]').attributes('disabled')).toBeDefined())
  expect((page.find('[data-event-minute-taker]').element as HTMLInputElement).value).toBe('Ben Becker')
  expect((page.find('[data-event-chairperson]').element as HTMLInputElement).value).toBe('Anna Albers')
  expect(page.find('[data-event-quorum]').text()).toContain('3 votes or more (25 %)')
})

it('does not end the event when the minutes cannot be saved', async () => {
  const page = await open('RUNNING')
  await page.find('[data-event-proceedings]').setValue('Honours')
  refuse(500)
  await page.find('[data-event-step]').trigger('click')
  ;(await inBody('[data-confirm-step]')).click()
  await new Promise(resolve => setTimeout(resolve, 50))
  expect(page.find('[aria-current="step"]').text()).toBe('Running')
  expect((page.find('[data-event-proceedings]').element as HTMLTextAreaElement).value).toBe('Honours')
})

it('cannot delete a running event and changes nothing in an ended one', async () => {
  expect((await open('RUNNING')).find('[data-delete]').exists()).toBe(false)
  const ended = await open('ENDED')
  expect(ended.find('[data-delete]').text()).toContain('Permanently delete')
  for (const control of ['[data-edit-event]', '[data-event-step]', '[data-save-minutes]', '[data-no-privacy-url]']) expect(ended.find(control).exists()).toBe(false)
  expect(ended.find('[data-event-chairperson]').attributes('disabled')).toBeDefined()
})

it('tells when the event does not exist', async () => {
  const page = await mountSuspended(Manage, { route: '/events/gone/manage' })
  await vi.waitFor(() => expect(page.text()).toContain('This event does not exist'))
})

it('does not end while votes from the room are missing', async () => {
  usePollsOf(poll('p', 'CLOSED', { management: { external: 2 } }))
  const page = await open('RUNNING')
  await vi.waitFor(() => expect(page.find('[data-external-missing]').exists()).toBe(true))
  await page.find('[data-event-step]').trigger('click')
  await inBody('[data-results-missing]')
  expect((await inBody('[data-confirm-step]') as HTMLButtonElement).disabled).toBe(true)
})

it('tells that ending closes open polls, and keeps the votes there are while one is open', async () => {
  usePollsOf(poll('p', 'OPEN'))
  const page = await open('RUNNING')
  await vi.waitFor(() => expect(page.find('[data-poll-open-hint]').exists()).toBe(true))
  await page.find('[data-event-step]').trigger('click')
  expect((await inBody('[data-closes-polls]')).textContent).toContain('open vote is closed')
  expect((await inBody('[data-confirm-step]') as HTMLButtonElement).disabled).toBe(false)
})
