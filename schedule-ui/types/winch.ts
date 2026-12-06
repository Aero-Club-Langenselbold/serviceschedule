import type { Person } from '~/types/maintenance'

/** A rope or a kind of incident, as maintained in the settings; used = referenced by entries (removing only deactivates it). */
export type WinchOption = {
    id: string
    name: string
    position: number
    active: boolean
    used: boolean
    /** Only ropes: the launches counted in total (set or reset in the settings). */
    launchTotal?: number | null
    /** Only incident types: the questions the winch driver answers. */
    questions?: WinchQuestion[] | null
}

/** How a question of an incident type is answered; YES_NO answers are stored as YES/NO. */
export type WinchAnswerType = 'TEXT' | 'YES_NO' | 'NUMBER' | 'CHOICE'

/** A question of an incident type; options are the choices of CHOICE questions. */
export type WinchQuestion = {
    id: string
    question: string
    answerType: WinchAnswerType
    options: string[]
    required: boolean
}

/** id null for a new question. */
export type WinchQuestionInput = Omit<WinchQuestion, 'id'> & { id: string | null }

/** A kind of incident that can be recorded today, with its questions. */
export type WinchIncidentType = {
    id: string
    name: string
    questions: WinchQuestion[]
}

/** The answer to a question, with the question as it was asked. */
export type WinchAnswer = {
    question: string
    answerType: WinchAnswerType
    answer: string
}

/** Material of the inventory used for an incident; itemId null once the item was deleted. */
export type WinchMaterial = {
    id: string
    itemId: string | null
    name: string
    unit: string | null
    quantity: number | null
}

export type WinchSettings = {
    ropes: WinchOption[]
    incidentTypes: WinchOption[]
    /** The equipment of the defect book that is the winch; null if none was chosen. */
    defectAircraft: { id: string, label: string } | null
}

/** The two lists of the settings, as named in the API path. */
export type WinchOptionKind = 'ropes' | 'incident-types'

export type WinchOptionRef = {
    id: string
    name: string
    active: boolean
}

/** text null without remark; version is sent back when changing it. */
export type WinchRemark = {
    text: string | null
    version: number | null
    updatedBy: Person | null
    updatedAt: string | null
}

export type WinchIncident = {
    id: string
    type: WinchOptionRef
    driver: Person | null
    createdAt: string
    comment: string | null
    answers: WinchAnswer[]
    materials: WinchMaterial[]
    deletable: boolean
}

export type WinchPhoto = {
    id: string
    filename: string | null
    contentType: string
    size: number
    uploadedBy: Person | null
    uploadedAt: string
    deletable: boolean
}

export type WinchRopeEntries = {
    rope: WinchOptionRef
    remark: WinchRemark
    incidents: WinchIncident[]
    photos: WinchPhoto[]
    /** Launches of the rope on that day. */
    launches: number
    /** Launches of the rope over all days including its start value, as of now. */
    launchTotal: number
    launchesUpdatedBy: Person | null
    launchesUpdatedAt: string | null
}

/**
 * The page of a day. editable: incidents, photos and launches can be added (today); remarksEditable: remarks and launch
 * counts can be changed. winch: the equipment the winch book is linked to (its logbook holds the days), null without
 * link; logbookEntryId: the entry of the day in that logbook.
 */
export type WinchDay = {
    date: string
    today: boolean
    exists: boolean
    remark: WinchRemark
    drivers: Person[]
    ropes: WinchRopeEntries[]
    incidentTypes: WinchIncidentType[]
    editable: boolean
    remarksEditable: boolean
    winch: { id: string, label: string } | null
    logbookEntryId: string | null
}
