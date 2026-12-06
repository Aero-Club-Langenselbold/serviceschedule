import { mockNuxtImport } from '@nuxt/test-utils/runtime'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mockNavigateTo = vi.hoisted(() => vi.fn())
mockNuxtImport('navigateTo', () => mockNavigateTo)

describe('winch-training middleware', () => {
    let userStore: ReturnType<typeof useUserStore>

    beforeEach(async () => {
        userStore = useUserStore()
        mockNavigateTo.mockClear()
        await userStore.logout()
    })

    const run = async () => {
        const { default: middleware } = await import('~/middleware/winch-training')
        await middleware({} as any, {} as any)
    }

    it('redirects members, schedule and maintenance administrators to /permission-denied', async () => {
        for (const username of ['testuser', 'testscheduleadmin', 'testmaintenanceadmin', 'testalarmadmin']) {
            mockNavigateTo.mockClear()
            await userStore.login({ username, password: 'password' })
            await run()
            expect(mockNavigateTo).toHaveBeenCalledWith('/permission-denied')
        }
    })

    it('lets operations administrators, member administrators and administrators through', async () => {
        for (const username of ['testoperationsadmin', 'testmemberadmin', 'testadmin']) {
            mockNavigateTo.mockClear()
            await userStore.login({ username, password: 'password' })
            await run()
            expect(mockNavigateTo).not.toHaveBeenCalledWith('/permission-denied')
            expect(userStore.canManageWinchTraining).toBe(true)
        }
    })

    it('is never open to kiosk sessions', async () => {
        await userStore.loginKiosk({ username: 'testadmin', pin: '123456' })
        expect(userStore.canManageWinchTraining).toBe(false)
        await run()
        expect(mockNavigateTo).toHaveBeenCalledWith('/permission-denied')
    })
})
