import { mockNuxtImport } from '@nuxt/test-utils/runtime'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mockNavigateTo = vi.hoisted(() => vi.fn())
mockNuxtImport('navigateTo', () => mockNavigateTo)

describe('statistics middleware', () => {
    let userStore: ReturnType<typeof useUserStore>

    beforeEach(async () => {
        userStore = useUserStore()
        mockNavigateTo.mockClear()
        await userStore.logout()
    })

    it.each([
        ['testadmin', 'ROLE_ADMIN'],
        ['testscheduleadmin', 'PERMISSION_SCHEDULE_MANAGE'],
        ['testalarmadmin', 'PERMISSION_ALARM_MANAGE'],
        ['testmaintenanceadmin', 'PERMISSION_MAINTENANCE_MANAGE'],
        ['testoperationsadmin', 'PERMISSION_OPERATIONS_MANAGE'],
    ])('allows %s (%s) through', async (username) => {
        await userStore.login({ username, password: 'password' })
        const { default: middleware } = await import('~/middleware/statistics')
        await middleware({} as any, {} as any)
        expect(mockNavigateTo).not.toHaveBeenCalled()
    })

    it('redirects plain members to /permission-denied', async () => {
        await userStore.login({ username: 'testuser', password: 'password' })
        const { default: middleware } = await import('~/middleware/statistics')
        await middleware({} as any, {} as any)
        expect(mockNavigateTo).toHaveBeenCalledWith('/permission-denied')
    })

    it('redirects kiosk sessions', async () => {
        await userStore.loginKiosk({ username: 'testadmin', pin: '123456' })
        const { default: middleware } = await import('~/middleware/statistics')
        await middleware({} as any, {} as any)
        expect(mockNavigateTo).toHaveBeenCalledWith('/permission-denied')
    })
})
