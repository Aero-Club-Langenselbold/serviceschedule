type Request = {
    id: string
    headline: string
    description: string
    /** Point in time (ISO 8601), set by the backend. */
    createdAt?: string
    type: 'BUG' | 'FEATURE' | undefined
    status: 'OPEN' | 'IN_PROGRESS' | 'CLOSED' | 'REJECTED'
    /** Name of the author when writing it (set by the backend). */
    authorName?: string | null
    /** The club it was written in: only for super administrators and only with several clubs. */
    clubName?: string | null
    /** The caller may edit and delete it: its author and super administrators (set by the backend). */
    editable?: boolean
}

export type { Request }

