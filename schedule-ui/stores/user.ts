import { defineStore } from 'pinia'

interface User {
    username: string
    id: string
    roles: string[]
    permissions?: string[]
    impersonator?: string | null
    // signed in through the kiosk mode (e-mail + PIN on a shared tablet): plain member, maintenance and operations only
    kiosk?: boolean
}

interface Session {
    token: string
    type: string
}

/** A club to choose after the local sign in of an account that belongs to several. */
export interface ClubChoice {
    id: string
    name: string
    shortName: string
}

export class KioskLoginError extends Error {
    constructor(readonly reason: 'invalid' | 'locked') {
        super(`Kiosk login failed: ${reason}`)
    }
}

/**
 * Thrown by login; 'noParticipant' when the Vereinsflieger account is not linked to a participant (403), 'unavailable'
 * when the Vereinsflieger sign in is not set up completely (503: no security question, unreadable API key).
 */
export class LoginError extends Error {
    constructor(readonly reason: 'invalid' | 'noParticipant' | 'unavailable') {
        super(`Login failed: ${reason}`)
    }
}

/**
 * Thrown by loginAdmin: 'invalid' for every refusal (the backend never says why), 'locked' after too many failed attempts,
 * 'unavailable' without encryption key (the codes cannot be checked) or when the backend cannot be reached.
 */
export class AdminLoginError extends Error {
    constructor(readonly reason: 'invalid' | 'locked' | 'unavailable') {
        super(`Admin login failed: ${reason}`)
    }
}

