import { mockNuxtImport } from '@nuxt/test-utils/runtime'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mockNavigateTo = vi.hoisted(() => vi.fn())
mockNuxtImport('navigateTo', () => mockNavigateTo)

describe('member-admin middleware', () => {
    let userStore: ReturnType<typeof useUserStore>

    beforeEach(async () => {
        userStore = useUserStore()
        mockNavigateTo.mockClear()
        await userStore.logout()
    })

    const run = async () => {
        const { default: middleware } = await import('~/middleware/member-admin')
        await middleware({} as any, {} as any)
    }

    it('redirects members without a matching right to /permission-denied', async () => {
        for (const username of ['testuser', 'testalarmadmin', 'testmaintenanceadmin']) {
            mockNavigateTo.mockClear()
            await userStore.login({ username, password: 'password' })
            await run()
            expect(mockNavigateTo).toHaveBeenCalledWith('/permission-denied')
        }
    })

    it('lets member administrators, schedule administrators and administrators through', async () => {
        for (const username of ['testmemberadmin', 'testscheduleadmin', 'testadmin']) {
            mockNavigateTo.mockClear()
            await userStore.login({ username, password: 'password' })
            await run()
            expect(mockNavigateTo).not.toHaveBeenCalledWith('/permission-denied')
        }
    })
})
