import type { Participant } from './participant'

type Request = {
    id: string
    headline: string
    description: string
    /** Point in time (ISO 8601), set by the backend. */
    createdAt?: string
    type: 'BUG' | 'FEATURE' | undefined
    status: 'OPEN' | 'IN_PROGRESS' | 'CLOSED' | 'REJECTED'
    author: Participant | undefined | null
    /** Name of the author once their participant was removed (author is null then). */
    authorName?: string | null
    /** The caller may edit and delete it: its author and super administrators (set by the backend). */
    editable?: boolean
}

export type { Request }

