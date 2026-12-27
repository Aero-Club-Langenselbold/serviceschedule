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
    /** Only ropes: the position the total belongs to while the names of the ropes follow the operating direction, else null. */
    ropePosition?: string | null
    /** Only incident types: the questions the winch driver answers. */
    questions?: WinchQuestion[] | null
    /** Only incident types: the items of the inventory that may be used to fix it, empty = every item. */
    materials?: { id: string, name: string }[] | null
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

/** A kind of incident that can be recorded today, with its questions and the items that may be used (empty = every item). */
export type WinchIncidentType = {
    id: string
    name: string
    questions: WinchQuestion[]
    materialItemIds: string[]
}

/** The answer to a question, with the question as it was asked. */
export type WinchAnswer = {
    question: string
    answerType: WinchAnswerType
    answer: string
}

/**
 * Material of the inventory used for an incident; itemId null once the item was deleted. incompatible: compound material
 * that did not work with another line of the incident when it was recorded.
 */
export type WinchMaterial = {
    id: string
    itemId: string | null
    name: string
    unit: string | null
    quantity: number | null
    incompatible: boolean
}

export type WinchSettings = {
    ropes: WinchOption[]
    incidentTypes: WinchOption[]
    /** The equipment of the defect book that is the winch; null if none was chosen. */
    defectAircraft: { id: string, label: string } | null
    /** The service winch instructors need; null if none was chosen. */
    winchDriverService: WinchServiceRef | null
    /** Every service to choose from. */
    services: WinchServiceRef[]
    /** The templates of the texts the winch book writes into the logbook. */
    logbookTexts: WinchLogbookText[]
}

export type WinchServiceRef = { id: string, name: string }

export type WinchLogbookTextKey = 'SUMMARY' | 'SUMMARY_LAUNCHES' | 'SUMMARY_INCIDENTS' | 'DAY_REMARK' | 'ROPE' | 'INCIDENT' | 'ANSWER'
    | 'ANSWER_YES' | 'ANSWER_NO' | 'INCIDENT_MATERIAL' | 'INCOMPATIBLE_MATERIAL' | 'ROPE_REMARK' | 'PHOTOS' | 'TRAINING_HEADER' | 'TRAINING'
    | 'ROPE_RETIRED' | 'ROPE_RETIRED_USE' | 'ROPE_RETIRED_INCIDENTS' | 'ROPE_RETIRED_COMMENT'

/**
 * A template of the logbook texts: required placeholders must appear as {name}, optional ones may; numbers also allow
 * the plural form {name|one|many}.
 */
export type WinchLogbookText = {
    key: WinchLogbookTextKey
    template: string
    required: string[]
    optional: string[]
    numbers: string[]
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
    /** Where the rope lay when the incident was recorded ("links"), kept as it was; null without position. */
    ropePosition: string | null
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
    /** The day the rope was retired ("ausgebucht": launches and incidents closed), null while in use. */
    retiredOn: string | null
    /** Where the rope lies ("links", by the operations settings), null without. Its name may follow the direction of the day. */
    position: string | null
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
    training: WinchTrainingSection
    direction: WinchDirection
}

/**
 * The operating direction the winch driver set (name null: none) and the one of the flight director. The ropes follow the
 * one of the winch driver, without it the one of the flight director. flightDirector and options only today.
 */
export type WinchDirection = {
    id: string | null
    name: string | null
    setBy: Person | null
    setAt: string | null
    flightDirector: string | null
    options: { id: string, name: string }[]
}

/** A winch student at the side of an instructor on a day, with the launches ("Schlepps") the student made; ids are member ids. */
export type WinchTraining = {
    id: string
    instructor: { id: string | null, name: string }
    student: Person
    launches: number
    editable: boolean
}

/** addable: the caller can enter students; instructors: whom for (only themselves unless winch book administrator). */
export type WinchTrainingSection = {
    trainings: WinchTraining[]
    addable: boolean
    instructors: Person[]
    students: Person[]
}

export type WinchStudentEntry = { id: string, date: string, instructorName: string, launches: number }

/**
 * launches/days: the totals, set totals included; recordedLaunches/-Days: what the winch book holds; totalsSetAt/-By:
 * when and by whom the totals were set last (taken over from an earlier system or reset), null: never.
 */
export type WinchStudentSummary = {
    member: Person
    launches: number
    days: number
    lastDate: string | null
    since: string
    entries: WinchStudentEntry[]
    recordedLaunches: number
    recordedDays: number
    totalsSetAt: string | null
    totalsSetBy: Person | null
}

export type WinchInstructorSummary = { member: Person, winchDriver: boolean, launches: number, days: number, since: string }

export type WinchTrainingMember = { id: string, name: string, winchDriver: boolean, instructor: boolean, student: boolean }

export type WinchTrainingOverview = {
    students: WinchStudentSummary[]
    instructors: WinchInstructorSummary[]
    members: WinchTrainingMember[]
    /** The service winch instructors need, chosen in the settings of the winch book; null if none. */
    winchDriverService: WinchServiceRef | null
}

/** The sections of the tab of the winch book in the settings. */
export type WinchSettingsSection = 'links' | 'ropes' | 'incidentTypes' | 'texts'
