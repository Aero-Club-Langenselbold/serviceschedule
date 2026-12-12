import { mockNuxtImport } from '@nuxt/test-utils/runtime'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const mockNavigateTo = vi.hoisted(() => vi.fn())
mockNuxtImport('navigateTo', () => mockNavigateTo)

describe('help middleware', () => {
    beforeEach(async () => {
        mockNavigateTo.mockClear()
        await useUserStore().logout()
        mockNavigateTo.mockClear()
    })

    const run = async (topic?: string) => {
        const { default: middleware } = await import('~/middleware/help')
        await middleware({ params: topic ? { topic: topic.split('/') } : {} } as any, {} as any)
    }

    it('shows the overview and the topics about signing in to everybody', async () => {
        await run()
        await run('login/regular')
        await run('login/kiosk')
        expect(mockNavigateTo).not.toHaveBeenCalled()
    })

    it('asks to sign in for every other topic, also for unknown ones', async () => {
        for (const topic of ['maintenance/defects', 'settings/super-admin', 'no/topic']) {
            mockNavigateTo.mockClear()
            await run(topic)
            expect(mockNavigateTo, topic).toHaveBeenCalledWith('/login')
        }
    })

    it('opens every topic for members', async () => {
        await useUserStore().login({ username: 'testuser', password: 'password' })
        mockNavigateTo.mockClear()
        await run('maintenance/defects')
        await run('settings/super-admin')
        expect(mockNavigateTo).not.toHaveBeenCalled()
    })
})
