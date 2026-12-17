/** Polls of an event (backend: PollDtos). */
type PollType = 'PUBLIC' | 'ANONYMOUS'
type PollAnswerType = 'YES_NO' | 'CUSTOM'
type PollStatus = 'DRAFT' | 'OPEN' | 'CLOSED'
type PollOption = { id: string, kind: 'YES' | 'NO' | 'ABSTAIN' | 'CUSTOM', label: string | null }

/** Why somebody cannot vote in an open poll. OUTSIDE: entered by an event administrator, votes by hand. */
type VoteBlocked = 'NO_VOTE' | 'EXCLUDED' | 'OUTSIDE' | 'LEFT'

/** optionIds: empty for anonymous polls, also after voting */
type OwnVote = { blocked: VoteBlocked | null, voted: boolean, optionIds: string[] }

type PollResult = {
  entitled: number
  ballots: number
  /** ballots without abstentions: what the percentages refer to */
  percentBase: number
  /** outside of the application; null for anonymous polls and without any */
  externalBallots: number | null
  options: { optionId: string, votes: number, externalVotes: number | null }[]
  establishedAt: string
  correctedAt: string | null
}

type PollManagement = {
  version: number
  /** ids of attendees (§ 34 BGB) */
  exclusions: string[]
  /** of `entitled` in the application, only while the poll is open */
  voted: number | null
  entitled: number | null
  /** votes outside of the application */
  external: number | null
  quorumVotes: number | null
  quorumNeeded: number | null
}

type Poll = {
  id: string
  position: number
  question: string
  description: string | null
  type: PollType
  answerType: PollAnswerType
  options: PollOption[]
  maxChoices: number
  durationSeconds: number | null
  status: PollStatus
  openedAt: string | null
  closesAt: string | null
  closedAt: string | null
  closeReason: 'MANUAL' | 'TIME_LIMIT' | 'EVENT_ENDED' | null
  /** null: no participant */
  own: OwnVote | null
  /** the vote of the youth, for who casts it */
  youth: OwnVote | null
  /** null: not known yet */
  result: PollResult | null
  /** only for event administrators */
  management: PollManagement | null
}

type PollList = { serverTime: string, polls: Poll[] }

type PollInput = {
  version: number | null
  question: string
  description: string | null
  type: PollType
  answerType: PollAnswerType
  answers: string[]
  abstention: boolean
  maxChoices: number
  durationSeconds: number | null
}

type NamedVote = { name: string, youth: boolean, optionIds: string[] }

/** Sends a change of the polls; the status of the refusal, or null when it worked. */
type PollChange = (url: string, method: 'POST' | 'PUT' | 'DELETE', body?: object) => Promise<number | null>

export type { PollType, PollAnswerType, PollStatus, PollOption, VoteBlocked, OwnVote, PollResult, PollManagement, Poll, PollList, PollInput, NamedVote, PollChange }
