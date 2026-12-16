import type { EventDetail, EventInput, EventMinutes, EventStatus } from '~/types/event'

export const EVENT_STATUSES: EventStatus[] = ['DRAFT', 'PLANNED', 'RUNNING', 'ENDED']

const MINUTES: (keyof EventMinutes)[] = ['chairperson', 'minuteTaker', 'convocation', 'dulyConvened', 'agendaAnnounced', 'proceedings']

export const minutesOf = (event: EventDetail): EventMinutes =>
  Object.fromEntries(MINUTES.map(field => [field, event.management![field]])) as EventMinutes

/** The whole event as the backend wants it back, to change single fields of it. */
export const eventInput = (event: EventDetail): EventInput => ({
  version: event.management!.version,
  name: event.name,
  startsAt: event.startsAt,
  endsAt: event.endsAt,
  location: event.location,
  description: event.management!.description,
  joinMode: event.management!.joinMode,
  quorumType: event.management!.quorumType,
  quorumValue: event.management!.quorumValue,
  ...minutesOf(event)
})

/** Texts and colours of the events. */
export function useEvents() {
  const { t, locale } = useI18n()

  const statusLabel = (status: EventStatus) => t(`events.status.${status}`)
  const statusColor = (status: EventStatus) => ({ DRAFT: 'neutral', PLANNED: 'info', RUNNING: 'success', ENDED: 'neutral' } as const)[status]

  // local times of the club without zone, shown as they are
  const format = (time: string, options: Intl.DateTimeFormatOptions) => new Date(time).toLocaleString(locale.value, options)
  const DAY: Intl.DateTimeFormatOptions = { weekday: 'short', day: '2-digit', month: '2-digit', year: 'numeric' }
  const TIME: Intl.DateTimeFormatOptions = { hour: '2-digit', minute: '2-digit' }

  /** "Fr., 05.03.2027, 19:00 – 22:00", with the second day if it ends on another one. */
  const formatPeriod = (event: { startsAt: string, endsAt: string | null }) => {
    const start = format(event.startsAt, { ...DAY, ...TIME })
    if (!event.endsAt) return start
    const sameDay = event.startsAt.slice(0, 10) === event.endsAt.slice(0, 10)
    return `${start} – ${format(event.endsAt, sameDay ? TIME : { ...DAY, ...TIME })}`
  }

  return { statusLabel, statusColor, format, formatPeriod }
}
