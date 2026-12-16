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
}

/** management: only for event administrators */
type EventDetail = EventSummary & { management: EventManagement | null }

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

export type { EventStatus, JoinMode, QuorumType, YouthVote, EventSummary, EventMinutes, EventManagement, EventDetail, EventInput, VotingStatus, EventSettings, EventSettingsSection }
