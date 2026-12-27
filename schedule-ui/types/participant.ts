import type { ParticipantService } from './participantService'

/** Default answer on the dates of a plan a member did not answer: "I can" or "I cannot". */
type DefaultAvailability = 'AVAILABLE' | 'UNAVAILABLE'

/** A member of the club; on the service plans with at least one service. */
type Participant = {
    id: string
    firstname: string
    lastname: string
    fullname: string
    email: string
    /** yyyy-MM-dd */
    dateOfBirth: string | undefined
    // actual member status of the club (Vereinsflieger "Mitgliedsstatus", e.g. "Aktiv")
    memberStatus: string | null
    // overrides the default answer of the member status; null = the one of the status
    availabilityOverride: DefaultAvailability | null
    // the default answer the member has (override, else status), only in responses
    defaultAvailability?: DefaultAvailability
    registrationKey: string
    // as Vereinsflieger or somebody spells them; notifications go to the mobile number by WhatsApp
    mobileNumber?: string | null
    phoneNumber?: string | null
    // entry date (ISO date), read from Vereinsflieger at the import
    memberSince?: string | null
    participantServices: ParticipantService[] | undefined
    services: undefined
}

export type { Participant, DefaultAvailability }
