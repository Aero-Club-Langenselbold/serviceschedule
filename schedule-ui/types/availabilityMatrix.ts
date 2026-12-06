import type { DefaultAvailability } from './participant'

/** The availability matrix of a plan (GET /plan/availabilities/{planId}): only members with at least one service. */
export type AvailabilityMatrix = {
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
