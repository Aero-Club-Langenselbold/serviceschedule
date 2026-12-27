import type { Participant } from './participant'

type SkippedMember = {
    name: string
    email: string | null
    reason: 'NO_EMAIL' | 'NO_BIRTHDAY' | 'LEFT' | 'DUPLICATE_EMAIL'
    // member status in Vereinsflieger (e.g. "Fördernd")
    status: string | null
    // what the member would become; only for members who left, with e-mail and birthday
    participant: Participant | null
}

type AttributeMapping = {
    kind: 'FUNCTION'
    value: string
    members: number
    // name of the matching service, null if none
    service: string | null
}

/** A field an import changes. */
type ChangedField = 'firstname' | 'lastname' | 'email' | 'dateOfBirth' | 'mobileNumber' | 'phoneNumber' | 'memberSince' | 'memberStatus' | 'services'

/** A changed participant: the member as stored (incl. changes made in the member list) and the fields the import changes. */
type ParticipantChange = {
    email: string
    existing: Participant
    fields: ChangedField[]
}

type ParticipantDiff = {
    newParticipants: Participant[]
    updatedParticipants: Participant[]
    unchangedParticipants: Participant[]
    missingParticipants: Participant[]
    changes: ParticipantChange[]
    // e-mail addresses of unchanged members who are no user yet
    usersMissing?: string[]
    // Vereinsflieger import only (empty for the CSV import)
    skippedMembers?: SkippedMember[]
    attributeMappings?: AttributeMapping[]
}

export type { ParticipantDiff, SkippedMember, AttributeMapping, ParticipantChange, ChangedField }
