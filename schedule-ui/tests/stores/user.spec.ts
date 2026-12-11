import { afterEach, beforeEach, describe, expect, it } from 'vitest'

describe('User Store', () => {
    let userStore: ReturnType<typeof useUserStore>

    beforeEach(() => {
        userStore = useUserStore()
    })

    beforeEach(async () => {
        await userStore.logout()
    })

    it('starts with no user and no session', () => {
        expect(userStore.user).toBeNull()
        expect(userStore.session).toBeNull()
    })

    it('isLoggedIn is false when not authenticated', () => {
        expect(userStore.isLoggedIn).toBe(false)
    })

    it('login sets user data', async () => {
        await userStore.login({ username: 'testuser', password: 'password' })
        expect(userStore.user).not.toBeNull()
        expect(userStore.user?.username).toBe('testuser')
        expect(userStore.user?.id).toBe('1')
    })

    it('login sets session token', async () => {
        await userStore.login({ username: 'testuser', password: 'password' })
        expect(userStore.session?.token).toBe('testtoken')
        expect(userStore.session?.type).toBe('Bearer')
    })

    it('isLoggedIn is true after successful login', async () => {
        await userStore.login({ username: 'testuser', password: 'password' })
        expect(userStore.isLoggedIn).toBe(true)
    })

    it('regular user has ROLE_USER', async () => {
        await userStore.login({ username: 'testuser', password: 'password' })
        expect(userStore.user?.roles).toContain('ROLE_USER')
        expect(userStore.user?.roles).not.toContain('ROLE_ADMIN')
    })

    it('admin user has ROLE_ADMIN', async () => {
        await userStore.login({ username: 'testadmin', password: 'password' })
        expect(userStore.user?.roles).toContain('ROLE_ADMIN')
    })

    it('a member with a right keeps the user role and gets no further role', async () => {
        await userStore.login({ username: 'testscheduleadmin', password: 'password' })
        expect(userStore.user?.roles).toEqual(['ROLE_USER'])
        expect(userStore.canManageSchedule).toBe(true)
        expect(userStore.canManageMaintenance).toBe(false)
    })

    it('administrators hold every right', async () => {
        await userStore.login({ username: 'testadmin', password: 'password' })
        expect(userStore.isAdmin).toBe(true)
        expect(userStore.canManageSchedule).toBe(true)
        expect(userStore.canManageAlarm).toBe(true)
        expect(userStore.canManageMaintenance).toBe(true)
        expect(userStore.canManageOperations).toBe(true)
        expect(userStore.canManageChecklists).toBe(true)
    })

    it('super administrators are recognised, the platform role alone grants nothing in the club', async () => {
        await userStore.login({ username: 'testadmin', password: 'password' })
        expect(userStore.isSuperAdmin).toBe(false)

        await userStore.login({ username: 'testsuperadmin', password: 'password' })
        expect(userStore.isSuperAdmin).toBe(true)
        expect(userStore.isAdmin).toBe(true)

        await userStore.login({ username: 'testplatformadmin', password: 'password' })
        expect(userStore.isSuperAdmin).toBe(true)
        expect(userStore.isAdmin).toBe(false)
        expect(userStore.canManageSchedule).toBe(false)
        expect(userStore.canSeeSettings).toBe(false)
    })

    it('operations admins approve checklists, maintenance admins only maintain them', async () => {
        await userStore.login({ username: 'testoperationsadmin', password: 'password' })
        expect(userStore.canManageOperations).toBe(true)
        expect(userStore.canManageChecklists).toBe(true)
        expect(userStore.canManageMaintenance).toBe(false)

        await userStore.login({ username: 'testmaintenanceadmin', password: 'password' })
        expect(userStore.canManageOperations).toBe(false)
        expect(userStore.canManageChecklists).toBe(true)

        await userStore.login({ username: 'testuser', password: 'password' })
        expect(userStore.canManageOperations).toBe(false)
        expect(userStore.canManageChecklists).toBe(false)
    })

    it('the member list is for schedule administrators and member administrators', async () => {
        await userStore.login({ username: 'testmemberadmin', password: 'password' })
        expect(userStore.canManageMembers).toBe(true)
        expect(userStore.canManageSchedule).toBe(false)

        await userStore.login({ username: 'testscheduleadmin', password: 'password' })
        expect(userStore.canManageMembers).toBe(true)

        await userStore.login({ username: 'testadmin', password: 'password' })
        expect(userStore.canManageMembers).toBe(true)

        for (const username of ['testuser', 'testalarmadmin', 'testoperationsadmin']) {
            await userStore.login({ username, password: 'password' })
            expect(userStore.canManageMembers).toBe(false)
        }
    })

    it('logout clears user state', async () => {
        await userStore.login({ username: 'testuser', password: 'password' })
        await userStore.logout()
        expect(userStore.user).toBeNull()
        expect(userStore.session).toBeNull()
    })

    it('isLoggedIn is false after logout', async () => {
        await userStore.login({ username: 'testuser', password: 'password' })
        await userStore.logout()
        expect(userStore.isLoggedIn).toBe(false)
    })

    it('stores the rights of a user', async () => {
        await userStore.login({ username: 'testdelegate', password: 'password' })
        expect(userStore.user?.permissions).toEqual(['PERMISSION_SCHEDULE_MANAGE', 'PERMISSION_ALARM_MANAGE'])
        expect(userStore.hasPermission('PERMISSION_ALARM_MANAGE')).toBe(true)
    })

    it('rights unlock a module without a matching role', async () => {
        await userStore.login({ username: 'testuser', password: 'password' })
        expect(userStore.canManageSchedule).toBe(false)
        expect(userStore.canManageAlarm).toBe(false)

        await userStore.login({ username: 'testdelegate', password: 'password' })
        expect(userStore.canManageSchedule).toBe(true)
        expect(userStore.canManageAlarm).toBe(true)
    })

    it('roles keep unlocking their module', async () => {
        await userStore.login({ username: 'testscheduleadmin', password: 'password' })
        expect(userStore.canManageSchedule).toBe(true)
        expect(userStore.canManageAlarm).toBe(false)

        await userStore.login({ username: 'testadmin', password: 'password' })
        expect(userStore.canManageSchedule).toBe(true)
        expect(userStore.canManageAlarm).toBe(true)
    })

    it('handles sessions stored before rights existed', async () => {
        await userStore.login({ username: 'testuser', password: 'password' })
        userStore.user = { id: '1', username: 'testuser', roles: ['ROLE_USER'] }
        expect(userStore.hasPermission('PERMISSION_ALARM_MANAGE')).toBe(false)
        expect(userStore.canManageAlarm).toBe(false)
    })

    it('impersonate replaces the session and survives a reload', async () => {
        await userStore.login({ username: 'testadmin', password: 'password' })
        expect(userStore.isImpersonating).toBe(false)

        await userStore.impersonate('u1')
        expect(userStore.isImpersonating).toBe(true)
        expect(userStore.user?.username).toBe('impersonated')
        expect(userStore.user?.impersonator).toBe('testadmin')
        expect(userStore.user?.roles).not.toContain('ROLE_ADMIN')
        expect(userStore.session?.token).toBe('impersonationtoken')

        userStore.user = null
        await userStore.validate()
        expect(userStore.isImpersonating).toBe(true)
    })

    it('stopImpersonation returns to the administrator', async () => {
        await userStore.login({ username: 'testadmin', password: 'password' })
        await userStore.impersonate('u1')

        await userStore.stopImpersonation()
        expect(userStore.isImpersonating).toBe(false)
        expect(userStore.user?.username).toBe('testadmin')
        expect(userStore.user?.roles).toContain('ROLE_ADMIN')
        expect(userStore.session?.token).toBe('admintoken')
    })

    it('a failed impersonation keeps the current session', async () => {
        await userStore.login({ username: 'testadmin', password: 'password' })

        await expect(userStore.impersonate('failing')).rejects.toThrow()
        expect(userStore.user?.username).toBe('testadmin')
        expect(userStore.session?.token).toBe('testtoken')
    })

    it('validate restores user from localStorage', async () => {
        await userStore.login({ username: 'testuser', password: 'password' })
        // Simulate a new store instance by manually clearing in-memory state
        userStore.user = null
        userStore.session = null

        await userStore.validate()
        expect(userStore.user?.username).toBe('testuser')
        expect(userStore.session?.token).toBe('testtoken')
    })

    it('the maintenance module is unlocked by its role, its right or the administrator role', async () => {
        await userStore.login({ username: 'testuser', password: 'password' })
        expect(userStore.canManageMaintenance).toBe(false)

        await userStore.login({ username: 'testmaintenanceadmin', password: 'password' })
        expect(userStore.canManageMaintenance).toBe(true)
        expect(userStore.canManageSchedule).toBe(false)

        await userStore.login({ username: 'testmaintenancedelegate', password: 'password' })
        expect(userStore.canManageMaintenance).toBe(true)

        await userStore.login({ username: 'testadmin', password: 'password' })
        expect(userStore.canManageMaintenance).toBe(true)
    })
})

