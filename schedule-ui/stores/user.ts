import { defineStore } from 'pinia'
import type { ClubModule } from '~/composables/useModules'
import type { OperationsAccess } from '~/types/flight-operations'

interface User {
    username: string
    id: string
    roles: string[]
    permissions?: string[]
    impersonator?: string | null
    // signed in through the kiosk mode (e-mail + PIN on a shared tablet): plain member, maintenance and operations only
    kiosk?: boolean
    // a super administrator working as the club of the session (also while working as one of its members)
    asClub?: boolean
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

    // what the club does not use is closed, whatever rights somebody holds (useClubsStore only within functions, it uses
    // this store as well)
    const uses = (...modules: ClubModule[]) => useClubsStore().uses(...modules)

    const isLoggedIn = computed(() => session !== null && session?.value?.token !== undefined)

    // The winch book is open to winch drivers (members with the service of the winch drivers) and winch book
    // administrators only. Being a winch driver depends on the member's services, so the backend decides
    // (GET /maintenance/winch/access): asked at every sign in and on start, kept on the device in between.
    const winchAccess = ref<boolean | null>(null)
    const canUseWinch = computed(() => !!winchAccess.value && uses('WINCH'))

    // The roles of the winch the member has themselves (same answer), administrators use the winch book without them.
    const winchRoles = ref<{ driver: boolean, instructor: boolean, student: boolean } | null>(null)

    // Flight directors and flight instructors are members with the services chosen for them in the operations settings,
    // like the winch drivers: the backend decides (GET /operations/access), asked and kept like the winch access.
    const operationsAccess = ref<OperationsAccess | null>(null)

    const isImpersonating = computed(() => !!user.value?.impersonator)
    const isKiosk = computed(() => !!user.value?.kiosk)
    const isAsClub = computed(() => !!user.value?.asClub)

    const hasRole = (...roles: string[]) => roles.some(role => user.value?.roles?.includes(role))
    const hasPermission = (permission: string) => !!user.value?.permissions?.includes(permission)
    // administrators hold every right
    const holds = (permission: string) => hasRole('ROLE_ADMIN') || hasPermission(permission)

    // Users are administrators or members; administrators hold every right, members the ones granted to them.
    const isAdmin = computed(() => hasRole('ROLE_ADMIN'))
    // platform wide role (bug list, clubs, super administrators); not above the administrators, it grants no rights in the club
    const isSuperAdmin = computed(() => !isKiosk.value && hasRole('ROLE_SUPER_ADMIN'))
    // signed in without a club (admin sign in of a super administrator who belongs to none): only the platform is there
    const isPlatformOnly = computed(() => isSuperAdmin.value && !hasRole('ROLE_USER', 'ROLE_ADMIN'))
    const canManageSchedule = computed(() => uses('SCHEDULE') && holds('PERMISSION_SCHEDULE_MANAGE'))
    // the services are also needed without service plans: they tell who drives the winch
    const canManageServices = computed(() => uses(...SERVICE_MODULES) && holds('PERMISSION_SCHEDULE_MANAGE'))
    const canManageAlarm = computed(() => uses('ALARM') && holds('PERMISSION_ALARM_MANAGE'))
    const canManageMaintenance = computed(() => uses(...EQUIPMENT_MODULES, 'INVENTORY') && holds('PERMISSION_MAINTENANCE_MANAGE'))
    // the member list (adding, importing): schedule administrators and "Mitglieder-Admins"
    const canManageMembers = computed(() => holds('PERMISSION_SCHEDULE_MANAGE') || holds('PERMISSION_MEMBER_MANAGE'))
    // "Betriebsadmin": approves operations checklists and reads their archive
    const canManageOperations = computed(() => uses('CHECKLISTS', 'WINCH') && holds('PERMISSION_OPERATIONS_MANAGE'))
    // flight directors and operations administrators run the flight operations of the day
    const canRunFlightOperations = computed(() => uses('CHECKLISTS', 'WINCH') && (canManageOperations.value || !!operationsAccess.value?.flightOperations))
    // flight instructors and operations administrators approve checklists and read their archive
    const canApproveChecklists = computed(() => uses('CHECKLISTS') && (canManageOperations.value || !!operationsAccess.value?.checklistApproval))
    // the checklists themselves are maintained by maintenance and operations administrators
    const canManageChecklists = computed(() => canManageMaintenance.value || canManageOperations.value)
    // aircraft and other equipment: the same administrators
    const canManageAircraft = computed(() => uses(...EQUIPMENT_MODULES) && canManageChecklists.value)
    // the winch book (settings, corrections of earlier days) is administered by maintenance and operations administrators
    const canManageWinch = computed(() => uses('WINCH') && canManageChecklists.value)
    // the winch training (roles instructor/student, overview): operations and member administrators, never in kiosk sessions
    const canManageWinchTraining = computed(() => !isKiosk.value && uses('WINCH')
        && (holds('PERMISSION_OPERATIONS_MANAGE') || holds('PERMISSION_MEMBER_MANAGE')))
    // "Veranstaltungs-Admin": the events with their attendance and votes, never in kiosk sessions
    const canManageEvents = computed(() => !isKiosk.value && uses('EVENTS') && holds('PERMISSION_EVENT_MANAGE'))
    // "Flugvorbereitungs-Admin": where the maps and data of the flight preparation come from, never in kiosk sessions
    const canManageFlightPreparation = computed(() => !isKiosk.value && uses('FLIGHT_PREPARATION') && holds('PERMISSION_FLIGHT_PREPARATION_MANAGE'))
    // The settings page has a tab for administrators and one per area with settings (never in kiosk sessions).
    const canSeeSettings = computed(() => !isKiosk.value && (isAdmin.value || canManageSchedule.value || canManageWinch.value || canManageOperations.value || canManageEvents.value || canManageFlightPreparation.value))
    // The statistics page is for the administrators of any area (never for kiosk sessions, see middleware/kiosk.global.ts).
    // The evaluations (tabs) follow the rights of the backend and the modules they are about.
    const statisticsAreas = computed(() => isKiosk.value || !uses('STATISTICS') ? [] : STATISTICS_AREAS.filter(area => ({
        operations: canManageOperations.value,
        maintenance: canManageMaintenance.value && uses('MAINTENANCE'),
        defects: canManageChecklists.value && uses('DEFECTS', 'INVENTORY'),
        alarm: canManageAlarm.value,
        schedule: canManageSchedule.value
    })[area]))
    const canSeeStatistics = computed(() => statisticsAreas.value.length > 0)

