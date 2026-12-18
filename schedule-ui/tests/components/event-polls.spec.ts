import { mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, describe, expect, it, vi } from 'vitest'
import Polls from '~/components/event/polls.vue'
import Countdown from '~/components/event/poll-countdown.vue'
import Manager from '~/components/event/poll-manager.vue'
import { event, forgetEvents, poll, resultOf } from '../support-events'

afterEach(() => {
  vi.useRealTimers()
  forgetEvents()
  document.body.innerHTML = ''
})
const inBody = <T extends HTMLElement = HTMLElement>(selector: string) => vi.waitFor(() => {
  const found = document.querySelector<T>(selector)
  expect(found).not.toBeNull()
  return found!
})
const type = async (selector: string, value: string) => {
  const field = await inBody<HTMLInputElement>(selector)
  field.value = value
  field.dispatchEvent(new Event('input', { bubbles: true }))
}
const custom = (...labels: string[]) => [...labels.map((label, index) => ({ id: `c${index}`, kind: 'CUSTOM', label })), { id: 'abstain', kind: 'ABSTAIN', label: null }]

describe('voting', () => {
  const show = (polls: any[], more: object = {}, change = vi.fn(async () => null as number | null)) => mountSuspended(Polls, {
    props: { eventId: 'e1', polls, offset: 0, change, participant: true, ownSession: true, ...more } })

  it('sends a public vote at once and shows the saved one, which can be changed', async () => {
    const change = vi.fn(async () => null)
    const section = await show([poll('p', 'OPEN')], {}, change)
    await section.find('[data-option="yes"]').trigger('click')
    expect(change).toHaveBeenCalledWith('/p/vote', 'PUT', { optionIds: ['yes'], youth: false })
    await section.setProps({ polls: [poll('p', 'OPEN', { own: { blocked: null, voted: true, optionIds: ['yes'] } })] })
    expect(section.find('[data-option="yes"]').attributes('aria-pressed')).toBe('true')
    expect(section.find('[data-voted]').text()).toContain('Saved: Yes')
    expect(section.find('[data-option="no"]').attributes('disabled')).toBeUndefined()
  })

  it('asks before an anonymous vote, which is final', async () => {
    const change = vi.fn(async () => null)
    const section = await show([poll('p', 'OPEN', { type: 'ANONYMOUS' })], {}, change)
    await section.find('[data-option="no"]').trigger('click')
    expect((await inBody('[data-chosen]')).textContent).toBe('No')
    expect(change).not.toHaveBeenCalled()
    ;(await inBody('[data-confirm-vote]')).click()
    await vi.waitFor(() => expect(change).toHaveBeenCalledOnce())
    await section.setProps({ polls: [poll('p', 'OPEN', { type: 'ANONYMOUS', own: { blocked: null, voted: true, optionIds: [] } })] })
    expect(section.find('[data-voted]').text()).toContain('has been cast')
    expect(section.find('[data-option]').exists()).toBe(false)
  })

  it('takes several answers up to the limit, or only the abstention', async () => {
    const change = vi.fn(async () => null)
    const section = await show([poll('p', 'OPEN', { answerType: 'CUSTOM', maxChoices: 2, options: custom('A', 'B', 'C') })], {}, change)
    const box = (id: string) => section.find(`button[data-option="${id}"], [data-option="${id}"] button`)
    await box('c0').trigger('click')
    await box('c2').trigger('click')
    expect(box('c1').attributes('disabled')).toBeDefined()
    await box('abstain').trigger('click')
    expect(box('c0').attributes('aria-checked')).toBe('false')
    await box('c1').trigger('click')
    expect(box('abstain').attributes('aria-checked')).toBe('false')
    await section.find('form').trigger('submit')
    expect(change).toHaveBeenCalledWith('/p/vote', 'PUT', { optionIds: ['c1'], youth: false })
  })

  it.each([['NO_VOTE', 'no right to vote'], ['EXCLUDED', 'concerns yourself'], ['OUTSIDE', 'in the room'], ['LEFT', 'Join again']])('tells why somebody cannot vote (%s)', async (blocked, text) => {
    const section = await show([poll('p', 'OPEN', { own: { blocked, voted: false, optionIds: [] } })])
    expect(section.find('[data-blocked]').text()).toContain(text)
    expect(section.find('[data-option]').exists()).toBe(false)
  })

  it('casts the vote of the youth apart from the own one', async () => {
    const change = vi.fn(async () => null)
    const youth = { blocked: null, voted: false, optionIds: [] }
    const section = await show([poll('p', 'OPEN', { youth })], {}, change)
    expect(section.findAll('[data-ballot] h4').map(heading => heading.text())).toEqual(['Your vote', 'Vote of the youth'])
    await section.find('[data-youth-ballot] [data-option="no"]').trigger('click')
    expect(change).toHaveBeenCalledWith('/p/vote', 'PUT', { optionIds: ['no'], youth: true })
    // a young representative has no vote of their own
    await section.setProps({ polls: [poll('p', 'OPEN', { youth, own: { blocked: 'NO_VOTE', voted: false, optionIds: [] } })] })
    expect(section.findAll('[data-ballot]')).toHaveLength(1)
  })

  it('never votes for somebody else and shows no drafts', async () => {
    const section = await show([poll('p', 'OPEN'), poll('d', 'DRAFT')], { ownSession: false })
    expect(section.find('[data-not-own]').exists()).toBe(true)
    expect(section.find('[data-ballot]').exists()).toBe(false)
    expect(section.find('[data-poll="d"]').exists()).toBe(false)
  })

  it('shows results with shares of the votes without abstentions', async () => {
    const section = await show([poll('p', 'CLOSED', { result: resultOf(2, 1, 1) }), poll('few', 'CLOSED', { type: 'ANONYMOUS', result: resultOf(2, 0, 0) }), poll('late', 'CLOSED')])
    expect(section.find('[data-poll="p"] [data-result="yes"]').text()).toContain('2 votes · 66.7 %')
    expect(section.find('[data-poll="p"] [data-result="abstain"]').text()).not.toContain('%')
    expect(section.find('[data-poll="p"] [data-turnout]').text()).toContain('4 of 10')
    expect(section.find('[data-poll="p"] [data-few-ballots]').exists()).toBe(false)
    expect(section.find('[data-poll="few"] [data-few-ballots]').exists()).toBe(true)
    expect(section.find('[data-poll="few"] [data-show-names]').exists()).toBe(false)
    expect(section.find('[data-poll="late"] [data-result-pending]').exists()).toBe(true)
    ;(globalThis as any).__names = [{ name: 'Albers, Anna', youth: true, optionIds: ['yes'] }]
    await section.find('[data-poll="p"] [data-show-names]').trigger('click')
    await vi.waitFor(() => expect(section.find('[data-names]').text()).toContain('Albers, Anna (for the youth)'))
  })
})