export const useUserStore = defineStore('user', () => {
    const user = ref<User | null>(null)
    const session = ref<Session | null>(null)

    const isLoggedIn = computed(() => session !== null && session?.value?.token !== undefined)

    // The winch book is open to winch drivers (members with the service of the winch drivers) and winch book
    // administrators only. Being a winch driver depends on the member's services, so the backend decides
    // (GET /maintenance/winch/access): asked at every sign in and on start, kept on the device in between.
    const winchAccess = ref<boolean | null>(null)
    const canUseWinch = computed(() => !!winchAccess.value)

    const isImpersonating = computed(() => !!user.value?.impersonator)
    const isKiosk = computed(() => !!user.value?.kiosk)

    const hasRole = (...roles: string[]) => roles.some(role => user.value?.roles?.includes(role))
    const hasPermission = (permission: string) => !!user.value?.permissions?.includes(permission)

    // Users are administrators or members; administrators hold every right, members the ones granted to them.
    const isAdmin = computed(() => hasRole('ROLE_ADMIN'))
    // platform wide role (bug list, clubs, super administrators); not above the administrators, it grants no rights in the club
    const isSuperAdmin = computed(() => !isKiosk.value && hasRole('ROLE_SUPER_ADMIN'))
    // signed in without a club (admin sign in of a super administrator who belongs to none): only the platform is there
    const isPlatformOnly = computed(() => isSuperAdmin.value && !hasRole('ROLE_USER', 'ROLE_ADMIN'))
    const canManageSchedule = computed(() => isAdmin.value || hasPermission('PERMISSION_SCHEDULE_MANAGE'))
    const canManageAlarm = computed(() => isAdmin.value || hasPermission('PERMISSION_ALARM_MANAGE'))
    const canManageMaintenance = computed(() => isAdmin.value || hasPermission('PERMISSION_MAINTENANCE_MANAGE'))
    // the member list (adding, importing): schedule administrators and "Mitglieder-Admins"
    const canManageMembers = computed(() => canManageSchedule.value || hasPermission('PERMISSION_MEMBER_MANAGE'))
    // "Betriebsadmin": approves operations checklists and reads their archive
    const canManageOperations = computed(() => isAdmin.value || hasPermission('PERMISSION_OPERATIONS_MANAGE'))
    // the checklists themselves are maintained by maintenance and operations administrators
    const canManageChecklists = computed(() => canManageMaintenance.value || canManageOperations.value)
    // the winch book (settings, corrections of earlier days) is administered by maintenance and operations administrators
    const canManageWinch = computed(() => canManageMaintenance.value || canManageOperations.value)
    // the winch training (roles instructor/student, overview): operations and member administrators, never in kiosk sessions
    const canManageWinchTraining = computed(() => !isKiosk.value
        && (isAdmin.value || hasPermission('PERMISSION_OPERATIONS_MANAGE') || hasPermission('PERMISSION_MEMBER_MANAGE')))
    // The settings page has a tab for administrators, one for the service plans and one for the winch book (never in
    // kiosk sessions).
    const canSeeSettings = computed(() => !isKiosk.value && (isAdmin.value || canManageSchedule.value || canManageWinch.value))
    // The statistics page is for the administrators of any area (never for kiosk sessions, see middleware/kiosk.global.ts).
    const canSeeStatistics = computed(() => !isKiosk.value
        && (canManageSchedule.value || canManageAlarm.value || canManageMaintenance.value || canManageOperations.value))

    /** Asks the backend whether the signed in user may use the winch book; false while signed out or on errors. */
    async function refreshWinchAccess() {
        if (!session.value?.token) {
            winchAccess.value = false
            return false
        }
        const { data, error } = await useAPI<{ allowed: boolean }>('/maintenance/winch/access', { method: 'GET' })
        winchAccess.value = !error?.value && !!data.value?.allowed
        if (import.meta.client) {
            localStorage.setItem('winchAccess', JSON.stringify(winchAccess.value))
        }
        return winchAccess.value
    }

    async function storeAuthentication(data: User & Session) {
        user.value = {
            username: data.username,
            id: data.id,
            roles: data.roles,
            permissions: data.permissions ?? [],
            impersonator: data.impersonator ?? null,
            kiosk: !!data.kiosk
        }
        session.value = {
            token: data.token,
            type: data.type
        }

        if (import.meta.client) {
            localStorage.setItem('user', JSON.stringify(user.value))
            localStorage.setItem('session', JSON.stringify(session.value))
        }
        rememberClub(clubOfToken(data.token))
        await refreshWinchAccess()
    }

    /**
     * Signs in to the club, or without one to the only one of the account. An account of several clubs is not signed in
     * yet then: the clubs to choose from come back, the sign in is repeated with one of them.
     */
    async function login(credentials: { username: string | number, password: string | number}, club?: string): Promise<ClubChoice[] | null> {
        const response = await useAPI<User & Session & { tenants?: ClubChoice[] }>('/auth/signin', { method: 'POST', body: credentials, ...clubQuery(club) })

        if (response.error?.value) {
            const status = response.error.value.statusCode
            throw new LoginError(status === 403 ? 'noParticipant' : status === 503 ? 'unavailable' : 'invalid')
        }
        if (response.data.value?.tenants) {
            return response.data.value.tenants
        }

        await storeAuthentication(response.data.value as User & Session)
        return null
    }

    /** Changes the club of the session, keeping the sign in; the caller starts the application anew, nothing of the former club may stay. */
    async function switchClub(id: string) {
        const response = await useAPI(`/auth/switch-tenant/${id}`, { method: 'POST' })

        if (response.error?.value) {
            throw new Error('Could not change the club')
        }

        await storeAuthentication(response.data.value as User & Session)
    }

    // Kiosk sign in with e-mail address and PIN. Throws KioskLoginError with 'locked' after too many failed attempts.
    async function loginKiosk(credentials: { username: string, pin: string }, club?: string) {
        const response = await useAPI('/auth/kiosk/signin', { method: 'POST', body: credentials, ...clubQuery(club) })

        if (response.error?.value) {
            throw new KioskLoginError(response.error.value.statusCode === 429 ? 'locked' : 'invalid')
        }

        await storeAuthentication(response.data.value as User & Session)
    }

    // Admin sign in: local password and one-time code, never through Vereinsflieger.
    async function loginAdmin(credentials: { username: string, password: string, totp: string, invitation?: string }, club?: string) {
        const response = await useAPI('/auth/admin/signin', { method: 'POST', body: credentials, ...clubQuery(club) })

        if (response.error?.value) {
            const status = response.error.value.statusCode
            throw new AdminLoginError(status === 400 || status === 401 ? 'invalid' : status === 429 ? 'locked' : 'unavailable')
        }

        await storeAuthentication(response.data.value as User & Session)
    }

    /** Sets up the admin access through a one-time link and signs in; returns the status code of a refusal, null on success. */
    async function setupAdminAccess(request: { token: string, password: string, enrolment: string, totp: string }): Promise<number | null> {
        const response = await useAPI('/auth/admin/setup', { method: 'POST', body: request })

        if (response.error?.value) {
            return response.error.value.statusCode ?? 0
        }

        await storeAuthentication(response.data.value as User & Session)
        return null
    }

    async function impersonate(id: string) {
        const response = await useAPI(`/user/${id}/impersonate`, { method: 'POST' })

        if (response.error?.value) {
            throw new Error('Impersonation failed')
        }

        await storeAuthentication(response.data.value as User & Session)
    }

    async function stopImpersonation() {
        const response = await useAPI('/user/impersonation/stop', { method: 'POST' })

        if (response.error?.value) {
            throw new Error('Could not leave impersonation')
        }

        await storeAuthentication(response.data.value as User & Session)
    }

    async function validate() {
        if (import.meta.client) {
            const storedUser = localStorage.getItem('user')
            const storedSession = localStorage.getItem('session')
            if (storedUser) {
                user.value = JSON.parse(storedUser)
            }
            if (storedSession) {
                session.value = JSON.parse(storedSession)
            }
            const storedWinchAccess = localStorage.getItem('winchAccess')
            if (storedWinchAccess) {
                winchAccess.value = JSON.parse(storedWinchAccess) === true
            }
        }
    }

    async function logout() {
        // clear localstorage
        localStorage.removeItem('user')
        localStorage.removeItem('session')
        localStorage.removeItem('winchAccess')
        user.value = null
        session.value = null
        winchAccess.value = null
    }

    return { user, session, isLoggedIn, isImpersonating, isKiosk, isAdmin, isSuperAdmin, isPlatformOnly, canManageSchedule, canManageMembers, canManageAlarm, canManageMaintenance, canManageOperations, canManageChecklists, canManageWinch, canManageWinchTraining, canSeeSettings, canSeeStatistics, winchAccess, canUseWinch, refreshWinchAccess, hasRole, hasPermission, login, switchClub, loginKiosk, loginAdmin, setupAdminAccess, impersonate, stopImpersonation, logout, validate }
})