    /** Asks the backend whether the signed in user may use the winch book; false while signed out or on errors. */
    async function refreshWinchAccess() {
        if (!session.value?.token || !uses('WINCH')) {
            winchAccess.value = false
            winchRoles.value = null
            return false
        }
        const { data, error } = await useAPI<{ allowed: boolean, driver: boolean, instructor: boolean, student: boolean }>('/maintenance/winch/access', { method: 'GET' })
        winchAccess.value = !error?.value && !!data.value?.allowed
        winchRoles.value = error?.value || !data.value ? null : { driver: !!data.value.driver, instructor: !!data.value.instructor, student: !!data.value.student }
        if (import.meta.client) {
            localStorage.setItem('winchAccess', JSON.stringify(winchAccess.value))
            localStorage.setItem('winchRoles', JSON.stringify(winchRoles.value))
        }
        return winchAccess.value
    }

    /** Asks the backend what the signed in user may do in the operations; nothing while signed out or on errors. */
    async function refreshOperationsAccess() {
        if (!session.value?.token || !uses('CHECKLISTS', 'WINCH')) {
            operationsAccess.value = null
            return null
        }
        const { data, error } = await useAPI<OperationsAccess>('/operations/access', { method: 'GET' })
        operationsAccess.value = error?.value ? null : data.value ?? null
        if (import.meta.client) {
            localStorage.setItem('operationsAccess', JSON.stringify(operationsAccess.value))
        }
        return operationsAccess.value
    }

    async function storeAuthentication(data: User & Session) {
        user.value = {
            username: data.username,
            id: data.id,
            roles: data.roles,
            permissions: data.permissions ?? [],
            impersonator: data.impersonator ?? null,
            kiosk: !!data.kiosk,
            asClub: !!data.asClub
        }
        session.value = {
            token: data.token,
            type: data.type
        }

        if (import.meta.client) {
            localStorage.setItem('user', JSON.stringify(user.value))
            localStorage.setItem('session', JSON.stringify(session.value))
        }
        // the next sign in on this device is not the one of a club that was only looked after
        if (!data.asClub) {
            rememberClub(clubOfToken(data.token))
        }
        await useClubsStore().ensureProfile()
        await Promise.all([refreshWinchAccess(), refreshOperationsAccess()])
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

    /** Super administrators work as the club: its administrator for an hour, every access is logged. The caller starts the application anew. */
    async function enterClub(id: string) {
        const response = await useAPI<User & Session>(`/platform/tenants/${id}/impersonate`, { method: 'POST' })

        if (response.error?.value) {
            throw new Error('Could not work as the club')
        }

        await storeAuthentication(response.data.value as User & Session)
    }

    /** Back to the platform, also from working as a member of the club. The caller starts the application anew. */
    async function leaveClub() {
        const response = await useAPI<User & Session>('/platform/impersonation/stop', { method: 'POST' })

        if (response.error?.value) {
            throw new Error('Could not leave the club')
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
            const storedWinchRoles = localStorage.getItem('winchRoles')
            if (storedWinchRoles) {
                winchRoles.value = JSON.parse(storedWinchRoles)
            }
            const storedOperationsAccess = localStorage.getItem('operationsAccess')
            if (storedOperationsAccess) {
                operationsAccess.value = JSON.parse(storedOperationsAccess)
            }
        }
    }

    async function logout() {
        // clear localstorage
        localStorage.removeItem('user')
        localStorage.removeItem('session')
        localStorage.removeItem('winchAccess')
        localStorage.removeItem('winchRoles')
        localStorage.removeItem('operationsAccess')
        user.value = null
        session.value = null
        winchAccess.value = null
        winchRoles.value = null
        operationsAccess.value = null
    }

    return { user, session, isLoggedIn, isImpersonating, isKiosk, isAsClub, isAdmin, isSuperAdmin, isPlatformOnly, canManageSchedule, canManageServices, canManageMembers, canManageAlarm, canManageMaintenance, canManageOperations, canRunFlightOperations, canApproveChecklists, canManageChecklists, canManageAircraft, canManageWinch, canManageWinchTraining, canManageEvents, canManageFlightPreparation, canSeeSettings, canSeeStatistics, statisticsAreas, winchAccess, winchRoles, canUseWinch, refreshWinchAccess, operationsAccess, refreshOperationsAccess, hasRole, hasPermission, login, switchClub, loginKiosk, loginAdmin, setupAdminAccess, impersonate, stopImpersonation, enterClub, leaveClub, logout, validate }
})