/** Events of the club (backend: package event). Start and end are wall clock times of the club ("2027-03-05T19:00:00"). */
type EventStatus = 'DRAFT' | 'PLANNED' | 'RUNNING' | 'ENDED'
type JoinMode = 'CODE' | 'LIST'
type QuorumType = 'COUNT' | 'PERCENT'
type YouthVote = 'JOINT' | 'NONE'

/** What every member may know. */
type EventSummary = {
  id: string
  name: string
  startsAt: string
  endsAt: string | null
  location: string | null
  status: EventStatus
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

/** joinFromList: also without code. participation: only for participants, management: only for event administrators */
type EventDetail = EventSummary & { joinFromList: boolean, participation: Participation | null, management: EventManagement | null }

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

type EventInput = EventMinutes & Pick<EventSummary, 'name' | 'startsAt' | 'endsAt' | 'location'>
  & Pick<EventManagement, 'description' | 'joinMode' | 'quorumType' | 'quorumValue'> & { version: number | null }

type VotingStatus = { name: string, members: number, voting: boolean }

type EventSettings = {
  statuses: VotingStatus[]
  waitingMonths: number
  youthAge: number | null
  youthVote: YouthVote
  retentionDays: number | null
  privacyUrl: string | null
  votes: number
  withoutEntryDate: string[]
}

type EventSettingsSection = 'voting' | 'eventData'

export type { EventStatus, JoinMode, QuorumType, YouthVote, EventSummary, EventMinutes, EventManagement, EventDetail, EventInput, VotingStatus, EventSettings, EventSettingsSection, VotingReason, Participation, Attendee, Attendance, EventCandidate }
