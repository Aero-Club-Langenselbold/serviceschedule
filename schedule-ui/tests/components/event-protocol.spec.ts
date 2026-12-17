import { mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import EventProtocol from '~/components/event/protocol.vue'
import { event, forgetEvents, refuse, useEventsOf } from '../support-events'

const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})
beforeEach(() => {
  click.mockClear()
  window.URL.createObjectURL = vi.fn(() => 'blob:protocol')
  window.URL.revokeObjectURL = vi.fn()
})
afterEach(forgetEvents)

const calls = () => (globalThis as any).__protocolCalls ?? []
const open = async (status: string, management: object = {}) => {
  const shown: any = event('e1', status, { management: { protocolSavedAt: null, protocolWaivedAt: null, deletionDate: '2099-06-03', ...management } })
  useEventsOf(shown)
  const section = await mountSuspended(EventProtocol, {
    props: { event: shown }, global: { stubs: { ConfirmationDialog: { props: ['onConfirm'], template: '<b data-waive @click="onConfirm">waive</b>' } } }
  })
  return section
}
const deletion = (section: any) => section.find('[data-event-deletion]').text()

it('a draft or planned event has no minutes, but a date when it goes', async () => {
  for (const status of ['DRAFT', 'PLANNED']) {
    const section = await open(status)
    expect(section.find('[data-protocol-download]').exists()).toBe(false)
    expect(deletion(section)).toContain('does not take place')
  }
  expect(deletion(await open('PLANNED', { deletionDate: null }))).toContain('is not deleted automatically')
})

it('preliminary minutes of a running event do not count as saved', async () => {
  const section = await open('RUNNING', { deletionDate: null })
  expect(deletion(section)).toContain('never deleted automatically')
  await section.find('[data-protocol-download]').trigger('click')
  await vi.waitFor(() => expect(click).toHaveBeenCalled())
  expect(calls()).toEqual(['GET /events/e1/protocol?lang=en'])
  expect((click.mock.instances[0] as any).download).toBe('Minutes-preliminary-2027-03-05.pdf')
  expect(section.emitted('saved')).toBeUndefined()
})

it('reports the final minutes once they arrived, and only the first time', async () => {
  const section = await open('ENDED')
  expect(section.find('[data-protocol-missing]').exists()).toBe(true)
  expect(deletion(section)).toContain('as soon as the minutes have been downloaded')
  await section.find('[data-protocol-download]').trigger('click')
  await vi.waitFor(() => expect(section.emitted('saved')).toHaveLength(1))
  expect(calls()).toEqual(['GET /events/e1/protocol?lang=en', 'POST /events/e1/protocol/saved'])

  await section.setProps({ event: section.emitted('saved')![0]![0] as any })
  expect(section.find('[data-protocol-missing]').exists()).toBe(false)
  expect(section.find('[data-protocol-secured]').text()).toContain('Downloaded')
  expect(deletion(section)).toContain('deleted automatically after')
  await section.find('[data-protocol-download]').trigger('click')
  await vi.waitFor(() => expect(click).toHaveBeenCalledTimes(2))
  expect(calls()).toHaveLength(3)
})

it('a download that failed is not reported', async () => {
  (globalThis as any).__protocolStatus = 500
  const section = await open('ENDED')
  await section.find('[data-protocol-download]').trigger('click')
  await new Promise(resolve => setTimeout(resolve, 20))
  expect(calls()).toEqual(['GET /events/e1/protocol?lang=en'])
  expect(click).not.toHaveBeenCalled()
  expect(section.emitted('saved')).toBeUndefined()
})

it('the club may do without minutes', async () => {
  const section = await open('ENDED')
  await section.find('[data-waive]').trigger('click')
  await vi.waitFor(() => expect(section.emitted('saved')).toHaveLength(1))
  expect(calls()).toEqual(['POST /events/e1/protocol/waive'])
  refuse(500)
  await section.find('[data-waive]').trigger('click')
  await new Promise(resolve => setTimeout(resolve, 20))
  expect(section.emitted('saved')).toHaveLength(1)
})

it('tells when the time is already up', async () => {
  expect(deletion(await open('ENDED', { deletionDate: '2020-06-03' }))).toContain('following night')
  expect(deletion(await open('ENDED', { deletionDate: '2020-06-03', protocolWaivedAt: '2020-04-01T10:00:00Z' }))).toContain('coming night')
})
