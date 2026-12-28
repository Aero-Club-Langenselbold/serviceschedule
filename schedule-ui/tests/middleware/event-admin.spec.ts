import { mockNuxtImport } from '@nuxt/test-utils/runtime'
import { afterEach, describe, expect, it, vi } from 'vitest'
import middleware from '~/middleware/event-admin'
import { activity, forgetEvents, organized, useEventsOf } from '../support-events'
import { forgetModules, useOnly } from '../support-modules'

const mockNavigateTo = vi.hoisted(() => vi.fn())
mockNuxtImport('navigateTo', () => mockNavigateTo)

const open = async (username: string, params = {}) => {
  await useUserStore().login({ username, password: 'x' })
  mockNavigateTo.mockClear()
  await middleware({ params } as any, {} as any)
  return mockNavigateTo.mock.calls[0]?.[0]
}

describe('event-admin middleware', () => {
  afterEach(() => { forgetModules(); forgetEvents() })

  it('lets event administrators and administrators through, nobody else', async () => {
    for (const username of ['testeventadmin', 'testadmin']) expect(await open(username), username).toBeUndefined()
    for (const username of ['testuser', 'testmemberadmin', 'testoperationsadmin']) expect(await open(username), username).toBe('/permission-denied')
  })

  it('lets the organizers of an activity through to it, not to the administration of all', async () => {
    useEventsOf(organized('mine'), activity('other'))
    expect(await open('testuser', { id: 'mine' })).toBeUndefined()
    for (const params of [{ id: 'other' }, { id: 'unknown' }, {}]) expect(await open('testuser', params)).toBe('/permission-denied')
  })

  it('lets nobody through without the module', async () => {
    useOnly('SCHEDULE')
    expect(await open('testadmin')).toBe('/permission-denied')
  })
})
