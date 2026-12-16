import { mockNuxtImport } from '@nuxt/test-utils/runtime'
import { afterEach, describe, expect, it, vi } from 'vitest'
import middleware from '~/middleware/event-admin'
import { forgetModules, useOnly } from '../support-modules'

const mockNavigateTo = vi.hoisted(() => vi.fn())
mockNuxtImport('navigateTo', () => mockNavigateTo)

const open = async (username: string) => {
  await useUserStore().login({ username, password: 'x' })
  mockNavigateTo.mockClear()
  await middleware({} as any, {} as any)
  return mockNavigateTo.mock.calls[0]?.[0]
}

describe('event-admin middleware', () => {
  afterEach(forgetModules)

  it('lets event administrators and administrators through, nobody else', async () => {
    for (const username of ['testeventadmin', 'testadmin']) expect(await open(username), username).toBeUndefined()
    for (const username of ['testuser', 'testmemberadmin', 'testoperationsadmin']) expect(await open(username), username).toBe('/permission-denied')
  })

  it('lets nobody through without the module', async () => {
    useOnly('SCHEDULE')
    expect(await open('testadmin')).toBe('/permission-denied')
  })
})
