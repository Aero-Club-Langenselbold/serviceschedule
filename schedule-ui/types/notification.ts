import type { DefectStatus, Person } from '~/types/maintenance'
import type { ChecklistKind, ChecklistStatus } from '~/types/operations'

type NotificationType = 'DEFECT_ASSIGNED' | 'DEFECT_REPORTED' | 'CHECKLIST_SUBMITTED' | 'REQUEST_CREATED' | 'REQUEST_STATUS_CHANGED'
    | 'EVENT_PUBLISHED' | 'EVENT_POLL_OPENED' | 'EVENT_DELETION_DUE' | 'EVENT_PROTOCOL_MISSING' | 'EVENT_NOT_ENDED'
    | 'EVENT_INVITED' | 'EVENT_ORGANIZER_ADDED' | 'EVENT_CANCELLED' | 'EVENT_TASK_ASSIGNED'
    | 'FLIGHT_DATA_MISSING'

type RequestStatus = 'OPEN' | 'IN_PROGRESS' | 'CLOSED' | 'REJECTED'

type UserNotification = {
    id: string
    type: NotificationType
    createdAt: string
    read: boolean
    actor: Person | null
    defect: { id: string, title: string, aircraftId: string, aircraftLabel: string, status: DefectStatus } | null
    checklist?: { id: string, aircraftId: string, registration: string, kind: ChecklistKind, date: string, status: ChecklistStatus } | null
    /** A bug report or feature request; status: for REQUEST_STATUS_CHANGED the status it was set to. */
    request?: { id: string, headline: string, type: 'BUG' | 'FEATURE', status: RequestStatus } | null
    /** For EVENT_*; question: only for an opened poll, task: only for an assigned one. */
    event?: { id: string, name: string, startsAt: string, question: string | null, task?: { id: string, title: string } | null } | null
}

type Notifications = {
    unreadCount: number
    items: UserNotification[]
}

export type { NotificationType, UserNotification, Notifications }
