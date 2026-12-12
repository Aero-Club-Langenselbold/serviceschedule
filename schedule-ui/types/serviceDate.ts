import type { Plan } from './plan'
import type { Service } from './service'

type ServiceDate = {
    id: string
    /** yyyy-MM-dd */
    date: string
    mandatoryAssignees: number
    startTime: string
    endTime: string
    service: Service
    plan: Plan
}

export type { ServiceDate }
