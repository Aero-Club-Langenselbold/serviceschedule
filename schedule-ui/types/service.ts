import type { Settings } from './settings'

type Service = {
    id: string
    servicename: string
    addAtImport: boolean
    /** from this age a member serves alone and accompanies younger ones in the plan generation (0–99, default 18) */
    minimumAge: number
    settings: Settings[]
}

export type { Service }

