import { mountSuspended } from '@nuxt/test-utils/runtime'
import { enableAutoUnmount, flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import Index from '~/pages/index.vue'
import Platform from '~/pages/platform.vue'
import Profile from '~/pages/profile.vue'
import NavMenu from '~/components/nav-menu.vue'

const calls = () => (globalThis as any).__apiCalls as { url: string, options: any }[]
const answers = (value: Record<string, unknown>) => { (globalThis as any).__platform = { ...(globalThis as any).__platform, ...value } }
const ConfirmationDialog = { props: ['buttonLabel', 'modalTitle', 'onConfirm'], template: '<button data-confirm :title="modalTitle" @click="onConfirm">{{ buttonLabel }}</button>' }

const first = { id: 't1', slug: 'alpha', name: 'Alpha Club', shortName: 'A', status: 'ACTIVE', administered: true }
const second = { id: 't2', slug: 'beta', name: 'Beta Club', shortName: 'B', status: 'ACTIVE', administered: false }

const mount = async (tab = 'clubs') => {
  await useUserStore().login({ username: 'testsuperadmin', password: 'x' })
  const page = await mountSuspended(Platform, { route: `/platform?tab=${tab}`, global: { stubs: { ConfirmationDialog } } })
  await flushPromises()
  return page
}
const inBody = <T extends HTMLElement>(selector: string) => document.body.querySelector<T>(selector)
const type = (selector: string, value: string) => {
  const element = inBody<HTMLInputElement>(`input${selector}`)!
  element.value = value
  element.dispatchEvent(new Event('input', { bubbles: true }))
}

beforeEach(() => {
  (globalThis as any).__apiCalls = []
  ;(globalThis as any).__platform = { 'GET /platform/tenants': { clubs: [first], creation: 'ALLOWED' } }
})
afterEach(() => {
  delete (globalThis as any).__platform
  delete (globalThis as any).__platformRoleWithheld
  document.body.innerHTML = ''
})
// registered last, so it runs before the body is emptied: what stays mounted would follow the next sign in without its elements
enableAutoUnmount(afterEach)

describe('clubs', () => {
  it('are created with a suggested short address', async () => {
    const page = await mount()
    // the only active club can not be disabled
    expect(page.find('[data-disable-club]').exists()).toBe(false)
    expect(page.find('[data-creation]').exists()).toBe(false)

    await page.find('[data-add-club]').trigger('click')
    await vi.waitFor(() => expect(inBody('[data-club-name]')).not.toBeNull())
    type('[data-club-name]', 'Beta Club')
    type('[data-club-short-name]', 'B')
    await vi.waitFor(() => expect(inBody<HTMLInputElement>('input[data-club-slug]')!.value).toBe('beta-club'))

    // nothing is preselected, and without a choice the club can not be saved
    const switches = () => [...document.body.querySelectorAll('[data-club-form-modules] button[role="switch"]')] as HTMLButtonElement[]
    expect(switches()).toHaveLength(10)
    expect(switches().every(button => button.getAttribute('aria-checked') === 'false')).toBe(true)
    expect(inBody<HTMLButtonElement>('[data-save-club]')!.disabled).toBe(true)
    switches()[0]!.click()
    await flushPromises()
    switches()[2]!.click()
    await vi.waitFor(() => expect(inBody<HTMLButtonElement>('[data-save-club]')!.disabled).toBe(false))

    answers({ 'POST /platform/tenants': 409 })
    inBody('[data-save-club]')!.click()
    await vi.waitFor(() => expect(document.body.textContent).toContain('already belongs to another club'))

    type('[data-club-slug]', 'beta')
    answers({ 'POST /platform/tenants': { clubs: [first, second], creation: 'ALLOWED' } })
    await flushPromises()
    inBody('[data-save-club]')!.click()
    await vi.waitFor(() => expect(page.find('[data-club="t2"]').exists()).toBe(true))
    expect(calls().filter(call => call.url === '/platform/tenants' && call.options.method === 'POST').at(-1)!.options.body).toEqual({ name: 'Beta Club', shortName: 'B', slug: 'beta', modules: ['SCHEDULE', 'DEFECTS'] })
    expect(page.find('[data-club="t2"] [data-not-administered]').exists()).toBe(true)
    expect(page.find('[data-club="t1"] [data-invite-administrator]').exists()).toBe(false)
  })

  it('can only be created after the admin sign in', async () => {
    answers({ 'GET /platform/tenants': { clubs: [first], creation: 'ADMIN_SIGN_IN' } })
    const page = await mount()
    expect(page.find('[data-add-club]').attributes('disabled')).toBeDefined()
    expect(page.find('[data-creation]').text()).toContain('logged in with your admin access')
  })

  it('are disabled and enabled', async () => {
    answers({
      'GET /platform/tenants': { clubs: [first, second], creation: 'ALLOWED' },
      'PUT /platform/tenants/t2/status': { clubs: [first, { ...second, status: 'DISABLED' }], creation: 'ALLOWED' }
    })
    const page = await mount()
    expect(page.find('[data-disable-club="t2"] [data-confirm]').attributes('title')).toContain('Disable "Beta Club"?')
    await page.find('[data-disable-club="t2"] [data-confirm]').trigger('click')
    await flushPromises()
    expect(calls().find(call => call.url === '/platform/tenants/t2/status')!.options.body).toEqual({ active: false })
    expect(page.find('[data-disable-club]').exists()).toBe(false)
    expect(page.find('[data-club="t2"] [data-invite-administrator]').exists()).toBe(false)
    await page.find('[data-enable-club="t2"]').trigger('click')
    await flushPromises()
    expect(calls().filter(call => call.url === '/platform/tenants/t2/status').at(-1)!.options.body).toEqual({ active: true })
  })

  it('are deleted once disabled, with the name typed in, and taken back', async () => {
    const disabled = { ...second, status: 'DISABLED' }
    const list = { clubs: [first, disabled], creation: 'ALLOWED', deletionGraceDays: 30 }
    const planned = { ...list, clubs: [first, { ...disabled, status: 'DELETION_PENDING', deletionDueAt: '2027-01-13T10:00:00Z' }] }
    answers({ 'GET /platform/tenants': list, 'POST /platform/tenants/t2/deletion': 409, 'DELETE /platform/tenants/t2/deletion': list })
    const page = await mount()
    expect(page.find('[data-delete-club="t1"]').exists()).toBe(false)
    await page.find('[data-delete-club="t2"]').trigger('click')
    await vi.waitFor(() => expect(inBody('[data-deletion-form]')?.textContent).toContain('in 30 days'))
    expect(inBody('[data-deletion-export]')?.textContent).toContain('enable it again first')
    const confirm = () => inBody<HTMLButtonElement>('[data-deletion-confirm]')!
    expect(confirm().disabled).toBe(true)
    type('[data-deletion-name]', 'Alpha Club')
    await flushPromises()
    expect(confirm().disabled).toBe(true)
    type('[data-deletion-name]', ' beta club ')
    await flushPromises()
    confirm().click()
    await vi.waitFor(() => expect(inBody('[data-deletion-form]')?.textContent).toContain('could not be planned'))

    answers({ 'POST /platform/tenants/t2/deletion': planned })
    confirm().click()
    await vi.waitFor(() => expect(page.find('[data-club="t2"] [data-deletion-due]').text()).toBe('To be deleted from 01/13/2027'))
    expect(calls().filter(call => call.url === '/platform/tenants/t2/deletion').at(-1)!.options.body).toEqual({ name: 'beta club' })
    // nothing else is offered meanwhile
    expect(page.findAll('[data-club="t2"] button')).toHaveLength(1)
    await page.find('[data-cancel-deletion="t2"]').trigger('click')
    await flushPromises()
    expect(page.find('[data-enable-club="t2"]').exists()).toBe(true)
  })

  it('are only deleted after the admin sign in', async () => {
    answers({ 'GET /platform/tenants': { clubs: [first, { ...second, status: 'DISABLED' }], creation: 'ADMIN_SIGN_IN', deletionGraceDays: null } })
    const page = await mount()
    await page.find('[data-delete-club="t2"]').trigger('click')
    await vi.waitFor(() => expect(inBody('[data-deletion-sign-in]')).not.toBeNull())
    expect(inBody('[data-deletion-confirm]')).toBeNull()
  })

  it('get their first administrator through a link shown once', async () => {
    const clubs = { clubs: [first, second], creation: 'ALLOWED' }
    answers({ 'GET /platform/tenants': clubs, 'POST /platform/tenants/t2/administrator': { clubs, invitation: { token: 'first-token', expiresAt: '2026-12-17T10:00:00Z' } } })
    const page = await mount()
    await page.find('[data-invite-administrator="t2"]').trigger('click')
    await vi.waitFor(() => expect(inBody('[data-administrator-email]')).not.toBeNull())
    type('[data-administrator-email]', 'chief@example.org')
    await flushPromises()
    inBody('[data-administrator-submit]')!.click()
    await vi.waitFor(() => expect(inBody<HTMLInputElement>('input[data-invitation-link]')?.value).toMatch(/\/login\/setup#token=first-token$/))
    expect(calls().find(call => call.url === '/platform/tenants/t2/administrator')!.options.body).toEqual({ username: 'chief@example.org' })
  })
})

describe('super administrators', () => {
  const own = { id: 's1', username: 'testsuperadmin', name: null, adminAccess: true }
  const other = { id: 's2', username: 'other@example.org', name: 'Other, Olga', adminAccess: false }

  it('are appointed by e-mail and lose the role again, never through themselves', async () => {
    answers({ 'GET /platform/super-admins': [own], 'POST /platform/super-admins': 404 })
    const page = await mount('admins')
    expect(page.find('[data-revoke]').exists()).toBe(false)

    await page.find('input[data-grant-email]').setValue('other@example.org')
    await page.find('form').trigger('submit')
    await flushPromises()
    expect(page.text()).toContain('There is no account with this e-mail address')

    answers({ 'POST /platform/super-admins': [own, other], 'DELETE /platform/super-admins/s2': [own] })
    await page.find('form').trigger('submit')
    await flushPromises()
    expect(page.find('[data-super-admin="s2"]').text()).toContain('No admin access')
    await page.find('[data-revoke="s2"] [data-confirm]').trigger('click')
    await flushPromises()
    expect(page.find('[data-super-admin="s2"]').exists()).toBe(false)
  })

  it('create links for the admin access of the others, not for themselves', async () => {
    answers({ 'GET /platform/super-admins': [own, other] })
    const page = await mount('admins')
    expect(page.find('[data-admin-invitation="s1"]').exists()).toBe(false)

    await page.find('[data-admin-invitation="s2"]').trigger('click')
    await vi.waitFor(() => expect(inBody('[data-create-invitation]')).not.toBeNull())
    expect(document.body.textContent).toContain('Other, Olga')
    inBody('[data-create-invitation]')!.click()
    await vi.waitFor(() => expect(calls().find(call => call.url === '/user/s2/admin-invitation')?.options.method).toBe('POST'))
  })
})

it('Shows the log with translated actions', async () => {
  answers({ 'GET /platform/audit-log?page=0&size=20': { totalElements: 1, content: [
    { id: 'l1', createdAt: '2026-12-14T10:00:00Z', action: 'CLUB_RENAMED', actor: 'super@example.org', clubName: 'Beta Club', details: 'Old → Beta Club (B)' }
  ] } })
  const page = await mount('log')
  expect(page.text()).toContain('Club renamed')
  expect(page.text()).toContain('Old → Beta Club (B)')
})

describe('the own role', () => {
  const profile = async (username: string) => {
    await useUserStore().login({ username, password: 'x' })
    const page = await mountSuspended(Profile, { route: '/profile', global: { stubs: { ConfirmationDialog: true } } })
    await flushPromises()
    return page
  }
  const accountMenu = async (username: string) => {
    await useUserStore().login({ username, password: 'x' })
    const menu = await mountSuspended(NavMenu)
    await menu.find('button[aria-label="Account"]').trigger('click')
    await vi.waitFor(() => expect(inBody('[data-profile-link]')).not.toBeNull())
    return menu
  }

  it('is shown to super administrators only', async () => {
    const page = await profile('testsuperadmin')
    expect(page.find('[data-super-admin]').text()).toContain('You look after the platform')
    expect((await profile('testadmin')).find('[data-super-admin], [data-super-admin-withheld]').exists()).toBe(false)
  })

  it('is explained when the session lacks it', async () => {
    (globalThis as any).__platformRoleWithheld = true
    expect((await profile('testuser')).find('[data-super-admin-withheld]').text()).toContain('log in again with your admin access')
  })

  it('is a badge in the account menu, the platform an entry of the menu', async () => {
    const menu = await accountMenu('testsuperadmin')
    expect(inBody('[role="menu"]')!.textContent).toContain('Super admin')
    expect(menu.find('a[href="/platform"]').exists()).toBe(true)
    expect(menu.find('a[href="/settings"]').exists()).toBe(true)
  })

  it('is missing in the menus of everybody else', async () => {
    const menu = await accountMenu('testadmin')
    expect(inBody('[role="menu"]')!.textContent).not.toContain('Super admin')
    expect(menu.find('a[href="/platform"]').exists()).toBe(false)
  })

  it('leaves only the platform without a club', async () => {
    const menu = await accountMenu('testplatformonly')
    expect(menu.findAll('nav a').map(link => link.attributes('href'))).toEqual(['/platform', '/request/list'])
    expect(inBody('[data-achievements-link]')).toBeNull()
    expect((await profile('testplatformonly')).find('[data-kiosk-section]').exists()).toBe(false)
  })

  it('adds the platform to the home page', async () => {
    await useUserStore().login({ username: 'testsuperadmin', password: 'x' })
    expect((await mountSuspended(Index)).find('a[href="/platform"]').exists()).toBe(true)
  })
})
