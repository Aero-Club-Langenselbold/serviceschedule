/**
 * A member status and what it means for the service plans (GET /settings/member-statuses): configured ones are kept in
 * the settings, the others are only statuses members have (they add nothing and default to "I cannot").
 */
export type MemberStatus = {
    id: string | null
    name: string
    // members with this status get the services of the import
    addToSchedule: boolean
    // default answer "I can" (else "I cannot")
    defaultAvailable: boolean
    configured: boolean
    // number of members having it
    members: number
}
