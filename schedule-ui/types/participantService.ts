import type { Participant } from './participant'
import type { Service } from './service'

/**
 * A service of a member with the number of services of this kind per plan: `minAssignments`–`maxAssignments`
 * (0–99, `maxAssignments` `null` = no limit). 0/0 = only on request: the generation assigns it only on the dates the
 * member asked for it. The maximum also limits requests (except 0/0).
 */
type ParticipantService = {
    participant: Participant | null
    service: Service
    minAssignments: number
    maxAssignments: number | null
}

export type { ParticipantService }