it('counts down by the clock of the server and reads out only the last seconds', async () => {
  vi.useFakeTimers({ now: new Date('2027-03-05T18:00:00Z'), toFake: ['Date', 'setInterval', 'clearInterval'] })
  // the device is 10 seconds behind
  const countdown = await mountSuspended(Countdown, { props: { closesAt: '2027-03-05T18:01:10Z', offset: 10_000 } })
  expect(countdown.find('[role="timer"]').text()).toBe('1:00')
  expect(countdown.find('[aria-live]').text()).toBe('')
  vi.advanceTimersByTime(30_000)
  await countdown.vm.$nextTick()
  await countdown.vm.$nextTick()
  expect(countdown.find('[aria-live]').text()).toContain('30 seconds left')
  vi.advanceTimersByTime(31_000)
  await countdown.vm.$nextTick()
  await countdown.vm.$nextTick()
  expect(countdown.find('[aria-live]').text()).toContain('time is up')
  expect(countdown.emitted('over')).toHaveLength(1)
})

describe('managing', () => {
  const manage = (polls: any[], status = 'RUNNING', more: object = {}) => {
    const change = vi.fn(async () => null as number | null)
    return mountSuspended(Manager, { props: { event: event('e1', status) as any, polls, offset: 0, change, ...more } }).then(section => ({ section, change }))
  }

  it('saves a draft with own answers', async () => {
    const { section, change } = await manage([poll('p', 'DRAFT', { answerType: 'CUSTOM', maxChoices: 2, durationSeconds: 420, options: custom('A', 'B') })])
    await section.find('[data-edit-poll]').trigger('click')
    expect((await inBody<HTMLInputElement>('[data-poll-minutes] input, input[data-poll-minutes]')).value).toBe('7')
    const answers = document.querySelectorAll<HTMLInputElement>('input[data-poll-answer]')
    const save = await inBody<HTMLButtonElement>('[data-save-poll]')
    answers[1]!.value = 'a '
    answers[1]!.dispatchEvent(new Event('input', { bubbles: true }))
    await inBody('[data-duplicate-answers]')
    expect(save.disabled).toBe(true)
    answers[1]!.value = 'C'
    answers[1]!.dispatchEvent(new Event('input', { bubbles: true }))
    await vi.waitFor(() => expect(save.disabled).toBe(false))
    document.querySelector('#poll-form')!.dispatchEvent(new Event('submit', { cancelable: true }))
    await vi.waitFor(() => expect(change).toHaveBeenCalledWith('/p', 'PUT', { version: 2, question: 'Question p', description: null, motionId: null, type: 'PUBLIC', answerType: 'CUSTOM', answers: ['A', 'C'],
      abstention: true, maxChoices: 2, durationSeconds: 420 }))
  })

  it('opens only while the event runs and after asking', async () => {
    expect((await manage([poll('p', 'DRAFT')], 'PLANNED')).section.find('[data-open-poll]').attributes('disabled')).toBeDefined()
    const { section, change } = await manage([poll('p', 'DRAFT')], 'RUNNING', { quorumMissing: true })
    await section.find('[data-open-poll]').trigger('click')
    await inBody('[data-open-without-quorum]')
    ;(await inBody('[data-confirm-poll]')).click()
    await vi.waitFor(() => expect(change).toHaveBeenCalledWith('/p/open', 'POST', undefined))
  })

  it('extends only polls with a time limit', async () => {
    const { section, change } = await manage([poll('p', 'OPEN', { closesAt: '2099-01-01T00:00:00Z', durationSeconds: 60 }), poll('q', 'OPEN')])
    expect(section.findAll('[data-extend-poll]')).toHaveLength(1)
    await section.find('[data-extend-poll]').trigger('click')
    const items = await vi.waitFor(() => {
      const found = document.querySelectorAll<HTMLElement>('[role="menuitem"]')
      expect(found).toHaveLength(3)
      return found
    })
    expect(items[2]!.textContent).toContain('5 min')
    items[2]!.click()
    await vi.waitFor(() => expect(change).toHaveBeenCalledWith('/p/extend', 'POST', { seconds: 300 }))
  })

  it('moves drafts among themselves', async () => {
    const { section, change } = await manage([poll('o', 'OPEN'), poll('a', 'DRAFT'), poll('b', 'DRAFT')])
    expect(section.find('[data-poll="a"] [data-move="-1"]').attributes('disabled')).toBeDefined()
    await section.find('[data-poll="a"] [data-move="1"]').trigger('click')
    expect(change).toHaveBeenCalledWith('/order', 'PUT', { pollIds: ['b', 'a'] })
  })

  it('shows how many voted but never how, and what is cast by hand', async () => {
    const { section } = await manage([poll('p', 'OPEN', { management: { external: 2, quorumVotes: 3, quorumNeeded: 5 } })])
    expect(section.find('[data-voted-count]').text()).toContain('1 of 4')
    expect(section.find('[data-external-voters]').text()).toContain('2 more people')
    expect(section.find('[data-poll-quorum]').text()).toContain('No quorum')
    expect(section.find('[data-poll-result]').exists()).toBe(false)
  })

  it('needs the votes from the room, and only possible ones', async () => {
    const { section, change } = await manage([poll('p', 'CLOSED', { management: { external: 3 } })])
    expect(section.find('[data-external-missing]').text()).toContain('3 votes')
    await section.find('[data-enter-external]').trigger('click')
    const save = await inBody<HTMLButtonElement>('[data-save-external]')
    await type('input[data-external-option="yes"], [data-external-option="yes"] input', '4')
    await vi.waitFor(() => expect(save.disabled).toBe(true))
    await type('input[data-external-option="yes"], [data-external-option="yes"] input', '2')
    await type('input[data-external-option="abstain"], [data-external-option="abstain"] input', '1')
    await vi.waitFor(() => expect(save.disabled).toBe(false))
    save.click()
    await vi.waitFor(() => expect(change).toHaveBeenCalledWith('/p/external-votes', 'PUT',
      { ballots: 3, counts: [{ optionId: 'yes', votes: 2 }, { optionId: 'no', votes: 0 }, { optionId: 'abstain', votes: 1 }] }))
  })

  it('changes nothing once the event has ended', async () => {
    const { section } = await manage([poll('p', 'CLOSED', { result: resultOf(1, 1, 1), management: { external: 2 } }), poll('d', 'DRAFT')], 'ENDED')
    expect(section.findAll('[data-add-poll], [data-enter-external], [data-open-poll], [data-delete-poll]')).toHaveLength(0)
  })
})
