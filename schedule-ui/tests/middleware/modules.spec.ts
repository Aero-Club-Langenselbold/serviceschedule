import { mockNuxtImport } from '@nuxt/test-utils/runtime'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import middleware from '~/middleware/modules.global'
import { forgetModules, useOnly } from '../support-modules'

const mockNavigateTo = vi.hoisted(() => vi.fn())
mockNuxtImport('navigateTo', () => mockNavigateTo)

const open = async (...modules: string[]) => {
  mockNavigateTo.mockClear()
  await middleware({ meta: { modules }, path: '/x' } as any, {} as any)
  return mockNavigateTo.mock.calls[0]?.[0]
}

describe('modules middleware', () => {
  beforeEach(async () => {
    (globalThis as any).__modules = ['WINCH']
    await useUserStore().login({ username: 'testuser', password: 'x' })
    useOnly('WINCH')
  })
  afterEach(() => {
    delete (globalThis as any).__modules
    forgetModules()
  })

  it('opens a page when one of its modules is used, and pages of no module', async () => {
    expect(await open('SCHEDULE', 'WINCH')).toBeUndefined()
    expect(await open()).toBeUndefined()
  })

  it('keeps the pages of other modules closed', async () => {
    expect(await open('SCHEDULE')).toBe('/permission-denied')
    await useUserStore().loginKiosk({ username: 'testuser', pin: '123456' })
    useOnly('WINCH')
    expect(await open('SCHEDULE')).toBe('/kiosk')
  })

  it('asks anew before a page is refused, the remembered modules may be outdated', async () => {
    (globalThis as any).__modules = ['WINCH', 'SCHEDULE']
    expect(await open('SCHEDULE')).toBeUndefined()
    expect(useClubsStore().modules).toEqual(['WINCH', 'SCHEDULE'])
  })

  it('leaves the decision to the backend while the modules are unknown', async () => {
    delete (globalThis as any).__modules
    forgetModules()
    expect(await open('SCHEDULE')).toBeUndefined()
  })
})
