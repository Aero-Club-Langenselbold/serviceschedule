import { mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, describe, expect, it, vi } from 'vitest'
import Motions from '~/components/event/motions.vue'
import MotionManager from '~/components/event/motion-manager.vue'
import Polls from '~/components/event/polls.vue'
import PollManager from '~/components/event/poll-manager.vue'
import { event, forgetEvents, motion, poll } from '../support-events'

afterEach(() => {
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
const submit = () => document.querySelector('#motion-form')!.dispatchEvent(new Event('submit', { cancelable: true }))

const winch = motion('m1', { title: 'Neue Winde', description: 'Die alte ist durch.', url: 'https://verein.de/antrag', file: { name: 'antrag.pdf', contentType: 'application/pdf', size: 1200 },
  movers: [{ participantId: 'p1', name: 'Ute, Eva' }, { participantId: null, name: 'Vorstand' }] })

describe('for participants', () => {
  it('shows the motions numbered, with movers, link and file', async () => {
    const section = await mountSuspended(Motions, { props: { eventId: 'e1', motions: [winch, motion('m2')] } })
    expect(section.findAll('[data-motion-title]').map(title => title.text())).toEqual(['Motion 1: Neue Winde', 'Motion 2: Motion m2'])
    expect(section.find('[data-motion-movers]').text()).toBe('Brought in by Ute, Eva; Vorstand')
    expect(section.find('[data-motion-link]').attributes('href')).toBe('https://verein.de/antrag')
    expect(section.find('[data-motion-link]').attributes('target')).toBe('_blank')
    expect(section.find('[data-motion-download]').text()).toContain('antrag.pdf')
  })

  it('shows nothing without motions', async () => {
    const section = await mountSuspended(Motions, { props: { eventId: 'e1', motions: [] } })
    expect(section.find('[data-event-motions]').exists()).toBe(false)
  })

  it('names the motion a poll decides on', async () => {
    const section = await mountSuspended(Polls, { props: { eventId: 'e1', polls: [poll('p', 'OPEN', { motionId: 'm1' })], motions: [winch], offset: 0, change: vi.fn(), participant: true, ownSession: true } })
    expect(section.find('[data-poll-motion]').text()).toBe('Motion 1: Neue Winde')
  })
})

describe('managing', () => {
  const manage = (motions: any[], status = 'PLANNED') => {
    const changeMotion = vi.fn(async () => null as number | null)
    const createMotion = vi.fn(async () => ({ id: 'm9', refused: null as number | null }))
    const uploadMotionFile = vi.fn(async () => null as number | null)
    return mountSuspended(MotionManager, { props: { event: event('e1', status) as any, motions, changeMotion, createMotion, uploadMotionFile } })
      .then(section => ({ section, changeMotion, createMotion, uploadMotionFile }))
  }

  it('adds a motion with a member, a name and a file', async () => {
    const { section, createMotion, uploadMotionFile } = await manage([])
    expect(section.find('[data-no-motions]').exists()).toBe(true)
    await section.find('[data-add-motion]').trigger('click')
    await type('[data-motion-title-field]', ' Neue Winde ')
    await type('[data-motion-url]', 'kein link')
    await vi.waitFor(() => expect(document.querySelector<HTMLButtonElement>('[data-save-motion]')!.disabled).toBe(true))
    await type('[data-motion-url]', 'https://verein.de/antrag')
    await type('[data-mover-name]', 'Vorstand')
    ;(await inBody('[data-add-mover-name]')).click()
    await vi.waitFor(() => expect(document.querySelectorAll('[data-mover]')).toHaveLength(1))
    const input = await inBody<HTMLInputElement>('[data-motion-file-input]')
    const file = new File(['%PDF'], 'antrag.pdf', { type: 'application/pdf' })
    Object.defineProperty(input, 'files', { value: [file] })
    input.dispatchEvent(new Event('change'))
    await inBody('[data-motion-new-file]')
    submit()
    await vi.waitFor(() => expect(uploadMotionFile).toHaveBeenCalledWith('m9', file))
    expect(createMotion).toHaveBeenCalledWith({ version: null, title: 'Neue Winde', description: null, url: 'https://verein.de/antrag', movers: [{ participantId: null, name: 'Vorstand' }] })
  })

  it('refuses files of another kind', async () => {
    const { section } = await manage([])
    await section.find('[data-add-motion]').trigger('click')
    const input = await inBody<HTMLInputElement>('[data-motion-file-input]')
    Object.defineProperty(input, 'files', { value: [new File(['x'], 'run.exe', { type: 'application/x-msdownload' })] })
    input.dispatchEvent(new Event('change'))
    await vi.waitFor(() => expect(document.body.textContent).toContain('This kind of file cannot be uploaded.'))
    expect(document.querySelector('[data-motion-new-file]')).toBeNull()
  })

  it('changes a motion with its version and removes its file', async () => {
    const { section, changeMotion } = await manage([winch])
    await section.find('[data-edit-motion]').trigger('click')
    expect((await inBody<HTMLInputElement>('[data-motion-title-field]')).value).toBe('Neue Winde')
    ;(await inBody('[data-remove-motion-file]')).click()
    await vi.waitFor(() => expect(document.querySelector('[data-motion-current-file]')).toBeNull())
    submit()
    await vi.waitFor(() => expect(changeMotion).toHaveBeenCalledWith('/m1/file', 'DELETE'))
    expect(changeMotion).toHaveBeenCalledWith('/m1', 'PUT', { version: 1, title: 'Neue Winde', description: 'Die alte ist durch.', url: 'https://verein.de/antrag',
      movers: [{ participantId: 'p1', name: null }, { participantId: null, name: 'Vorstand' }] })
  })

  it('deletes after asking, but not a motion that was voted on', async () => {
    const { section, changeMotion } = await manage([winch, motion('m2', { locked: true })])
    expect(section.find('[data-motion="m2"] [data-motion-locked]').exists()).toBe(true)
    expect(section.find('[data-motion="m2"] [data-delete-motion]').exists()).toBe(false)
    await section.find('[data-motion="m1"] [data-delete-motion]').trigger('click')
    ;(await inBody('[data-confirm-delete-motion]')).click()
    await vi.waitFor(() => expect(changeMotion).toHaveBeenCalledWith('/m1', 'DELETE'))
  })

  it('changes nothing once the event has ended', async () => {
    const { section } = await manage([winch], 'ENDED')
    expect(section.find('[data-add-motion]').exists()).toBe(false)
    expect(section.find('[data-edit-motion]').exists()).toBe(false)
  })

  it('links a poll to a motion and proposes its question', async () => {
    const change = vi.fn(async () => null as number | null)
    const section = await mountSuspended(PollManager, { props: { event: event('e1', 'RUNNING') as any, polls: [], motions: [winch], offset: 0, change } })
    await section.find('[data-add-poll]').trigger('click')
    await inBody('[data-poll-motion-select]')
    // the select of Nuxt UI is a popup: choose through the component
    const form = section.findComponent({ name: 'EventPollForm' }) as any
    form.vm.$.setupState.motionChosen('m1')
    form.vm.$.setupState.form.motionId = 'm1'
    await vi.waitFor(() => expect(document.querySelector<HTMLInputElement>('[data-poll-question], [data-poll-question] input, textarea[data-poll-question]')).not.toBeNull())
    document.querySelector('#poll-form')!.dispatchEvent(new Event('submit', { cancelable: true }))
    await vi.waitFor(() => expect(change).toHaveBeenCalledWith('', 'POST', expect.objectContaining({ motionId: 'm1', question: 'Approval of the motion “Neue Winde”' })))
  })
})
