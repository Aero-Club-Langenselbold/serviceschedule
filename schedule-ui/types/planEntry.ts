import type { Participant } from './participant'
import type { Service } from './service'

type PlanEntry = {
    id: string
    date: Date
    startTime: Date
    endTime: Date
    service: Service
    /** null once the participant was removed, participantName keeps the name then */
    participant: Participant | null
    participantName?: string | null
}

export type { PlanEntry }

