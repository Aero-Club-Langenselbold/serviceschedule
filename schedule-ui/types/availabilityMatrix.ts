import type { DefaultAvailability } from './participant'

/** The availability matrix of a plan (GET /plan/availabilities/{planId}): only members with at least one service. */
export type AvailabilityMatrix = {
    /** the plan is closed: the answers can only be read */
    closed: boolean
    dates: string[]
    participants: {
        id: string
        firstname: string
        lastname: string
        serviceIds: string[]
        defaultAvailability: DefaultAvailability
    }[]
    availabilities: {
        participantId: string
        date: string
        requestedServiceId: string | null
    }[]
}
