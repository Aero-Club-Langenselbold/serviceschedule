import { mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, expect, it, vi } from 'vitest'
import Attendance from '~/components/event/attendance.vue'
import JoinCode from '~/components/event/join-code.vue'
import MinutesForm from '~/components/event/minutes-form.vue'
import { attendanceCall, event, forgetEvents, useAttendance, useEventsOf } from '../support-events'

afterEach(() => {
  forgetEvents()
  document.body.innerHTML = ''
})

const attendee = (id: string, name: string, more: object = {}) => ({ id, name, memberStatus: 'Aktiv', votingReason: 'ELIGIBLE', eligibleFrom: null, joinedAt: '2027-03-05T18:05:00Z', leftAt: null,
  selfJoined: true, addedBy: null, representsYouth: false, ...more })

const open = async (status: string, attendance: object = {}) => {
  const shown = event('e1', status)
  useEventsOf(shown)
  useAttendance(attendance)
  const section = await mountSuspended(Attendance, { props: { event: shown as any } })
  await new Promise(resolve => setTimeout(resolve, 20))
  return section
}

it('shows who is there, who left and whether that is enough', async () => {
  const section = await open('RUNNING', {
    present: 2, presentVotes: 1, attendees: [attendee('a0', 'Adam, Alf', { leftAt: '2027-03-05T19:05:00Z' }), attendee('a1', 'Albers, Anna'),
      attendee('a2', 'Becker, Ben', { selfJoined: false, addedBy: 'Clausen, Clara', votingReason: 'WAITING', eligibleFrom: '2027-06-01' })]
  })
  expect(section.find('[data-present]').text()).toContain('2')
  expect(section.find('[data-present-votes]').text()).toContain('1 of 11')
  expect(section.find('[data-quorum]').text()).toContain('No quorum (3 needed)')
  expect(section.findAll('[data-attendee]').map(row => row.attributes('data-attendee'))).toEqual(['a1', 'a2', 'a0'])
  expect(section.find('[data-attendee="a2"]').text()).toContain('by Clausen, Clara')
  expect(section.find('[data-attendee="a2"] [data-reason]').text()).toBe('May vote from 06/01/2027')

  await section.find('[data-attendee="a1"] [data-left]').trigger('click')
  await vi.waitFor(() => expect(attendanceCall()).toEqual({ url: '/events/e1/attendees/a1/left', method: 'PUT', body: { left: true } }))
  await vi.waitFor(() => expect(section.find('[data-attendee="a0"] [data-left]').attributes('disabled')).toBeUndefined())
  await section.find('[data-attendee="a0"] [data-left]').trigger('click')
  await vi.waitFor(() => expect(attendanceCall().body).toEqual({ left: false }))
})

it('enters members who are not there yet', async () => {
  const section = await open('RUNNING')
  expect(section.find('[data-no-attendees]').exists()).toBe(true)
  await section.find('[data-member-search-field]').setValue('be')
  await vi.waitFor(() => expect(section.find('[data-candidate="p2"]').exists()).toBe(true))
  expect(section.find('[data-candidate="p1"] [data-choose-candidate]').exists()).toBe(false)
  await section.find('[data-candidate="p2"] [data-choose-candidate]').trigger('click')
  await vi.waitFor(() => expect(attendanceCall().body).toEqual({ participantId: 'p2' }))
})

it('asks for the representative of the youth before the start, only where the youth votes together', async () => {
  expect((await open('PLANNED')).find('[data-event-attendance]').exists()).toBe(false)
  const planned = await open('PLANNED', { youthVote: true })
  expect(planned.find('[data-youth-warning]').text()).toContain('no vote')
  expect(planned.find('[data-present]').exists()).toBe(false)
  const running = await open('RUNNING', { youthVote: true, youthRepresentative: { id: 'p1', name: 'Albers, Anna', present: false } })
  expect(running.find('[data-youth-warning]').text()).toContain('not present')
  await running.find('[data-remove-youth]').trigger('click')
  await vi.waitFor(() => expect(attendanceCall()).toEqual({ url: '/events/e1/youth-representative', method: 'PUT', body: { participantId: null } }))
})

it('changes nothing after the end', async () => {
  const ended = await open('ENDED', { attendees: [attendee('a1', 'Albers, Anna')], youthVote: true })
  expect(ended.find('[data-attendee="a1"]').exists()).toBe(true)
  for (const control of ['[data-left]', '[data-recheck]', '[data-member-search]', '[data-choose-youth]']) expect(ended.find(control).exists()).toBe(false)
})

it('shows the code as QR code and renews it after asking', async () => {
  const shown = event('e1', 'RUNNING', { management: { joinCode: 'ABCD2345' } })
  useEventsOf(shown)
  const section = await mountSuspended(JoinCode, { props: { event: shown as any } })
  expect(section.find('[data-code]').text()).toBe('ABCD 2345')
  await vi.waitFor(() => expect(section.find('[data-event-qr] svg').exists()).toBe(true))
  await section.find('[data-renew-code]').trigger('click')
  await vi.waitFor(() => expect(document.querySelector('[data-confirm-renew]')).not.toBeNull())
  document.querySelector<HTMLElement>('[data-confirm-renew]')!.click()
  await vi.waitFor(() => expect((section.emitted('saved')![0] as any)[0].management.joinCode).toBe('WXYZ6789'))
  expect(joinUrl('ABCD2345', 't1')).toMatch(/\/events\/join\?club=t1&code=ABCD2345$/)
})

it('does not overwrite what somebody else wrote into the minutes meanwhile', async () => {
  const of = (version: number, chairperson: string) => event('e1', 'RUNNING', { management: { version, chairperson, minuteTaker: null, convocation: null, dulyConvened: false, agendaAnnounced: false, proceedings: null } }) as any
  useEventsOf(event('e1', 'RUNNING'))
  const form = await mountSuspended(MinutesForm, { props: { event: of(1, 'Anna') } })
  await form.find('[data-event-proceedings]').setValue('Reports')
  // the mocked answer carries the version that was sent plus one
  const sentVersion = async () => {
    const before = form.emitted('saved')?.length ?? 0
    await form.find('form').trigger('submit')
    await vi.waitFor(() => expect(form.emitted('saved')?.length).toBe(before + 1))
    return (form.emitted('saved')!.at(-1) as any)[0].management.version - 1
  }
  // a change elsewhere on the event does no harm, one of the minutes has to become a conflict
  await form.setProps({ event: of(2, 'Anna') })
  await form.setProps({ event: of(3, 'Ben') })
  expect(await sentVersion()).toBe(2)
})

it('removes only who was entered by mistake, after asking', async () => {
  const section = await open('RUNNING', { attendees: [attendee('a1', 'Albers, Anna'), attendee('a2', 'Becker, Ben', { selfJoined: false, removable: true })] })
  expect(section.findAll('[data-remove-attendee]')).toHaveLength(1)
  await section.find('[data-attendee="a2"] [data-remove-attendee]').trigger('click')
  await vi.waitFor(() => expect(document.querySelector('[data-confirm-remove]')).not.toBeNull())
  expect(attendanceCall()).toBeUndefined()
  document.querySelector<HTMLElement>('[data-confirm-remove]')!.click()
  await vi.waitFor(() => expect(attendanceCall()).toEqual({ url: '/events/e1/attendees/a2', method: 'DELETE', body: undefined }))
})
