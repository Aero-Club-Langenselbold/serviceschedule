import { mockNuxtImport } from '@nuxt/test-utils/runtime'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const mockNavigateTo = vi.hoisted(() => vi.fn())
mockNuxtImport('navigateTo', () => mockNavigateTo)

describe('kiosk middleware', () => {
    beforeEach(async () => {
        mockNavigateTo.mockClear()
        await useUserStore().logout()
        useKioskOperation().value = null
    })

    afterEach(() => {
        delete (globalThis as any).__winchNoAccess
        useKioskOperation().value = null
    })

    const run = async (path: string) => {
        const { default: middleware } = await import('~/middleware/kiosk.global')
        return middleware({ path } as any, {} as any)
    }

    const expectOpen = async (paths: string[]) => {
        for (const path of paths) {
            await run(path)
        }
        expect(mockNavigateTo).not.toHaveBeenCalled()
    }

    const expectRedirect = async (paths: string[], target: string) => {
        for (const path of paths) {
            mockNavigateTo.mockClear()
            await run(path)
            expect(mockNavigateTo, path).toHaveBeenCalledWith(target)
        }
    }

    it('keeps kiosk sessions without operation on maintenance and operations pages', async () => {
        await useUserStore().loginKiosk({ username: 'anna@example.org', pin: '123456' })
        await expectOpen(['/maintenance', '/maintenance/a1', '/maintenance/defects', '/operations', '/operations/checklist/a1/start', '/kiosk', '/help', '/help/login/kiosk'])
    })

    it('sends kiosk sessions without operation from every other page to the kiosk start page', async () => {
        await useUserStore().loginKiosk({ username: 'anna@example.org', pin: '123456' })
        await expectRedirect(['/', '/request/list', '/profile', '/maintenance/templates', '/operations/archive', '/users/list'], '/kiosk')
    })

    it('keeps the winch operation on its areas and sends the rest to the winch book', async () => {
        useKioskOperation().value = 'winch'
        await useUserStore().loginKiosk({ username: 'anna@example.org', pin: '123456' })
        await expectOpen(['/maintenance/winch', '/maintenance/winch/days/2026-11-20', '/operations', '/operations/checklist/w1/start',
            '/maintenance/defects', '/maintenance/logbook', '/maintenance/inventory', '/kiosk', '/achievements', '/help', '/help/operations/winch'])
        await expectRedirect(['/maintenance', '/maintenance/a1', '/maintenance/schedule', '/request/list'], '/maintenance/winch')
    })

    it('sends the winch operation to the tiles when the winch book is closed to the member', async () => {
        useKioskOperation().value = 'winch'
        ;(globalThis as any).__winchNoAccess = true
        await useUserStore().loginKiosk({ username: 'anna@example.org', pin: '123456' })
        await expectRedirect(['/maintenance/schedule', '/profile'], '/kiosk')
    })

    it('keeps the flight operation on checklists, defects and logbook', async () => {
        useKioskOperation().value = 'flight'
        await useUserStore().loginKiosk({ username: 'anna@example.org', pin: '123456' })
        await expectOpen(['/operations', '/operations/checklists/c1', '/maintenance/defects', '/maintenance/logbook', '/kiosk'])
        await expectRedirect(['/maintenance/winch', '/maintenance/winch/days/2026-11-20', '/maintenance', '/maintenance/schedule', '/maintenance/inventory'],
            '/operations')
    })

    it('keeps the workshop operation on the workshop areas', async () => {
        useKioskOperation().value = 'workshop'
        await useUserStore().loginKiosk({ username: 'anna@example.org', pin: '123456' })
        await expectOpen(['/maintenance/schedule', '/maintenance', '/maintenance/a1', '/maintenance/stocktaking', '/maintenance/defects',
            '/maintenance/logbook', '/maintenance/inventory'])
        await expectRedirect(['/maintenance/winch', '/operations', '/operations/checklist/a1/start', '/maintenance/templates'], '/maintenance/schedule')
    })

    it('leaves regular sessions alone whatever the device chose, but keeps them off the kiosk start page', async () => {
        useKioskOperation().value = 'flight'
        await useUserStore().login({ username: 'testadmin', password: 'password' })
        await run('/request/list')
        await run('/maintenance/templates')
        await run('/maintenance/winch')
        expect(mockNavigateTo).not.toHaveBeenCalled()

        await run('/kiosk')
        expect(mockNavigateTo).toHaveBeenCalledWith('/')
    })
})
