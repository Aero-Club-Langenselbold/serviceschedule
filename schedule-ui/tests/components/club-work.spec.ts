import { mockNuxtImport, mountSuspended as mountPage } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import Platform from '~/pages/platform.vue'
import Profile from '~/pages/profile.vue'
import Banner from '~/components/club-work-banner.vue'
import ClubLog from '~/components/settings/club-log.vue'
import NavMenu from '~/components/nav-menu.vue'
import { forgetModules, useOnly } from '../support-modules'

// every test takes its dialogs down again
const mounted: { unmount: () => void }[] = []
const mountSuspended = (async (...args: Parameters<typeof mountPage>) => {
  const wrapper = await mountPage(...args)
  mounted.push(wrapper)
  return wrapper
}) as typeof mountPage

const reload = vi.hoisted(() => vi.fn())
mockNuxtImport('reloadNuxtApp', () => reload)

const club = { id: 't2', slug: 'beta', name: 'Beta Club', shortName: 'B', status: 'ACTIVE', administered: true, modules: ['SCHEDULE', 'WINCH'] }
const clubs = { clubs: [club, { ...club, id: 't3', name: 'Gamma Club', status: 'DISABLED' }], creation: 'ALLOWED' }
const asClub = { id: 's1', username: 'testsuperadmin', roles: ['ROLE_USER', 'ROLE_ADMIN'], permissions: [], asClub: true, token: 'clubtoken', type: 'Bearer' }
const answers = (value: Record<string, unknown>) => { (globalThis as any).__platform = { ...(globalThis as any).__platform, ...value } }
const calls = (url: string) => ((globalThis as any).__apiCalls as { url: string, options: any }[]).filter(call => call.url === url)
const inBody = <T extends HTMLElement>(selector: string) => document.body.querySelector<T>(selector)

const mountPlatform = async () => {
  await useUserStore().login({ username: 'testsuperadmin', password: 'x' })
  const page = await mountSuspended(Platform, { route: '/platform', global: { stubs: { ConfirmationDialog: true } } })
  await flushPromises()
  return page
}

beforeEach(() => {
  (globalThis as any).__apiCalls = []
  ;(globalThis as any).__platform = { 'GET /platform/tenants': clubs }
  reload.mockClear()
})
afterEach(async () => {
  delete (globalThis as any).__platform
  delete (globalThis as any).__clubLog
  mounted.splice(0).forEach(wrapper => wrapper.unmount())
  await flushPromises()
  await useUserStore().logout()
  forgetModules()
})

describe('working as a club', () => {
  it('starts after a hint about the log, only for active clubs', async () => {
    const page = await mountPlatform()
    expect(page.find('[data-work-as-club="t3"]').exists()).toBe(false)
    await page.find('[data-work-as-club="t2"]').trigger('click')
    await vi.waitFor(() => expect(document.body.textContent).toContain('Every access is logged'))

    inBody('[data-work-as-club-confirm]')!.click()
    await vi.waitFor(() => expect(calls('/platform/tenants/t2/impersonate')).toHaveLength(1))
    expect(reload).not.toHaveBeenCalled()

    answers({ 'POST /platform/tenants/t2/impersonate': asClub })
    await flushPromises()
    inBody('[data-work-as-club-confirm]')!.click()
    await vi.waitFor(() => expect(reload).toHaveBeenCalledWith({ path: '/', force: true }))
    expect(useUserStore().isAsClub).toBe(true)
    expect(useUserStore().isSuperAdmin).toBe(false)
  })

  it('is always in sight and leads back to the platform', async () => {
    answers({ 'POST /platform/tenants/t2/impersonate': asClub, 'POST /platform/impersonation/stop': { ...asClub, roles: ['ROLE_SUPER_ADMIN'], asClub: false } })
    await useUserStore().login({ username: 'testsuperadmin', password: 'x' })
    const banner = await mountSuspended(Banner)
    expect(banner.find('[data-club-work]').exists()).toBe(false)
    await useUserStore().enterClub('t2')
    useOnly('SCHEDULE')
    await flushPromises()
    expect(banner.text()).toContain('You are working as "Testclub"')
    await banner.find('[data-leave-club]').trigger('click')
    await vi.waitFor(() => expect(reload).toHaveBeenCalledWith({ path: '/platform', force: true }))
    expect(useUserStore().isPlatformOnly).toBe(true)
  })

  it('has nothing personal', async () => {
    answers({ 'POST /platform/tenants/t2/impersonate': asClub })
    await useUserStore().login({ username: 'testsuperadmin', password: 'x' })
    await useUserStore().enterClub('t2')
    const profile = await mountSuspended(Profile)
    await flushPromises()
    expect(profile.find('[data-kiosk-section]').exists()).toBe(false)
    expect(profile.find('[data-admin-access]').exists()).toBe(false)

    ;(globalThis as any).__apiCalls = []
    const menu = await mountSuspended(NavMenu)
    await menu.find('button[aria-label="Account"]').trigger('click')
    await vi.waitFor(() => expect(document.body.textContent).toContain('Log out'))
    expect(inBody('[data-profile-link]')).toBeNull()
    expect(inBody('[data-achievements-link]')).toBeNull()
    expect(calls('/auth/tenants')).toHaveLength(0)
  })
})

