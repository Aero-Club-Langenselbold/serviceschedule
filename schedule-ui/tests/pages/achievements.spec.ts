import { mockNuxtImport, mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import AchievementsPage from '~/pages/achievements.vue'

const mockNavigateTo = vi.hoisted(() => vi.fn())
mockNuxtImport('navigateTo', () => mockNavigateTo)

describe('Trophies page', () => {
  const mountPage = async (route = '/achievements') => {
    const wrapper = await mountSuspended(AchievementsPage, { route })
    await flushPromises()
    return wrapper
  }

  beforeEach(async () => {
    await useUserStore().login({ username: 'testuser', password: 'password' })
  })

  afterEach(() => {
    ;(globalThis as any).__achievementsEmpty = false
    ;(globalThis as any).__achievementsFailing = false
  })

  it('sums up unlocked trophies, points and the own place', async () => {
    const wrapper = await mountPage()
    expect(wrapper.find('[data-summary-unlocked]').text()).toBe('2 of 4')
    expect(wrapper.find('[data-summary-points]').text()).toBe('60')
    expect(wrapper.find('[data-summary-rank]').text()).toBe('Place 2 of 4')
  })

  it('loads the texts again when the language changes', async () => {
    ;(globalThis as any).__apiCalls = []
    await mountPage()
    const overviewCalls = () => ((globalThis as any).__apiCalls as { url: string }[]).filter(call => call.url === '/achievements').length
    const before = overviewCalls()
    expect(before).toBeGreaterThan(0)

    const i18n = useNuxtApp().$i18n as any
    try {
      await i18n.setLocale('de')
      await flushPromises()
      // pages mounted by earlier tests of this file reload too, so only "more than before" is certain
      expect(overviewCalls()).toBeGreaterThan(before)
    } finally {
      await i18n.setLocale('en')
    }
  })

  it('groups the trophies by area in a fixed order', async () => {
    const wrapper = await mountPage()
    const groups = wrapper.findAll('[data-achievement-group]')
    expect(groups.map(group => group.attributes('data-achievement-group'))).toEqual(['GENERAL', 'MAINTENANCE', 'OPERATIONS'])
    expect(groups[0]!.text()).toContain('General')
    expect(groups[0]!.text()).toContain('1 / 2')
    expect(groups[1]!.text()).toContain('Maintenance')
    expect(groups[2]!.text()).toContain('0 / 1')
  })

  it('shows unlocked trophies with what was done', async () => {
    const wrapper = await mountPage()
    const trophy = wrapper.find('[data-achievement="DEFECT_HUNTER"]')
    expect(trophy.text()).toContain('Defect hunter')
    expect(trophy.text()).toContain('Reported ten defects')
    expect(trophy.text()).toContain('Unlocked on Nov 25, 2026')
    expect(trophy.find('[data-rarity]').text()).toBe('Rare')
    expect(trophy.find('[data-percent]').text()).toBe('12.5 % of the members')
    expect(trophy.text()).toContain('50 points')
  })

  it('hides what to do for locked trophies but shows how rare they are', async () => {
    const wrapper = await mountPage()
    const locked = wrapper.findAll('[data-achievement="locked"]')
    expect(locked).toHaveLength(2)
    expect(locked[0]!.text()).toContain('Hidden trophy')
    expect(locked[0]!.text()).toContain('Complete a secret task to unlock it.')
    expect(locked[0]!.find('[data-rarity]').text()).toBe('Ultra rare')
    expect(locked[0]!.find('[data-percent]').text()).toBe('2.5 % of the members')
    expect(locked[1]!.find('[data-rarity]').text()).toBe('Uncommon')
    expect(locked[0]!.text()).not.toContain('Unlocked on')
  })

  it('explains the rarity levels', async () => {
    const wrapper = await mountPage()
    const legend = wrapper.find('[data-rarity-legend]')
    expect(legend.text()).toContain('How many of the 40 members hold a trophy.')
    expect(legend.text()).toContain('Commonmore than 50 %')
    expect(legend.text()).toContain('Ultra rareless than 5 %')
  })

  it('lists the anonymised leaderboard with the own line marked', async () => {
    const wrapper = await mountPage('/achievements?tab=leaderboard')
    const leaderboard = wrapper.find('[data-leaderboard]')
    expect(leaderboard.exists()).toBe(true)
    expect(wrapper.find('[data-achievement-list]').exists()).toBe(false)

    const rows = leaderboard.findAll('[data-leaderboard-row]')
    expect(rows.map(row => row.attributes('data-leaderboard-row'))).toEqual(['1', '2', '2', '4'])
    const own = leaderboard.findAll('[data-leaderboard-me]')
    expect(own).toHaveLength(1)
    expect(own[0]!.attributes('aria-current')).toBe('true')
    expect(own[0]!.text()).toContain('You')
    expect(own[0]!.text()).toContain('60 points')
    expect(rows[0]!.text()).toContain('Member')
    expect(rows[3]!.text()).toContain('no points')
    expect(leaderboard.text()).toContain('Leaderboard of members based on their trophy points.')
    // anonymised: every other line only says "Member"
    rows.filter(row => row.attributes('data-leaderboard-me') === undefined)
      .forEach(row => expect(row.text()).toMatch(/^\d+\.\s*Member\d/))
  })

  it('switches to the leaderboard from the summary', async () => {
    const wrapper = await mountPage()
    const button = wrapper.findAll('button').find(candidate => candidate.text() === 'Show leaderboard')!
    await button.trigger('click')
    await flushPromises()
    expect(wrapper.find('[data-leaderboard]').exists()).toBe(true)
  })

  it('says so while there are no trophies', async () => {
    ;(globalThis as any).__achievementsEmpty = true
    const wrapper = await mountPage()
    expect(wrapper.find('[data-achievements-empty]').text()).toBe('There are no trophies yet.')
    expect(wrapper.find('[data-rarity-legend]').exists()).toBe(false)
  })

  it('shows an error when the trophies cannot be loaded', async () => {
    ;(globalThis as any).__achievementsFailing = true
    const wrapper = await mountPage()
    expect(wrapper.text()).toContain('The trophies could not be loaded.')
  })
})
