import { mockNuxtImport } from '@nuxt/test-utils/runtime'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mockNavigateTo = vi.hoisted(() => vi.fn())
mockNuxtImport('navigateTo', () => mockNavigateTo)

describe('super-admin middleware', () => {
  beforeEach(async () => {
    mockNavigateTo.mockClear()
    await useUserStore().logout()
  })

  it.each([['testadmin', false], ['testuser', false], ['testsuperadmin', true], ['testplatformonly', true]])('lets %s through: %s', async (username, allowed) => {
    await useUserStore().login({ username, password: 'x' })
    const { default: middleware } = await import('~/middleware/super-admin')
    await middleware({} as any, {} as any)
    expect(mockNavigateTo.mock.calls).toEqual(allowed ? [] : [['/permission-denied']])
  })
})
