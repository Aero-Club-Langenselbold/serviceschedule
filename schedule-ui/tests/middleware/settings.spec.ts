import { mockNuxtImport } from '@nuxt/test-utils/runtime'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mockNavigateTo = vi.hoisted(() => vi.fn())
mockNuxtImport('navigateTo', () => mockNavigateTo)

describe('settings middleware', () => {
    let userStore: ReturnType<typeof useUserStore>

    beforeEach(async () => {
        userStore = useUserStore()
        mockNavigateTo.mockClear()
        await userStore.logout()
    })

    it.each(['testadmin', 'testscheduleadmin', 'testmaintenanceadmin', 'testoperationsadmin'])('allows %s through', async (username) => {
        await userStore.login({ username, password: 'password' })
        const { default: middleware } = await import('~/middleware/settings')
        await middleware({} as any, {} as any)
        expect(mockNavigateTo).not.toHaveBeenCalled()
    })

    it.each(['testuser', 'testalarmadmin'])('redirects %s to /permission-denied', async (username) => {
        await userStore.login({ username, password: 'password' })
        const { default: middleware } = await import('~/middleware/settings')
        await middleware({} as any, {} as any)
        expect(mockNavigateTo).toHaveBeenCalledWith('/permission-denied')
    })

    it('redirects kiosk sessions', async () => {
        await userStore.loginKiosk({ username: 'testadmin', pin: '123456' })
        const { default: middleware } = await import('~/middleware/settings')
        await middleware({} as any, {} as any)
        expect(mockNavigateTo).toHaveBeenCalledWith('/permission-denied')
    })
})
