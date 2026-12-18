import { mockNuxtImport, mountSuspended } from '@nuxt/test-utils/runtime'
import { DOMWrapper, flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import AchievementToaster from '~/components/achievement-toaster.vue'

const mockNavigateTo = vi.hoisted(() => vi.fn())
mockNuxtImport('navigateTo', () => mockNavigateTo)

const unseen = (key: string, en: string, rarity = 'RARE', percent = 12.5) => ({
  position: 0, key, category: 'GENERAL', unlocked: true, unlockedAt: '2026-12-01T10:00:00Z', icon: 'i-lucide-plane',
  name: en, description: `Did ${en}`, percent, rarity, points: 50
})
const seenCalls = () => ((globalThis as any).__apiCalls as { url: string, options: any }[])
  .filter(call => call.url.endsWith('/seen')).map(call => call.url)

beforeEach(async () => {
  mockNavigateTo.mockClear()
  ;(globalThis as any).__apiCalls = []
  ;(globalThis as any).__unseenAchievements = []
  await useUserStore().login({ username: 'testuser', password: 'password' })
})

afterEach(() => {
  ;(globalThis as any).__unseenAchievements = []
})

// the toaster renders into body (above open modals)
const page = () => new DOMWrapper(document.body)
const toaster = () => page().find('[data-achievement-toaster]')

const mountToaster = async (displayMs = 60_000) => {
  const wrapper = await mountSuspended(AchievementToaster, { props: { displayMs } })
  await flushPromises()
  return wrapper
}

it ('Shows a new trophy big with rarity and marks it seen', async () => {
  ;(globalThis as any).__unseenAchievements = [unseen('FIRST_FLIGHT', 'First flight')]
  const wrapper = await mountToaster()

  const toast = page().find('[data-achievement-toast="FIRST_FLIGHT"]')
  expect(toast.exists()).toBe(true)
  expect(toast.attributes('role')).toBe('status')
  expect(toast.text()).toContain('Trophy unlocked!')
  expect(toast.find('[data-achievement-toast-name]').text()).toBe('First flight')
  expect(toast.text()).toContain('Did First flight')
  expect(toast.text()).toContain('Rare')
  expect(toast.text()).toContain('12.5 % of the members')
  expect(seenCalls()).toEqual(['/achievements/FIRST_FLIGHT/seen'])
  wrapper.unmount()
})

it ('Shows nothing without new trophies', async () => {
  const wrapper = await mountToaster()
  expect(page().find('[data-achievement-toast]').exists()).toBe(false)
  expect(seenCalls()).toEqual([])
  wrapper.unmount()
})

it ('Shows several trophies one after the other', async () => {
  ;(globalThis as any).__unseenAchievements = [unseen('FIRST', 'First'), unseen('SECOND', 'Second', 'ULTRA_RARE', 1)]
  const wrapper = await mountToaster()

  expect(page().find('[data-achievement-toast="FIRST"]').exists()).toBe(true)
  expect(toaster().text()).toContain('1 more trophy waiting')
  // the next one is marked seen only once it is shown
  expect(seenCalls()).toEqual(['/achievements/FIRST/seen'])

  await page().find('[data-achievement-toast-close]').trigger('click')
  await vi.waitFor(() => expect(page().find('[data-achievement-toast="SECOND"]').exists()).toBe(true))
  expect(toaster().text()).toContain('Ultra rare')
  expect(seenCalls()).toEqual(['/achievements/FIRST/seen', '/achievements/SECOND/seen'])

  await page().find('[data-achievement-toast-close]').trigger('click')
  await vi.waitFor(() => expect(page().find('[data-achievement-toast]').exists()).toBe(false))
  wrapper.unmount()
})

it ('Hides itself after a while', async () => {
  ;(globalThis as any).__unseenAchievements = [unseen('FIRST', 'First')]
  const wrapper = await mountToaster(30)
  expect(page().find('[data-achievement-toast="FIRST"]').exists()).toBe(true)
  await vi.waitFor(() => expect(page().find('[data-achievement-toast]').exists()).toBe(false))
  wrapper.unmount()
})

it ('Opens the trophy overview and counts the waiting ones as seen', async () => {
  ;(globalThis as any).__unseenAchievements = [unseen('FIRST', 'First'), unseen('SECOND', 'Second')]
  const wrapper = await mountToaster()

  await page().find('[data-achievement-toast-open]').trigger('click')
  await flushPromises()

  expect(mockNavigateTo).toHaveBeenCalledWith('/achievements')
  expect(seenCalls()).toEqual(['/achievements/FIRST/seen', '/achievements/SECOND/seen'])
  await vi.waitFor(() => expect(page().find('[data-achievement-toast]').exists()).toBe(false))
  wrapper.unmount()
})

it ('Looks again right after an action that changed something', async () => {
  const wrapper = await mountToaster()
  expect(page().find('[data-achievement-toast]').exists()).toBe(false)

  ;(globalThis as any).__unseenAchievements = [unseen('DEFECT_HUNTER', 'Defect hunter')]
  useAchievementCheck().value++

  await vi.waitFor(() => expect(page().find('[data-achievement-toast="DEFECT_HUNTER"]').exists()).toBe(true))
  wrapper.unmount()
})

it ('Does not show the same trophy twice', async () => {
  ;(globalThis as any).__unseenAchievements = [unseen('FIRST', 'First')]
  const wrapper = await mountToaster()
  const component = wrapper.vm as unknown as { check: () => Promise<void> }

  // still unseen in the backend when asked again (e.g. the PUT is still on its way)
  ;(globalThis as any).__unseenAchievements = [unseen('FIRST', 'First')]
  await component.check()
  await page().find('[data-achievement-toast-close]').trigger('click')
  await flushPromises()

  expect(page().find('[data-achievement-toast]').exists()).toBe(false)
  expect(seenCalls()).toEqual(['/achievements/FIRST/seen'])
  wrapper.unmount()
})

it ('Stays quiet without a signed in user', async () => {
  await useUserStore().logout()
  ;(globalThis as any).__unseenAchievements = [unseen('FIRST', 'First')]
  const wrapper = await mountToaster()

  expect(page().find('[data-achievement-toast]').exists()).toBe(false)
  wrapper.unmount()
})

it ('Plays a fanfare with every trophy it shows', async () => {
  const played: string[] = []
  class RecordingAudioContext {
    state = 'running'
    currentTime = 0
    destination = {}
    resume = () => Promise.resolve()
    createGain = () => ({ gain: { value: 0, setValueAtTime() {}, exponentialRampToValueAtTime() {} }, connect() {} })
    createOscillator = () => ({ type: '', frequency: { value: 0 }, connect() {}, start: () => played.push('note'), stop() {} })
  }
  resetAchievementSound()
  ;(window as any).AudioContext = RecordingAudioContext
  try {
    ;(globalThis as any).__unseenAchievements = [unseen('FIRST', 'First', 'COMMON'), unseen('SECOND', 'Second', 'ULTRA_RARE')]
    const wrapper = await mountToaster()
    // the common fanfare has two notes
    expect(played).toHaveLength(2)

    await page().find('[data-achievement-toast-close]').trigger('click')
    await vi.waitFor(() => expect(page().find('[data-achievement-toast="SECOND"]').exists()).toBe(true))
    // the next one plays its own, longer fanfare
    expect(played).toHaveLength(2 + 8)
    wrapper.unmount()
  } finally {
    resetAchievementSound()
    delete (window as any).AudioContext
  }
})

it ('Renders directly into body, above open modals, and keeps pointer presses to itself', async () => {
  ;(globalThis as any).__unseenAchievements = [unseen('FIRST', 'First')]
  const wrapper = await mountToaster()

  // a child of body like the portals of modals, not inside the isolated app root
  const container = document.body.querySelector(':scope > [data-achievement-toaster]')
  expect(container).not.toBeNull()
  expect(container!.className).toContain('z-[2147483647]')

  // a modal closes on pointer presses outside of it (listening on the document): the toast must not trigger that
  const outside = vi.fn()
  document.addEventListener('pointerdown', outside)
  document.body.querySelector('[data-achievement-toast-close]')!.dispatchEvent(new Event('pointerdown', { bubbles: true }))
  document.removeEventListener('pointerdown', outside)
  expect(outside).not.toHaveBeenCalled()
  wrapper.unmount()
})

it ('Waits with the toast until the tab is visible again', async () => {
  const hidden = vi.spyOn(document, 'hidden', 'get').mockReturnValue(true)
  ;(globalThis as any).__unseenAchievements = [unseen('FIRST_FLIGHT', 'First flight')]
  const wrapper = await mountToaster()
  expect(page().find('[data-achievement-toast]').exists()).toBe(false)
  expect(seenCalls()).toEqual([])

  hidden.mockRestore()
  document.dispatchEvent(new Event('visibilitychange'))
  await flushPromises()
  expect(page().find('[data-achievement-toast="FIRST_FLIGHT"]').exists()).toBe(true)
  wrapper.unmount()
})
