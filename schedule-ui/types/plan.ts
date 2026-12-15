import type { PlanEntry } from './planEntry'
import type { ServiceDate } from './serviceDate'

type Plan = {
    id: string
    name: string
    description: string
    /** First and last day (yyyy-MM-dd), both included. */
    dateFrom: string | null
    dateUntil: string | null
    published: boolean
    /** closed for good: nothing about the plan can be changed any more; set by POST /plan/close/{id} only */
    closed: boolean
    entries: PlanEntry[]
    serviceDates: ServiceDate[]
}

/** One service of the signed in user (GET /plan/mine), times are local times without zone. */
type PersonalService = {
    id: string
    planId: string
    planName: string
    serviceName: string
    startTime: string
    endTime: string
    colleagues: string[]
}

export type { Plan, PersonalService }

/** A service of a plan with fewer people than required (GET /plan/unfilled/{id}); date as ISO day, times as HH:mm:ss. */
type UnfilledServiceDate = {
    date: string
    serviceId: string
    servicename: string
    startTime: string
    endTime: string
    required: number
    assigned: number
}

export type { UnfilledServiceDate }

/** Comment of a schedule administrator on one day of a plan (GET/PUT /plan/{id}/day-comments), date as ISO day. */
type DayComment = {
    date: string
    comment: string
}

export type { DayComment }
