import type { Participant } from './participant'

type SkippedMember = {
    name: string
    email: string | null
    reason: 'STATUS' | 'NO_EMAIL' | 'NO_BIRTHDAY' | 'LEFT' | 'DUPLICATE_EMAIL'
    // member status in Vereinsflieger (e.g. "Fördernd")
    status: string | null
}

type AttributeMapping = {
    kind: 'FUNCTION' | 'ROLE' | 'SECTOR'
    value: string
    members: number
    // name of the matching service, null if none
    service: string | null
}

type ParticipantDiff = {
    newParticipants: Participant[]
    updatedParticipants: Participant[]
    unchangedParticipants: Participant[]
    missingParticipants: Participant[]
    // Vereinsflieger import only (empty for the CSV import)
    skippedMembers?: SkippedMember[]
    attributeMappings?: AttributeMapping[]
}

export type { ParticipantDiff, SkippedMember, AttributeMapping }
