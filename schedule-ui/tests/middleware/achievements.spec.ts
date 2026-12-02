import { mockNuxtImport } from '@nuxt/test-utils/runtime'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mockNavigateTo = vi.hoisted(() => vi.fn())
mockNuxtImport('navigateTo', () => mockNavigateTo)

describe('achievements middleware', () => {
  beforeEach(() => mockNavigateTo.mockClear())

  it('lets members through while the feature is switched on', async () => {
    useFeatureStore().features = [{ id: ACHIEVEMENTS_FEATURE, description: '', active: true }]
    const { default: middleware } = await import('~/middleware/achievements')
    await middleware({} as any, {} as any)
    expect(mockNavigateTo).not.toHaveBeenCalled()
  })

  it('fetches the flags first when the page is opened directly', async () => {
    useFeatureStore().features = []
    ;(globalThis as any).__featureFlags = [{ id: ACHIEVEMENTS_FEATURE, description: '', active: true }]
    try {
      const { default: middleware } = await import('~/middleware/achievements')
      await middleware({} as any, {} as any)
      expect(mockNavigateTo).not.toHaveBeenCalled()
      expect(useFeatureStore().isActive(ACHIEVEMENTS_FEATURE)).toBe(true)
    } finally {
      ;(globalThis as any).__featureFlags = undefined
    }
  })

  it('sends everybody home while the feature is switched off', async () => {
    useFeatureStore().features = []
    const { default: middleware } = await import('~/middleware/achievements')
    await middleware({} as any, {} as any)
    expect(mockNavigateTo).toHaveBeenCalledWith('/')
  })
})
