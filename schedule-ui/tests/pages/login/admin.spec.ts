import { mockNuxtImport, mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import AdminLogin from '~/pages/login/admin.vue'
import AdminSetup from '~/pages/login/setup.vue'

const { mockNavigateTo } = vi.hoisted(() => ({ mockNavigateTo: vi.fn() }))
mockNuxtImport('navigateTo', () => mockNavigateTo)

const calls = () => (globalThis as any).__apiCalls as { url: string, options: any }[]
const PASSWORD = 'correct horse battery'

beforeEach(async () => {
  mockNavigateTo.mockClear()
  ;(globalThis as any).__apiCalls = []
  await useUserStore().logout()
})

describe('admin sign in', () => {
  const signIn = async (password: string, code = '123 456') => {
    const page = await mountSuspended(AdminLogin, { route: '/login/admin' })
    await page.find('input[data-admin-username]').setValue(' admin@example.org ')
    await page.find('input[data-admin-password]').setValue(password)
    await page.find('input[data-admin-code]').setValue(code)
    await page.find('form').trigger('submit')
    await flushPromises()
    return page
  }

  it('signs in with e-mail, password and code', async () => {
    await signIn(PASSWORD)
    expect(calls().find(call => call.url === '/auth/admin/signin')!.options.body).toEqual({ username: 'admin@example.org', password: PASSWORD, totp: '123456' })
    // neither Vereinsflieger nor the security question is involved
    expect(calls().some(call => call.url === '/auth/login-options' || call.url === '/auth/signin')).toBe(false)
    expect(useUserStore().isAdmin).toBe(true)
    expect(mockNavigateTo).toHaveBeenCalledWith('/', { replace: false })
  })

  it('leads back to the page that asked for the sign in', async () => {
    const page = await mountSuspended(AdminLogin, { route: '/login/admin?redirect=/users/list' })
    expect(decodeURIComponent(page.find('[data-admin-login-back]').attributes('href')!)).toBe('/login?redirect=/users/list')
    await page.find('input[data-admin-username]').setValue('admin@example.org')
    await page.find('input[data-admin-password]').setValue(PASSWORD)
    await page.find('input[data-admin-code]').setValue('123456')
    await page.find('form').trigger('submit')
    await flushPromises()
    expect(mockNavigateTo).toHaveBeenCalledWith('/users/list', { replace: false })
  })

  it.each([
    ['wrong', 'Wrong e-mail address, password or code'],
    ['locked', 'Too many failed attempts'],
    ['unavailable', 'currently not available']
  ])('reports a refusal (%s) and clears the code', async (password, message) => {
    const page = await signIn(password)
    expect(page.text()).toContain(message)
    expect((page.find('input[data-admin-code]').element as HTMLInputElement).value).toBe('')
    expect(useUserStore().isLoggedIn).toBe(false)
    expect(mockNavigateTo).not.toHaveBeenCalled()
  })

  it('needs a complete code', async () => {
    await signIn(PASSWORD, '12345')
    expect(calls().some(call => call.url === '/auth/admin/signin')).toBe(false)
  })
})

describe('setup through a link', () => {
  const openLink = async (token: string | null) => {
    const page = await mountSuspended(AdminSetup, { route: token ? `/login/setup#token=${token}` : '/login/setup' })
    await flushPromises()
    return page
  }
  const fill = async (page: Awaited<ReturnType<typeof openLink>>, password: string, confirmation: string, code: string) => {
    await page.find('input[data-password]').setValue(password)
    await page.find('input[data-password-confirm]').setValue(confirmation)
    await page.find('input[data-authenticator-code]').setValue(code)
    await page.find('form').trigger('submit')
    await flushPromises()
  }

  it('sets password and authenticator and signs in', async () => {
    const page = await openLink('setup')
    expect(page.find('[data-setup-username]').text()).toBe('new@example.org')
    await vi.waitFor(() => expect(page.find('[data-authenticator-qr] svg').exists()).toBe(true))
    expect(page.find('[data-authenticator-secret]').text()).toBe('ABCD EFGH IJKL MNOP QRST UVWX YZ23 4567')

    await fill(page, PASSWORD, PASSWORD, '123456')

    expect(calls().find(call => call.url === '/auth/admin/setup')!.options.body).toEqual({ token: 'setup', password: PASSWORD, enrolment: 'v1:setup', totp: '123456' })
    expect(useUserStore().user?.username).toBe('new@example.org')
    expect(mockNavigateTo).toHaveBeenCalledWith('/', { replace: true })
  })

  it('sends neither a short nor an unconfirmed password', async () => {
    const page = await openLink('setup')
    await fill(page, 'short', 'short', '123456')
    expect(page.text()).toContain('needs at least 12 characters')
    await fill(page, PASSWORD, 'something different', '123456')
    expect(page.text()).toContain('The passwords do not match')
    expect(calls().some(call => call.url === '/auth/admin/setup')).toBe(false)
  })

  it('reports a wrong code and keeps the form', async () => {
    const page = await openLink('setup')
    await fill(page, PASSWORD, PASSWORD, '000000')
    expect(page.text()).toContain('The code from the app is wrong')
    expect(page.find('[data-admin-setup]').exists()).toBe(true)
    expect(useUserStore().isLoggedIn).toBe(false)
  })

  it('tells a reset from a new access', async () => {
    expect((await openLink('reset')).text()).toContain('Reset your admin access')
  })

  it.each([
    ['gone', 'invalid', 'invalid, expired or was already used'],
    [null, 'invalid', 'invalid, expired or was already used'],
    ['existing', 'unchangeable', 'does not change your password or app']
  ])('shows why a link (%s) cannot be used', async (token, state, message) => {
    const page = await openLink(token)
    expect(page.find(`[data-setup-state="${state}"]`).text()).toContain(message)
    expect(page.find('form').exists()).toBe(false)
  })

  it('leads an existing access with the link to the sign in', async () => {
    const page = await openLink('existing')
    expect(page.find('a[data-setup-login]').attributes('href')).toBe('/login/admin?club=club-2#token=existing')
    expect((await openLink('gone')).find('a[data-setup-login]').attributes('href')).toBe('/login/admin')

    const login = await mountSuspended(AdminLogin, { route: '/login/admin#token=existing' })
    expect(login.find('[data-admin-link]').text()).toContain('opens the club')
    await login.find('input[data-admin-username]').setValue('new@example.org')
    await login.find('input[data-admin-password]').setValue(PASSWORD)
    await login.find('input[data-admin-code]').setValue('123456')
    await login.find('form').trigger('submit')
    await flushPromises()
    expect(calls().find(call => call.url === '/auth/admin/signin')!.options.body).toEqual({ username: 'new@example.org', password: PASSWORD, totp: '123456', invitation: 'existing' })
    expect(mockNavigateTo).toHaveBeenCalledWith('/', { replace: true })
  })
})
