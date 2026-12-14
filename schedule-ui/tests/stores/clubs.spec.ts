import { afterEach, beforeEach, describe, expect, it } from 'vitest'

const calls = () => (globalThis as any).__apiCalls as { url: string, options: any }[]
const tokenOf = (claims: object) => `h.${btoa(JSON.stringify(claims)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')}.s`

beforeEach(async () => {
  ;(globalThis as any).__apiCalls = []
  localStorage.removeItem('club')
  await useUserStore().logout()
})

afterEach(() => {
  delete (globalThis as any).__clubs
  delete (globalThis as any).__ownClubs
  delete (globalThis as any).__modules
})

describe('club of a session', () => {
  it('is read from the token, none for unreadable ones', () => {
    expect(clubOfToken(tokenOf({ tenant: 't1', name: '~~??>>' }))).toBe('t1')
    expect(clubOfToken(tokenOf({ sub: 'x' }))).toBeNull()
    expect(clubOfToken('testtoken')).toBeNull()
    expect(clubOfToken(null)).toBeNull()
  })

  it('is asked for its login options by default', async () => {
    useUserStore().session = { token: tokenOf({ tenant: 't2' }), type: 'Bearer' }
    await useLoginOptionsStore().fetchLoginOptions()
    expect(calls().at(-1)!.options.query).toEqual({ tenant: 't2' })
  })
})

describe('clubs store', () => {
  it('knows whether several clubs share the installation', async () => {
    const store = useClubsStore()
    await store.fetchClubs()
    expect(store.several).toBe(false)
    ;(globalThis as any).__clubs = [{ id: 't1', name: 'A' }, { id: 't2', name: 'B' }]
    await store.fetchClubs()
    expect(store.several).toBe(true)
  })

  it('asks for the own clubs in regular sessions only', async () => {
    const store = useClubsStore()
    await store.fetchOwn()
    expect(store.own).toEqual([])
    await useUserStore().loginKiosk({ username: 'anna@example.org', pin: '123456' })
    await store.fetchOwn()
    expect(calls().some(call => call.url === '/auth/tenants')).toBe(false)

    await useUserStore().login({ username: 'testuser', password: 'secret' })
    await store.fetchOwn()
    expect(store.current?.id).toBe('t1')
  })
})

it('offers the kiosk operations of the modules of the club', () => {
  expect(availableKioskOperations(null)).toHaveLength(3)
  expect(availableKioskOperations(['CHECKLISTS', 'MAINTENANCE']).map(item => item.value)).toEqual(['flight', 'workshop'])
})