describe('User Store kiosk mode', () => {
    beforeEach(async () => {
        await useUserStore().logout()
    })

    it('signs in with e-mail and PIN as a plain member in kiosk mode', async () => {
        const userStore = useUserStore()
        await userStore.loginKiosk({ username: 'anna@example.org', pin: '123456' })
        expect(userStore.isKiosk).toBe(true)
        expect(userStore.isLoggedIn).toBe(true)
        expect(userStore.session?.token).toBe('kiosktoken')
        expect(userStore.isAdmin).toBe(false)
        expect(userStore.canManageMaintenance).toBe(false)
        expect(JSON.parse(localStorage.getItem('user')!).kiosk).toBe(true)
    })

    it('rejects wrong PINs and reports locked accounts', async () => {
        const userStore = useUserStore()
        const { KioskLoginError } = await import('~/stores/user')
        await expect(userStore.loginKiosk({ username: 'anna@example.org', pin: '000000' })).rejects.toMatchObject({ reason: 'invalid' })
        await expect(userStore.loginKiosk({ username: 'anna@example.org', pin: '999999' })).rejects.toBeInstanceOf(KioskLoginError)
        await expect(userStore.loginKiosk({ username: 'anna@example.org', pin: '999999' })).rejects.toMatchObject({ reason: 'locked' })
        expect(userStore.isLoggedIn).toBe(false)
    })

    it('regular sign ins and logging out end the kiosk mode', async () => {
        const userStore = useUserStore()
        await userStore.login({ username: 'testuser', password: 'password' })
        expect(userStore.isKiosk).toBe(false)

        await userStore.loginKiosk({ username: 'anna@example.org', pin: '123456' })
        await userStore.logout()
        expect(userStore.isKiosk).toBe(false)
    })

    describe('winch book access', () => {
        let userStore: ReturnType<typeof useUserStore>

        beforeEach(async () => {
            userStore = useUserStore()
            await userStore.logout()
        })

        afterEach(() => {
            delete (globalThis as any).__winchNoAccess
        })

        it('is asked at every sign in', async () => {
            expect(userStore.canUseWinch).toBe(false)
            await userStore.login({ username: 'testuser', password: 'password' })
            expect(userStore.canUseWinch).toBe(true)
            ;(globalThis as any).__winchNoAccess = true
            await userStore.loginKiosk({ username: 'anna@example.org', pin: '123456' })
            expect(userStore.canUseWinch).toBe(false)
        })

        it('is kept on the device until the sign out', async () => {
            await userStore.login({ username: 'testuser', password: 'password' })
            expect(localStorage.getItem('winchAccess')).toBe('true')
            userStore.winchAccess = null
            await userStore.validate()
            expect(userStore.canUseWinch).toBe(true)

            await userStore.logout()
            expect(userStore.canUseWinch).toBe(false)
            expect(localStorage.getItem('winchAccess')).toBeNull()
        })

        it('is closed while signed out', async () => {
            expect(await userStore.refreshWinchAccess()).toBe(false)
        })
    })
})
