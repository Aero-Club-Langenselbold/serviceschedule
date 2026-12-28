import type { AircraftManual, DefectStatus, EquipmentCategory, Person } from '~/types/maintenance'

type ChecklistKind = 'START' | 'END'
type ChecklistStatus = 'IN_PROGRESS' | 'SUBMITTED' | 'APPROVED' | 'COMPLETED'
type ChecklistItemResult = 'OK' | 'NOT_OK'

type ChecklistTemplate = {
    id: string
    aircraftId: string
    kind: ChecklistKind
    items: string[]
    /** false: a checklist is COMPLETED once a member confirms it, no operations administrator approves it */
    approvalRequired: boolean
    updatedAt: string
}

type ChecklistSummary = {
    id: string
    aircraftId: string
    registration: string
    aircraftType: string
    kind: ChecklistKind
    /** YYYY-MM-DD */
    date: string
    status: ChecklistStatus
    approvalRequired: boolean
    /** the initial recorder */
    createdBy: Person | null
    createdAt: string
    submittedBy: Person | null
    submittedAt: string | null
    /** the flight instructor it was assigned to when it was confirmed; null: everybody who approves */
    instructor: Person | null
    approvedBy: Person | null
    approvedAt: string | null
    itemCount: number
    checkedCount: number
    notOkCount: number
}

type ChecklistPoint = {
    id: string
    position: number
    text: string
    result: ChecklistItemResult | null
    comment: string | null
    checkedBy: Person | null
    checkedAt: string | null
    defect: { id: string, title: string, status: DefectStatus } | null
}

type ChecklistDetail = {
    checklist: ChecklistSummary
    items: ChecklistPoint[]
    editable: boolean
    submittable: boolean
    approvable: boolean
    reopenable: boolean
    /** the flight instructor of the flight operations of the day, whom it is assigned to unless another one is chosen */
    dayInstructor: Person | null
    /** to choose from; empty while it cannot be confirmed or needs no approval */
    instructors: Person[]
}

type TodayChecklist = {
    aircraftId: string
    registration: string
    aircraftType: string
    kind: ChecklistKind
    date: string
    /** null if the aircraft has no such checklist */
    templateItems: string[] | null
    /** of the template, for the checklist not started yet */
    approvalRequired: boolean
    /** null until somebody fills in the first item */
    checklist: ChecklistDetail | null
}

type AircraftChecklists = {
    aircraftId: string
    registration: string
    aircraftType: string
    category: EquipmentCategory
    startTemplate: ChecklistTemplate | null
    endTemplate: ChecklistTemplate | null
    todayStart: ChecklistSummary | null
    todayEnd: ChecklistSummary | null
    photoId: string | null
    manual: AircraftManual | null
}

type OperationsOverview = {
    today: string
    aircraft: AircraftChecklists[]
}

export type {
    AircraftChecklists, ChecklistDetail, ChecklistPoint, ChecklistItemResult, ChecklistKind, ChecklistStatus, ChecklistSummary,
    ChecklistTemplate, OperationsOverview, TodayChecklist
}
