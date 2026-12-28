import type { Person } from '~/types/maintenance'

/** Events of the club (backend: package event). Start and end are wall clock times of the club ("2027-03-05T19:00:00"). */
type EventStatus = 'PLANNED' | 'RUNNING' | 'ENDED'
type JoinMode = 'CODE' | 'LIST'
type QuorumType = 'COUNT' | 'PERCENT'
type YouthVote = 'JOINT' | 'NONE'
/** MEETING: attendance, votes and minutes. ACTIVITY (camps, fly-ins, parties): organizers, registrations and a board. Never changes. */
type EventKind = 'MEETING' | 'ACTIVITY'
type RegistrationStatus = 'INVITED' | 'ACCEPTED' | 'MAYBE' | 'DECLINED'
/** Kind of activity, kept by the club in the settings. */
type EventTypeRef = { id: string, name: string }

/** What every member may know. */
type EventSummary = {
  id: string
  kind: EventKind
  name: string
  startsAt: string
  endsAt: string | null
  location: string | null
  /** of activities by their dates */
  status: EventStatus
  /** the others only for activities */
  type: EventTypeRef | null
  cancelled: boolean
  ownStatus: RegistrationStatus | null
  /** the user is an organizer */
  organizes: boolean
}

/** What only the minutes need. */
type EventMinutes = {
  chairperson: string | null
  minuteTaker: string | null
  convocation: string | null
  dulyConvened: boolean
  agendaAnnounced: boolean
  proceedings: string | null
}

type EventManagement = EventMinutes & {
  version: number
  description: string | null
  joinMode: JoinMode
  /** null once the event has ended */
  joinCode: string | null
  quorumType: QuorumType | null
  quorumValue: number | null
  /** votes there are on the day of the event */
  votes: number
  /** how many of them have to be present */
  quorum: number | null
  startedAt: string | null
  endedAt: string | null
  noVotingStatus: boolean
  noPrivacyUrl: boolean
  /** the final minutes were downloaded, or the club does without them; before that an ended event is not deleted by itself */
  protocolSavedAt: string | null
  protocolWaivedAt: string | null
  /** the last day the event is kept; null while it runs or when events are never deleted */
  deletionDate: string | null
}

/** Why a member may vote or not (backend: VotingRights). */
type VotingReason = 'ELIGIBLE' | 'YOUTH' | 'STATUS' | 'NO_ENTRY_DATE' | 'WAITING'

/** What participants see, also after they left or the event ended. */
type Participation = {
  joinedAt: string
  leftAt: string | null
  description: string | null
  present: number
  votingReason: VotingReason
  /** only for WAITING */
  eligibleFrom: string | null
  /** JOINT: the youth has one vote together */
  youthVote: YouthVote
  youthRepresentative: string | null
  representsYouth: boolean
}

/** What every member sees of an activity; `management` only for its organizers and event administrators. */
type ActivityDetail = {
  type: EventTypeRef | null
  description: string | null
  cancelledAt: string | null
  organizers: Person[]
  /** members may register without invitation */
  selfRegistration: boolean
  /** last day to answer, null: until the start */
  registrationUntil: string | null
  /** with companions; null: no limit */
  maxParticipants: number | null
  accepted: number
  maybe: number
  /** of those who accepted */
  companions: number
  registrationOpen: boolean
  namesVisible: boolean
  own: { status: RegistrationStatus, companions: number, invited: boolean } | null
  management: { version: number, deletionDate: string | null, memberStatuses: string[] } | null
}

/** invited, answeredAt and reachable (has signed in before, so gets messages) only for organizers. */
type Registration = {
  id: string
  name: string
  status: RegistrationStatus
  companions: number
  invited: boolean | null
  answeredAt: string | null
  reachable: boolean | null
}

/**
 * joinFromList: also without code. participation: only for participants, management: only for event administrators; activity: null for
 * meetings, the only one that is set for activities
 */
type EventDetail = Omit<EventSummary, 'type' | 'cancelled' | 'ownStatus' | 'organizes'>
  & { joinFromList: boolean, participation: Participation | null, management: EventManagement | null, activity: ActivityDetail | null }

type Attendee = {
  id: string
  name: string
  memberStatus: string | null
  votingReason: VotingReason
  eligibleFrom: string | null
  joinedAt: string
  /** null: present */
  leftAt: string | null
  /** with an own device, else entered by an event administrator */
  selfJoined: boolean
  addedBy: string | null
  representsYouth: boolean
  /** entered by mistake: never joined with a device, and no poll was opened yet */
  removable: boolean
}

type Attendance = {
  attendees: Attendee[]
  present: number
  /** of the votes there are */
  presentVotes: number
  votes: number
  quorum: number | null
  /** one of the votes belongs to the youth together */
  youthVote: boolean
  youthRepresentative: { id: string, name: string, present: boolean } | null
}

/** A member to enter or to represent the youth. */
type EventCandidate = { id: string, name: string, memberStatus: string | null, present: boolean }

type EventInput = EventMinutes & Pick<EventSummary, 'kind' | 'name' | 'startsAt' | 'endsAt' | 'location'>
  & Pick<EventManagement, 'description' | 'quorumType' | 'quorumValue'> & Pick<ActivityDetail, 'selfRegistration' | 'registrationUntil' | 'maxParticipants'>
  & { version: number | null, joinMode: JoinMode | null, typeId: string | null }

type VotingStatus = { name: string, members: number, voting: boolean }

type EventSettings = {
  statuses: VotingStatus[]
  waitingMonths: number
  youthAge: number | null
  youthVote: YouthVote
  /** of meetings */
  retentionDays: number | null
  activityRetentionDays: number | null
  privacyUrl: string | null
  votes: number
  withoutEntryDate: string[]
}

type EventSettingsSection = 'voting' | 'eventTypes' | 'eventData'

export type { EventKind, RegistrationStatus, Registration, EventTypeRef, ActivityDetail, EventStatus, JoinMode, QuorumType, YouthVote, EventSummary, EventMinutes, EventManagement, EventDetail, EventInput, VotingStatus, EventSettings, EventSettingsSection, VotingReason, Participation, Attendee, Attendance, EventCandidate }
