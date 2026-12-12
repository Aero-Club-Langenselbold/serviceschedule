import type { Participant } from './participant'
import type { Service } from './service'

type PlanEntry = {
    id: string
    /** yyyy-MM-dd */
    date: string
    /** Local wall clock times without zone (yyyy-MM-ddTHH:mm:ss). */
    startTime: string
    endTime: string
    service: Service
    /** null once the participant was removed, participantName keeps the name then */
    participant: Participant | null
    participantName?: string | null
}

export type { PlanEntry }