describe('modules of a club', () => {
  it('are switched on at once', async () => {
    answers({ 'PUT /platform/tenants/t2/modules': { ...clubs, clubs: [{ ...club, modules: ['SCHEDULE', 'WINCH', 'ALARM'] }] } })
    const page = await mountPlatform()
    await page.find('[data-club-modules="t2"]').trigger('click')
    await vi.waitFor(() => expect(inBody('[data-modules-form]')).not.toBeNull())
    expect(inBody<HTMLButtonElement>('[data-modules-save]')!.disabled).toBe(true)
    inBody('button[role="switch"][data-module="ALARM"], [data-module="ALARM"] button[role="switch"]')!.click()
    await flushPromises()
    inBody('[data-modules-save]')!.click()
    await vi.waitFor(() => expect(calls('/platform/tenants/t2/modules')[0]?.options.body).toEqual({ modules: ['SCHEDULE', 'WINCH', 'ALARM'] }))
    expect(calls('/platform/tenants/t2/modules/preview')).toHaveLength(0)
  })

  it('are switched off after a look at the rights that go with them', async () => {
    answers({
      'POST /platform/tenants/t2/modules/preview': [{ permission: 'PERMISSION_SCHEDULE_MANAGE', members: 2 }],
      'PUT /platform/tenants/t2/modules': clubs
    })
    const page = await mountPlatform()
    await page.find('[data-club-modules="t2"]').trigger('click')
    await vi.waitFor(() => expect(inBody('[data-modules-form]')).not.toBeNull())
    inBody('button[role="switch"][data-module="SCHEDULE"], [data-module="SCHEDULE"] button[role="switch"]')!.click()
    await flushPromises()
    inBody('[data-modules-save]')!.click()
    await vi.waitFor(() => expect(inBody('[data-lost-right="PERMISSION_SCHEDULE_MANAGE"]')?.textContent).toContain('Manage service plans: 2 members'))
    expect(calls('/platform/tenants/t2/modules')).toHaveLength(0)
    inBody('[data-modules-confirm]')!.click()
    await vi.waitFor(() => expect(calls('/platform/tenants/t2/modules')[0]?.options.body).toEqual({ modules: ['WINCH'] }))
  })
})

it('shows the administrators of the club what happened there', async () => {
  const entry = { createdAt: '2026-12-14T10:00:00Z', actor: 'super@example.org', clubName: 'Testclub', method: null, path: null };
  (globalThis as any).__clubLog = [
    { ...entry, id: 'l1', action: 'MODULES_CHANGED', details: '+WINCH -ALARM' },
    { ...entry, id: 'l2', action: 'RIGHT_REVOKED', details: 'anna@example.org PERMISSION_ALARM_MANAGE' },
    { ...entry, id: 'l3', action: 'CLUB_REQUEST', details: 'anna@example.org', method: 'GET', path: '/plan/mine' }
  ]
  const log = await mountSuspended(ClubLog)
  await flushPromises()
  expect(log.text()).toContain('on: Winch book · off: Alarm system')
  expect(log.text()).toContain('anna@example.org: Manage alarm system')
  expect(log.text()).not.toContain('/plan/mine')
  await log.find('button[role="switch"]').trigger('click')
  await vi.waitFor(() => expect(log.text()).toContain('GET /plan/mine · as anna@example.org'))
})
