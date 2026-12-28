/** Events the mocked API answers with (tests/setup.ts); `refuse` makes every change fail with the status. */
export const event = (id: string, status: string, more: object = {}) => ({ id, name: `Event ${id}`, startsAt: '2027-03-05T19:00:00', endsAt: null, location: null, status, ...more })
export const useEventsOf = (...events: object[]) => { (globalThis as any).__events = events }
export const refuse = (status: number) => { (globalThis as any).__eventsStatus = status }
/** What the attendance list answers, and the last change of it. */
export const useAttendance = (attendance: object) => { (globalThis as any).__attendance = attendance }
export const attendanceCall = () => (globalThis as any).__attendanceCall
/** What the polls answer, and the last change of them. */
export const usePollsOf = (...polls: object[]) => { (globalThis as any).__polls = polls }
export const pollCall = () => (globalThis as any).__pollCall
const OPTIONS = ['YES', 'NO', 'ABSTAIN'].map(kind => ({ id: kind.toLowerCase(), kind, label: null }))
export const poll = (id: string, status: string, more: any = {}): any => ({
  id, position: 0, question: `Question ${id}`, description: null, motionId: null, type: 'PUBLIC', answerType: 'YES_NO', options: OPTIONS, maxChoices: 1, durationSeconds: null, status,
  openedAt: status === 'DRAFT' ? null : '2027-03-05T18:10:00Z', closesAt: null, closedAt: status === 'CLOSED' ? '2027-03-05T18:15:00Z' : null, closeReason: status === 'CLOSED' ? 'MANUAL' : null,
  own: status === 'DRAFT' ? null : { blocked: null, voted: false, optionIds: [] }, youth: null, result: null, ...more,
  management: more.management === null ? null : { version: 2, exclusions: [], voted: status === 'OPEN' ? 1 : null, entitled: status === 'OPEN' ? 4 : null, external: status === 'DRAFT' ? null : 0,
    quorumVotes: null, quorumNeeded: null, ...more.management }
})
export const useMotionsOf = (...motions: object[]) => { (globalThis as any).__motions = motions }
export const motion = (id: string, more: object = {}): any => ({ id, position: 0, version: 1, title: `Motion ${id}`, description: null, url: null, file: null, movers: [], locked: false, ...more })
export const resultOf = (yes: number, no: number, abstain: number, more: object = {}) => ({ entitled: 10, ballots: yes + no + abstain, percentBase: yes + no, externalBallots: null,
  options: [['yes', yes], ['no', no], ['abstain', abstain]].map(([optionId, votes]) => ({ optionId, votes, externalVotes: null })), establishedAt: '2027-03-05T18:15:00Z', correctedAt: null, ...more })
/** An activity as an ordinary member sees it; `more` changes its details (`activity` in the answers). */
export const activity = (id: string, more: any = {}, event: object = {}): any => ({
  id, kind: 'ACTIVITY', name: `Activity ${id}`, startsAt: '2027-07-05T10:00:00', endsAt: null, location: null, status: 'PLANNED', type: null, cancelled: false, ownStatus: null, organizes: false,
  ...event,
  activity: { type: null, description: 'Bring a tent', cancelledAt: null, organizers: [], selfRegistration: true, registrationUntil: null, maxParticipants: null, accepted: 0, maybe: 0, companions: 0,
    registrationOpen: true, namesVisible: false, own: null, management: null, ...more }
})
/** As its organizers see it. */
export const organized = (id: string, more: any = {}, event: object = {}) =>
  activity(id, { namesVisible: true, management: { version: 3, deletionDate: null, memberStatuses: ['Aktiv', 'Passiv'] }, ...more }, event)
export const registration = (id: string, name: string, status: string, more: object = {}) => ({ id, name, status, companions: 0, invited: true, answeredAt: null, reachable: true, ...more })
export const useRegistrations = (...registrations: object[]) => { (globalThis as any).__registrations = registrations }
export const useEventTasks = (...tasks: object[]) => { (globalThis as any).__eventTasks = tasks }
export const useEventTemplates = (...templates: object[]) => { (globalThis as any).__eventTemplates = templates }
export const useEventCategories = (...categories: object[]) => { (globalThis as any).__eventCategories = categories }
/** Every change of an activity so far. */
export const activityCalls = (): { method: string, url: string, body: any }[] => (globalThis as any).__activityCalls ?? []
export const forgetEvents = () => {
  for (const key of ['__registrations', '__eventTasks', '__eventTemplates', '__eventCategories', '__activityCalls']) delete (globalThis as any)[key]
  for (const key of ['__polls', '__motions', '__pollCall', '__names', '__protocolCalls', '__protocolStatus']) delete (globalThis as any)[key]
  delete (globalThis as any).__attendance
  delete (globalThis as any).__attendanceCall
  delete (globalThis as any).__events
  delete (globalThis as any).__eventsStatus
}
