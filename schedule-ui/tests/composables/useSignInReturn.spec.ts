import { afterEach, beforeEach, describe, expect, it } from 'vitest'

describe('the page to come back to after signing in', () => {
  it('is any page of the application', () => {
    for (const path of ['/plan/mine', '/maintenance/defects?defect=d1&status=all', '/help/login/kiosk#pin', '/operations/checklist/a1/start', '/loginless']) {
      expect(signInReturn({ redirect: path })).toBe(path)
    }
    expect(signInReturn({ redirect: ['/plan/mine', '/plan/list'] })).toBe('/plan/mine')
  })

  it('is never an address elsewhere', () => {
    for (const path of ['https://example.org', '//example.org', '/\\example.org', '\\\\example.org', '/\t/example.org', '/.//example.org', 'javascript:alert(1)', 'plan/mine', '', undefined, null, 5]) {
      expect(signInReturn({ redirect: path }), String(path)).toBeNull()
    }
    expect(signInReturn(undefined)).toBeNull()
  })

  it('is neither a sign in page nor the home page', () => {
    for (const path of ['/', '/?x=1', '/login', '/login?redirect=/plan/mine', '/login/admin', '/login/setup#token=x', '/register']) {
      expect(signInReturn({ redirect: path }), path).toBeNull()
      expect(loginPath(path), path).toBe('/login')
    }
  })

  it('travels with the way in', () => {
    expect(loginPath('/plan/list?x=1')).toEqual({ path: '/login', query: { redirect: '/plan/list?x=1' } })
    expect(signInPath('/login/admin', { redirect: '/plan/list', club: 't1' })).toEqual({ path: '/login/admin', query: { redirect: '/plan/list' } })
    expect(signInPath('/login/admin', { redirect: '//example.org' })).toBe('/login/admin')
  })
})

describe('where a session starts', () => {
  const back = (redirect?: string) => afterSignIn({ redirect })

  beforeEach(async () => {
    await useUserStore().logout()
    useKioskOperation().value = null
  })
  afterEach(async () => {
    await useUserStore().logout()
    useKioskOperation().value = null
  })

  it('members come back or start at home', async () => {
    await useUserStore().login({ username: 'testuser', password: 'password' })
    expect(back('/maintenance/defects?defect=d1')).toBe('/maintenance/defects?defect=d1')
    expect(back()).toBe('/')
    expect(back('//example.org')).toBe('/')
  })

  it('kiosk sessions only come back to the areas of their operation', async () => {
    useKioskOperation().value = 'flight'
    await useUserStore().loginKiosk({ username: 'anna@example.org', pin: '123456' })
    expect(back('/operations/checklist/a1/start?x=1')).toBe('/operations/checklist/a1/start?x=1')
    expect(back('/maintenance/inventory')).toBe('/operations')
    expect(back('/plan/mine')).toBe('/operations')
    expect(back()).toBe('/operations')
  })

  it('super administrators without a club only come back to the platform', async () => {
    await useUserStore().login({ username: 'testplatformonly', password: 'password' })
    expect(back('/platform?tab=log')).toBe('/platform?tab=log')
    expect(back('/plan/mine')).toBe('/')
  })
})
