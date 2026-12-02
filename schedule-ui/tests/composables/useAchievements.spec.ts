import { describe, expect, it } from 'vitest'

describe('useAchievements', () => {
  it('is enabled for signed in users while the feature is switched on', async () => {
    const featureStore = useFeatureStore()
    const userStore = useUserStore()
    await userStore.logout()
    featureStore.features = [{ id: ACHIEVEMENTS_FEATURE, description: '', active: true }]
    const { achievementsEnabled } = useAchievements()
    expect(achievementsEnabled.value).toBe(false)

    await userStore.login({ username: 'testuser', password: 'password' })
    expect(achievementsEnabled.value).toBe(true)

    featureStore.features = [{ id: 'otherFeature', description: '', active: true }]
    expect(achievementsEnabled.value).toBe(false)
  })

  it('picks the text in the language of the UI', () => {
    const { text } = useAchievements()
    // the tests run in English
    expect(text({ de: 'Erstflug', en: 'First flight' })).toBe('First flight')
    expect(text(null)).toBe('')
  })

  it('names and colors the rarities from common to ultra rare', () => {
    const { rarityLabel, rarityColor, rarityMedal, rarityStripe } = useAchievements()
    expect(RARITIES.map(rarityLabel)).toEqual(['Common', 'Uncommon', 'Rare', 'Ultra rare'])
    expect(RARITIES.map(rarityColor)).toEqual(['neutral', 'success', 'info', 'warning'])
    RARITIES.forEach((rarity) => {
      expect(rarityMedal(rarity)).toBeTruthy()
      expect(rarityStripe(rarity)).toBeTruthy()
    })
  })

  it('formats shares and dates', () => {
    const { formatPercent, formatDate } = useAchievements()
    expect(formatPercent(12.5)).toBe('12.5')
    expect(formatPercent(80)).toBe('80')
    expect(formatDate('2026-11-20T10:00:00Z')).toBe('Nov 20, 2026')
    expect(formatDate(null)).toBe('')
  })

  it('counts the write requests in a shared state', () => {
    const check = useAchievementCheck()
    const before = check.value
    useAchievementCheck().value++
    expect(check.value).toBe(before + 1)
  })
})
