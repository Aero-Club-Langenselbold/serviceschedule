import type { Participant } from './participant'

type SkippedMember = {
    name: string
    email: string | null
    reason: 'STATUS' | 'NO_EMAIL' | 'NO_BIRTHDAY' | 'LEFT' | 'DUPLICATE_EMAIL'
    // member status in Vereinsflieger (e.g. "Fördernd")
    status: string | null
    // what the member would become; only for members skipped for their status or exit with e-mail and birthday
    participant: Participant | null
}

type AttributeMapping = {
    kind: 'FUNCTION'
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
