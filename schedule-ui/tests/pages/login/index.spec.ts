import { mockNuxtImport, mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import Login from '~/pages/login/index.vue'

const { mockNavigateTo } = vi.hoisted(() => ({ mockNavigateTo: vi.fn() }))
mockNuxtImport('navigateTo', () => mockNavigateTo)

const calls = () => (globalThis as any).__apiCalls as { url: string, options: any }[]

describe('sign in method', () => {
    afterEach(() => {
        delete (globalThis as any).__vfLogin
    })

    it('asks the backend how members sign in', async () => {
        await mountSuspended(Login, { route: '/login' })
        expect(calls().some(call => call.url === '/auth/login-options')).toBe(true)
    })

    it('offers the local sign in with registration without Vereinsflieger API key', async () => {
        const page = await mountSuspended(Login, { route: '/login' })
        expect(page.text()).toContain('Register')
        expect(page.text()).toContain('Forgot password?')
        // security question and 2FA code belong to the Vereinsflieger sign in
        expect(page.text()).not.toContain('Authentication Secret')
        expect(page.find('[data-security-answer]').exists()).toBe(false)
        expect(page.text()).not.toContain('Test Question')
    })

    it('asks the security question and the 2FA code and hides the registration once an API key is set', async () => {
        (globalThis as any).__vfLogin = true
        const page = await mountSuspended(Login, { route: '/login' })
        expect(page.text()).toContain('Authentication Secret')
        expect(page.find('[data-security-answer]').text()).toContain('Test Question')
        expect(page.text()).not.toContain('Register')
        expect(page.text()).not.toContain('Forgot password?')

        await page.find('input[type="email"]').setValue('anna@example.org')
        await page.find('input[type="password"]').setValue('secret')
        await page.find('[data-security-answer] input').setValue('Blau')
        await page.find('form').trigger('submit')
        await flushPromises()
        expect(calls().filter(call => call.url === '/auth/signin').at(-1)!.options.body).toMatchObject({ username: 'anna@example.org', securityAnswer: 'Blau' })
        await useUserStore().logout()
    })

    it('tells that the Vereinsflieger sign in is not set up completely', async () => {
        (globalThis as any).__vfLogin = true
        const page = await mountSuspended(Login, { route: '/login' })
        await page.find('input[type="email"]').setValue('unconfigured@example.org')
        await page.find('input[type="password"]').setValue('secret')
        await page.find('form').trigger('submit')
        await flushPromises()
        expect(page.text()).toContain('not set up completely')
        expect(page.text()).not.toContain('Invalid credentials')
    })
})

it('links the sign in of the administrators, not on a kiosk tablet', async () => {
    const page = await mountSuspended(Login, { route: '/login' })
    expect(page.find('[data-admin-login-link]').attributes('href')).toBe('/login/admin')
    localStorage.setItem('loginMode', 'kiosk')
    const kiosk = await mountSuspended(Login, { route: '/login' })
    expect(kiosk.find('[data-admin-login-link]').exists()).toBe(false)
    localStorage.removeItem('loginMode')
})

it ('Can render Login Page', async () => {
    const login = await mountSuspended(Login)
    expect(login.html()).toContain('Username')
    expect(login.html()).toContain('Password')
    expect(login.html()).toContain('Login')
    expect(login.html()).toContain('Register')
    expect(login.html()).toContain('Forgot password?')
    expect(login.html()).not.toContain('Invalid credentials')
})

describe('regular sign in', () => {
    beforeEach(async () => {
        mockNavigateTo.mockClear()
        await useUserStore().logout()
    })

    const signIn = async (username: string, password: string) => {
        const page = await mountSuspended(Login, { route: '/login' })
        await page.find('input[type="email"]').setValue(username)
        await page.find('input[type="password"]').setValue(password)
        await page.find('form').trigger('submit')
        await flushPromises()
        return page
    }

    it('tells members without a linked participant why they cannot sign in', async () => {
        const page = await signIn('unlinked@example.org', 'secret')
        expect(page.text()).toContain('Your account is not linked to a club member')
        expect(page.text()).not.toContain('Invalid credentials')
        expect(useUserStore().isLoggedIn).toBe(false)
        expect(mockNavigateTo).not.toHaveBeenCalled()
    })

    it('leads back to the page that asked for the sign in and keeps it on the way to the other sign in pages', async () => {
        const page = await mountSuspended(Login, { route: '/login?redirect=/maintenance/defects?defect=d1' })
        const query = `redirect=${'/maintenance/defects?defect=d1'}`
        for (const [link, path] of [['[data-admin-login-link]', '/login/admin'], ['[data-register-link]', '/register']]) {
            expect(decodeURIComponent(page.find(link!).attributes('href')!)).toBe(`${path}?${query}`)
        }
        await page.find('input[type="email"]').setValue('testuser')
        await page.find('input[type="password"]').setValue('secret')
        await page.find('form').trigger('submit')
        await flushPromises()
        expect(mockNavigateTo).toHaveBeenCalledWith('/maintenance/defects?defect=d1', { replace: true })
    })

    it('reports wrong credentials as before', async () => {
        const page = await signIn('anna@example.org', 'wrong')
        expect(page.text()).toContain('Invalid credentials')
        expect(page.text()).not.toContain('not linked')
    })
})

describe('kiosk mode', () => {
    beforeEach(async () => {
        mockNavigateTo.mockClear()
        await useUserStore().logout()
    })

    afterEach(() => {
        localStorage.removeItem('loginMode')
        delete (globalThis as any).__vfLogin
        delete (globalThis as any).__winchNoAccess
        useKioskOperation().value = null
    })

    const chooseOperation = async (page: Awaited<ReturnType<typeof mountSuspended>>, operation: KioskOperation) => {
        await page.find(`[data-kiosk-operation="${operation}"]`).trigger('click')
    }

    const typePin = async (page: Awaited<ReturnType<typeof mountSuspended>>, pin: string) => {
        const inputs = page.findAll('[data-kiosk-pin] input[data-slot="base"]')
        expect(inputs).toHaveLength(6)
        for (const [index, digit] of [...pin].entries()) {
            await inputs[index]!.setValue(digit)
        }
    }

    const chooseKiosk = async (page: Awaited<ReturnType<typeof mountSuspended>>) => {
        const tab = page.findAll('[data-login-mode] button').find(button => button.text() === 'Kiosk')!
        await tab.trigger('mousedown', { button: 0 })
        await tab.trigger('focus')
        await vi.waitFor(() => expect(page.find('[data-kiosk-login]').exists()).toBe(true))
    }

    it('offers regular and kiosk sign in, regular by default', async () => {
        const page = await mountSuspended(Login, { route: '/login' })
        expect(page.find('[data-login-mode]').text()).toContain('Regular')
        expect(page.find('[data-login-mode]').text()).toContain('Kiosk')
        expect(page.find('[data-kiosk-login]').exists()).toBe(false)
        expect(page.text()).toContain('Password')
    })

    it('replaces the password by the PIN and drops every other field, also with the Vereinsflieger login', async () => {
        // an API key is set: Vereinsflieger sign in with security question and 2FA code
        (globalThis as any).__vfLogin = true
        const page = await mountSuspended(Login, { route: '/login' })
        // the regular form asks for the 2FA code
        expect(page.text()).toContain('Authentication Secret')
        expect(page.text()).toContain('Test Question')

        await chooseKiosk(page)
        expect(page.find('[data-kiosk-username]').exists()).toBe(true)
        expect(page.findAll('[data-kiosk-pin] input[data-slot="base"]')).toHaveLength(6)
        expect(page.text()).not.toContain('Password')
        expect(page.text()).not.toContain('Authentication Secret')
        expect(page.text()).not.toContain('Test Question')
        expect(page.text()).not.toContain('Register')
        expect(page.text()).not.toContain('Forgot password?')
        // masked like a password
        page.findAll('[data-kiosk-pin] input[data-slot="base"]').forEach(input => expect(input.attributes('type')).toBe('password'))
    })

    it('remembers the choice on the device', async () => {
        const page = await mountSuspended(Login, { route: '/login' })
        await chooseKiosk(page)
        expect(localStorage.getItem('loginMode')).toBe('kiosk')

        const again = await mountSuspended(Login, { route: '/login' })
        expect(again.find('[data-kiosk-login]').exists()).toBe(true)
    })

    it('signs in with e-mail and PIN and opens the kiosk start page', async () => {
        localStorage.setItem('loginMode', 'kiosk')
        const page = await mountSuspended(Login, { route: '/login' })
        await chooseOperation(page, 'winch')
        await page.find('input[data-kiosk-username]').setValue('anna@example.org')
        await typePin(page, '123456')
        await page.find('[data-kiosk-login]').trigger('submit')
        await flushPromises()

        expect(calls().filter(call => call.url === '/auth/kiosk/signin').at(-1)!.options.body).toEqual({ username: 'anna@example.org', pin: '123456' })
        // winch operation: the winch book is the start page
        await vi.waitFor(() => expect(mockNavigateTo).toHaveBeenCalledWith('/maintenance/winch', { replace: true }))
        expect(useUserStore().isKiosk).toBe(true)
    })

    it.each([
        ['flight', '/operations'],
        ['workshop', '/maintenance/schedule']
    ] as const)('starts the %s operation on %s', async (operation, start) => {
        localStorage.setItem('loginMode', 'kiosk')
        const page = await mountSuspended(Login, { route: '/login' })
        await chooseOperation(page, operation)
        await page.find('input[data-kiosk-username]').setValue('anna@example.org')
        await typePin(page, '123456')
        await page.find('[data-kiosk-login]').trigger('submit')
        await flushPromises()

        await vi.waitFor(() => expect(mockNavigateTo).toHaveBeenCalledWith(start, { replace: true }))
    })

    it('opens the tiles instead of the winch book for members who are no winch drivers', async () => {
        (globalThis as any).__winchNoAccess = true
        localStorage.setItem('loginMode', 'kiosk')
        const page = await mountSuspended(Login, { route: '/login' })
        await chooseOperation(page, 'winch')
        await page.find('input[data-kiosk-username]').setValue('anna@example.org')
        await typePin(page, '123456')
        await page.find('[data-kiosk-login]').trigger('submit')
        await flushPromises()

        await vi.waitFor(() => expect(mockNavigateTo).toHaveBeenCalledWith('/kiosk', { replace: true }))
        expect(useUserStore().canUseWinch).toBe(false)
    })

    it('needs the operation of the device before signing in', async () => {
        localStorage.setItem('loginMode', 'kiosk')
        const page = await mountSuspended(Login, { route: '/login' })
        expect(page.find('[data-kiosk-operation][aria-checked="true"]').exists()).toBe(false)
        const signIns = () => calls().filter(call => call.url === '/auth/kiosk/signin').length
        const before = signIns()
        await page.find('input[data-kiosk-username]').setValue('anna@example.org')
        await typePin(page, '123456')
        await page.find('[data-kiosk-login]').trigger('submit')
        await flushPromises()

        await vi.waitFor(() => expect(page.text()).toContain('First choose the operation this device is used for.'))
        expect(signIns()).toBe(before)
        expect(useUserStore().isLoggedIn).toBe(false)
    })

    it('keeps the operation in a cookie of the device and preselects it', async () => {
        localStorage.setItem('loginMode', 'kiosk')
        const page = await mountSuspended(Login, { route: '/login' })
        await chooseOperation(page, 'workshop')
        expect(document.cookie).toContain('kioskOperation=workshop')
        expect(page.find('[data-kiosk-operation="workshop"]').attributes('aria-checked')).toBe('true')

        // a new start of the app reads the cookie
        useState('kioskOperation').value = storedKioskOperation()
        const again = await mountSuspended(Login, { route: '/login' })
        expect(again.find('[data-kiosk-operation][aria-checked="true"]').attributes('data-kiosk-operation')).toBe('workshop')
    })

    it('reports a wrong or missing PIN and clears it', async () => {
        localStorage.setItem('loginMode', 'kiosk')
        const page = await mountSuspended(Login, { route: '/login' })
        await chooseOperation(page, 'winch')
        await page.find('input[data-kiosk-username]').setValue('anna@example.org')
        await typePin(page, '000000')
        await page.find('[data-kiosk-login]').trigger('submit')
        await flushPromises()

        await vi.waitFor(() => expect(page.text()).toContain('no kiosk PIN is set'))
        expect(useUserStore().isLoggedIn).toBe(false)
        expect(mockNavigateTo).not.toHaveBeenCalled()
        page.findAll('[data-kiosk-pin] input[data-slot="base"]').forEach(input => expect((input.element as HTMLInputElement).value).toBe(''))
    })

    it('reports a locked account', async () => {
        localStorage.setItem('loginMode', 'kiosk')
        const page = await mountSuspended(Login, { route: '/login' })
        await chooseOperation(page, 'winch')
        await page.find('input[data-kiosk-username]').setValue('anna@example.org')
        await typePin(page, '999999')
        await page.find('[data-kiosk-login]').trigger('submit')
        await flushPromises()

        await vi.waitFor(() => expect(page.text()).toContain('locked for 15 minutes'))
    })
})
