/** Events the mocked API answers with (tests/setup.ts); `refuse` makes every change fail with the status. */
export const event = (id: string, status: string, more: object = {}) => ({ id, name: `Event ${id}`, startsAt: '2027-03-05T19:00:00', endsAt: null, location: null, status, ...more })
export const useEventsOf = (...events: object[]) => { (globalThis as any).__events = events }
export const refuse = (status: number) => { (globalThis as any).__eventsStatus = status }
export const forgetEvents = () => {
  delete (globalThis as any).__events
  delete (globalThis as any).__eventsStatus
}
