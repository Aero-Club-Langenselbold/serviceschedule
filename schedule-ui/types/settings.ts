type Settings = {
    id?: string
    version?: number
    /** first day of the yearly range, MM-DD */
    rangeFrom: string
    /** last day of the yearly range (inclusive), MM-DD; before rangeFrom = over the turn of the year */
    rangeTo: string
    mandatoryAssignees: number
    saturdays: boolean
    sundays: boolean
    publicHolidays: boolean
    startTime: string
    endTime: string
}

export type { Settings }
