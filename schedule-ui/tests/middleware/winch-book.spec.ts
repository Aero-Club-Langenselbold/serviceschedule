import { mockNuxtImport } from '@nuxt/test-utils/runtime'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const mockNavigateTo = vi.hoisted(() => vi.fn())
mockNuxtImport('navigateTo', () => mockNavigateTo)

describe('winch-book middleware', () => {
    let userStore: ReturnType<typeof useUserStore>
    const calls = () => ((globalThis as any).__apiCalls ??= []) as { url: string }[]

    beforeEach(async () => {
        userStore = useUserStore()
        mockNavigateTo.mockClear()
        await userStore.logout()
    })

    afterEach(() => {
        delete (globalThis as any).__winchNoAccess
    })

    const run = async () => {
        const { default: middleware } = await import('~/middleware/winch-book')
        await middleware({} as any, {} as any)
    }

    it('lets winch drivers through', async () => {
        await userStore.login({ username: 'testuser', password: 'password' })
        await run()
        expect(mockNavigateTo).not.toHaveBeenCalled()
    })

    it('sends members who are no winch drivers to /permission-denied', async () => {
        await userStore.login({ username: 'testuser', password: 'password' })
        ;(globalThis as any).__winchNoAccess = true
        await run()
        expect(mockNavigateTo).toHaveBeenCalledWith('/permission-denied')
        expect(userStore.canUseWinch).toBe(false)
    })

    it('asks the backend anew on every visit', async () => {
        ;(globalThis as any).__winchNoAccess = true
        await userStore.login({ username: 'testuser', password: 'password' })
        expect(userStore.canUseWinch).toBe(false)
        // the member got the service of the winch drivers meanwhile
        delete (globalThis as any).__winchNoAccess
        const before = calls().filter(call => call.url === '/maintenance/winch/access').length
        await run()
        expect(calls().filter(call => call.url === '/maintenance/winch/access').length).toBe(before + 1)
        expect(mockNavigateTo).not.toHaveBeenCalled()
        expect(userStore.canUseWinch).toBe(true)
    })

    it('shows the kiosk tiles with the hint on a tablet', async () => {
        ;(globalThis as any).__winchNoAccess = true
        await userStore.loginKiosk({ username: 'anna@example.org', pin: '123456' })
        await run()
        expect(mockNavigateTo).toHaveBeenCalledWith('/kiosk')
    })
})
