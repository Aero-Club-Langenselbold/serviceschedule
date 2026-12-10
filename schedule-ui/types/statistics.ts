import type { Person } from '~/types/maintenance'

/** Responses of /statistics/*, see StatisticsDtos in the backend. Counts are keyed by dimension id or enum name. */
export type Counts = Record<string, number>

export type StatisticsRef = { id: string, name: string, active: boolean }
export type MonthRow = { month: string, counts: Counts }
export type PersonCount = { person: Person, count: number }

export type WinchStatistics = {
    from: string, to: string, days: number, launches: number, incidentTypes: StatisticsRef[], incidents: Counts,
    /** retiredOn: the day the rope was retired, null while in use. */
    ropes: { rope: StatisticsRef, days: number, launches: number, incidents: Counts, retiredOn: string | null }[],
    drivers: { driver: Person, days: number, launches: number, incidents: Counts }[],
    months: { month: string, days: number, launches: number, incidents: Counts }[]
    /** Retired ropes used in the period, with their totals over their whole life as kept at the retirement. */
    retiredRopes: WinchRetiredRope[]
}

/** usedFrom null: unknown; incidents by type, typeId null when the type was deleted (its name is kept). */
export type WinchRetiredRope = {
    id: string, name: string, usedFrom: string | null, usedTo: string, days: number, launches: number,
    incidents: { typeId: string | null, typeName: string, incidents: number }[],
    comment: string | null, retiredBy: Person | null, retiredAt: string
}

export type ChecklistStatistics = {
    from: string, to: string, total: number, completed: number, approved: number, inProgress: number, averageApprovalHours: number | null,
    aircraft: { aircraftId: string, label: string, startCompleted: number, endCompleted: number, total: number, notOkItems: number }[],
    people: { person: Person, started: number, submitted: number, checkedItems: number, approved: number }[],
    notOkItems: { aircraftId: string, label: string, text: string, count: number }[],
    months: MonthRow[]
}

export type WorkshopVisitRow = {
    id: string, aircraftId: string, label: string, startDate: string, endDate: string, plannedDays: number,
    actualStart: string | null, actualEnd: string | null, actualDays: number | null, taskCount: number, doneCount: number
}

export type MaintenanceStatistics = {
    from: string, to: string,
    totals: { visits: number, workshopDays: number, averagePlannedDays: number | null, averageActualDays: number | null, tasksDone: number,
        averageTaskHours: number | null, logbookRepairs: number, logbookMaintenance: number },
    aircraft: { aircraftId: string, label: string, visits: number, workshopDays: number, averagePlannedDays: number | null,
        averageActualDays: number | null, tasksDone: number, averageTaskHours: number | null, logbookRepairs: number, logbookMaintenance: number }[],
    visits: WorkshopVisitRow[], taskPeople: PersonCount[], logbookPeople: PersonCount[], months: MonthRow[]
}

export type DefectStatistics = {
    from: string, to: string, reported: number, resolved: number, rejected: number, signed: number, openNow: number,
    averageResolutionHours: number | null, averageSignOffHours: number | null, reportedByPriority: Counts,
    resolutionHoursByPriority: Record<string, number | null>,
    aircraft: { aircraftId: string, label: string, reported: number, resolved: number, openNow: number, averageResolutionHours: number | null }[],
    months: MonthRow[], openAges: Counts,
    oldestOpen: { id: string, aircraftId: string, label: string, title: string, priority: string, status: string, reportedAt: string, ageDays: number }[],
    reporters: PersonCount[], resolvers: PersonCount[]
}

export type InventoryStatistics = {
    from: string, to: string, items: number, byStatus: Counts,
    shortages: { id: string, name: string, kind: string, counting: 'COUNT' | 'LEVEL', quantity: number, minQuantity: number | null, unit: string | null, status: string }[],
    consumption: { id: string, name: string, unit: string | null, consumed: number, consumedBooked: number, restocked: number }[],
    counters: PersonCount[], months: MonthRow[]
}

export type AlarmStatistics = {
    from: string, to: string, keyEvents: number, keyEventsByStatus: Counts, armings: number, disarmings: number, alarms: number,
    sabotages: number, faults: number, armedHours: number | null, zoneAlarms: Counts, months: MonthRow[],
    /** weekday (0 = Monday) × hour */
    activity: number[][],
    keys: { key: string, total: number, byStatus: Counts, lastUsed: string | null }[]
}

export type ScheduleParticipantRow = {
    id: string | null, name: string | null, active: boolean, removed: boolean, total: number, services: Counts,
    first: string | null, last: string | null, availabilities: number, deviation: number | null
}

export type SchedulePlanOption = { id: string, name: string, published: boolean, from: string | null, to: string | null }

/** Across all plans of the period (planId null) or of one plan (from/to = the plan's range). */
export type ScheduleStatistics = {
    from: string, to: string, publishedOnly: boolean, planId: string | null, services: StatisticsRef[], entries: number, activeParticipants: number,
    averagePerActiveParticipant: number | null, participants: ScheduleParticipantRow[],
    plans: { id: string, name: string, published: boolean, serviceDays: number, required: number, assigned: number, missing: number }[],
    planOptions: SchedulePlanOption[]
}

export type StatisticsPeriod = { from: string, to: string }

/** A chart series; `color` is the slot of the categorical palette (1–8), fixed per entity. */
export type ChartSeries = { label: string, data: number[], color: number }
