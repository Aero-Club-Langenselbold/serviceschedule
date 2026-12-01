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
 * counts can be changed.
 */
export type WinchDay = {
    date: string
    today: boolean
    exists: boolean
    remark: WinchRemark
    drivers: Person[]
    ropes: WinchRopeEntries[]
    incidentTypes: WinchOptionRef[]
    editable: boolean
    remarksEditable: boolean
}

export type WinchTypeCount = {
    typeId: string
    name: string
    count: number
}

export type WinchDaySummary = {
    date: string
    drivers: Person[]
    incidents: WinchTypeCount[]
    incidentCount: number
    photoCount: number
    hasRemarks: boolean
    /** Launches of all ropes on that day. */
    launchCount: number
}
