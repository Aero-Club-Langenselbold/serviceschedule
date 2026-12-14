// Calendar days are plain `yyyy-MM-dd` strings, as the API sends and expects them. Only these helpers turn them into a
// Date, always in UTC: with local time a day moves in other time zones and when the clock changes.

/** Midnight UTC of a day. */
export const dayToUtc = (day: string) => new Date(`${day}T00:00:00.000Z`)

const DAY_MS = 24 * 60 * 60 * 1000

/** Every day from the first to the last one, both included. */
export const daysBetween = (from: string, until: string): string[] => {
  const days: string[] = []
  for (let time = dayToUtc(from).getTime(), end = dayToUtc(until).getTime(); time <= end; time += DAY_MS) {
    days.push(new Date(time).toISOString().slice(0, 10))
  }
  return days
}

/** 0 = Sunday … 6 = Saturday. */
export const weekdayOf = (day: string) => dayToUtc(day).getUTCDay()

/** A day in the language of the user, e.g. 05.12.2026; empty without one. */
export const formatDay = (day: string | null | undefined, locale: string,
  options: Intl.DateTimeFormatOptions = { day: '2-digit', month: '2-digit', year: 'numeric' }) =>
  day ? dayToUtc(day).toLocaleDateString(locale, { ...options, timeZone: 'UTC' }) : ''

/** The calendar day on this device. */
export const localDay = (date = new Date()) => `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
