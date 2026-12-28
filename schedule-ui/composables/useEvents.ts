import type { EventDetail, EventInput, EventKind, EventMinutes, EventStatus, RegistrationStatus, VotingReason } from '~/types/event'

export const EVENT_STATUSES: EventStatus[] = ['PLANNED', 'RUNNING', 'ENDED']

const MINUTES: (keyof EventMinutes)[] = ['chairperson', 'minuteTaker', 'convocation', 'dulyConvened', 'agendaAnnounced', 'proceedings']

export const minutesOf = (event: EventDetail): EventMinutes =>
  Object.fromEntries(MINUTES.map(field => [field, event.management![field]])) as EventMinutes

export const NO_MINUTES: EventMinutes = { chairperson: null, minuteTaker: null, convocation: null, dulyConvened: false, agendaAnnounced: false, proceedings: null }

/** What only one of the kinds has: the backend refuses it for the other one. */
export const NO_MEETING: Pick<EventInput, 'joinMode' | 'quorumType' | 'quorumValue' | keyof EventMinutes> = { joinMode: null, quorumType: null, quorumValue: null, ...NO_MINUTES }
export const NO_ACTIVITY: Pick<EventInput, 'typeId' | 'selfRegistration' | 'registrationUntil' | 'maxParticipants'> = {
  typeId: null, selfRegistration: false, registrationUntil: null, maxParticipants: null
}

export const isActivity = (event: { kind?: EventKind } | null | undefined) => event?.kind === 'ACTIVITY'

/** Places left with companions, null without a maximum. */
export const placesLeft = ({ maxParticipants, accepted, companions }: { maxParticipants: number | null, accepted: number, companions: number }) =>
  maxParticipants === null ? null : Math.max(0, maxParticipants - accepted - companions)

/** The whole event as the backend wants it back, to change single fields of it. */
export const eventInput = (event: EventDetail): EventInput => {
  const { name, startsAt, endsAt, location, activity, management } = event
  const shared = { name, startsAt, endsAt, location }
  if (activity) {
    const { type, description, selfRegistration, registrationUntil, maxParticipants } = activity
    return { ...NO_MEETING, ...shared, kind: 'ACTIVITY', version: activity.management!.version, description, typeId: type?.id ?? null, selfRegistration, registrationUntil, maxParticipants }
  }
  const { version, description, joinMode, quorumType, quorumValue } = management!
  return { ...NO_ACTIVITY, ...shared, kind: 'MEETING', version, description, joinMode, quorumType, quorumValue, ...minutesOf(event) }
}

/** "ABCD 2345": easier to read out and to type in; the backend ignores the space. */
export const formatJoinCode = (code: string) => code.replace(/(.{4})(?=.)/g, '$1 ')

/** The target of the QR code: signs in if needed, in the right club, and joins with one tap. */
export const joinUrl = (code: string, club: string | null) => {
  const query = new URLSearchParams({ ...(club && { club }), code })
  return `${window.location.origin}${useRuntimeConfig().app.baseURL.replace(/\/$/, '')}/events/join?${query}`
}

/** Texts and colours of the events. */
export function useEvents() {
  const { t, locale } = useI18n()

  const statusLabel = (status: EventStatus) => t(`events.status.${status}`)
  const statusColor = (status: EventStatus) => ({ PLANNED: 'info', RUNNING: 'success', ENDED: 'neutral' } as const)[status]

  const answerLabel = (status: RegistrationStatus) => t(`events.activity.answers.${status}`)
  const answerColor = (status: RegistrationStatus) => ({ INVITED: 'info', ACCEPTED: 'success', MAYBE: 'warning', DECLINED: 'neutral' } as const)[status]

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

  /** A point in time as date and time, or only the time. */
  const formatInstant = (instant: string, timeOnly = false) => new Date(instant).toLocaleString(locale.value, timeOnly ? TIME : { dateStyle: 'short', timeStyle: 'short' })

  /** Why somebody may vote or not, for the attendance list. */
  const reasonLabel = ({ votingReason, eligibleFrom }: { votingReason: VotingReason, eligibleFrom: string | null }) =>
    t(`events.reason.${votingReason}`, { date: eligibleFrom ? formatDay(eligibleFrom, locale.value) : '' })

  return { statusLabel, statusColor, answerLabel, answerColor, format, formatPeriod, formatInstant, reasonLabel }
}
