import type { Settings } from '~/types/settings'

// Ranges of a service setting are days of the year as MM-DD, both inclusive, repeating every year.
// A range whose end lies before its start runs over the turn of the year (11-01 to 02-29).
// 02-29 stands for the end of February, in years without leap day too.

/** Minimum age of a service (from it a member serves alone) unless chosen otherwise; the former fixed age of 18. */
export const DEFAULT_MINIMUM_AGE = 18

export const SERVICE_DAY_TYPES = ['saturdays', 'sundays', 'publicHolidays'] as const
export type ServiceDayType = typeof SERVICE_DAY_TYPES[number]

const pad = (value: number) => String(value).padStart(2, '0')
// 2000 is a leap year, so it has every day a range can name
const REFERENCE_YEAR = 2000
const DAY_MS = 24 * 60 * 60 * 1000
export const DAYS_PER_YEAR = 366

export const daysInMonth = (month: number) => new Date(Date.UTC(REFERENCE_YEAR, month, 0)).getUTCDate()

export const isDayOfYear = (value?: string | null): value is string => {
  const match = /^(\d{2})-(\d{2})$/.exec(value ?? '')
  if (!match) return false
  const month = Number(match[1])
  const day = Number(match[2])
  return month >= 1 && month <= 12 && day >= 1 && day <= daysInMonth(month)
}

/** MM-DD of a date at UTC midnight (the dates of the plan editor). */
export const dayOfYearOf = (date: Date) => `${pad(date.getUTCMonth() + 1)}-${pad(date.getUTCDate())}`

export const rangeIncludes = (from: string, to: string, day: string) =>
  from <= to ? from <= day && day <= to : day >= from || day <= to

export const rangeWrapsYear = (from: string, to: string) => from > to

/** The first setting of a service that covers the date for that kind of day (weekend day or public holiday). */
export const settingFor = <T extends Settings>(settings: T[] | undefined, date: Date, dayType: ServiceDayType) => {
  const day = dayOfYearOf(date)
  return settings?.find(setting =>
    setting[dayType] && isDayOfYear(setting.rangeFrom) && isDayOfYear(setting.rangeTo) && rangeIncludes(setting.rangeFrom, setting.rangeTo, day))
}

const indexOf = (value: string) => {
  const [month, day] = value.split('-').map(Number)
  return (Date.UTC(REFERENCE_YEAR, month! - 1, day) - Date.UTC(REFERENCE_YEAR, 0, 1)) / DAY_MS
}

/** The range as day intervals of a leap year, [start, end) with 0 = January 1st; two when it runs over the turn of the year. */
export const rangeSegments = (from: string, to: string): { start: number, end: number }[] => {
  if (!isDayOfYear(from) || !isDayOfYear(to)) return []
  const start = indexOf(from)
  const end = indexOf(to) + 1
  return start < end ? [{ start, end }] : [{ start: 0, end }, { start, end: DAYS_PER_YEAR }]
}

/** Whether two settings may apply to the same day: a common kind of day and a common day of the year. */
export const settingsOverlap = (a: Settings, b: Settings) => {
  if (!SERVICE_DAY_TYPES.some(type => a[type] && b[type])) return false
  const other = rangeSegments(b.rangeFrom, b.rangeTo)
  return rangeSegments(a.rangeFrom, a.rangeTo).some(x => other.some(y => x.start < y.end && y.start < x.end))
}

/** Indexes of the settings that overlap with another one. */
export const overlappingSettings = (settings: Settings[]) => {
  const result = new Set<number>()
  settings.forEach((a, i) => settings.forEach((b, j) => {
    if (i < j && settingsOverlap(a, b)) {
      result.add(i)
      result.add(j)
    }
  }))
  return result
}

/** Settings ordered by the start of their range, then by start time. */
export const sortSettings = <T extends Settings>(settings: T[] | undefined) =>
  [...(settings ?? [])].sort((a, b) => a.rangeFrom.localeCompare(b.rangeFrom) || (a.startTime ?? '').localeCompare(b.startTime ?? ''))

export const formatDayOfYear = (value: string, locale: string) => {
  if (!isDayOfYear(value)) return value
  const [month, day] = value.split('-').map(Number)
  return new Date(Date.UTC(REFERENCE_YEAR, month! - 1, day)).toLocaleDateString(locale, { day: '2-digit', month: '2-digit', timeZone: 'UTC' })
}

/** HH:mm of a time the API sends as HH:mm or HH:mm:ss. */
export const formatServiceTime = (value?: string | null) => value ? value.slice(0, 5) : ''

export const emptySetting = (): Settings => ({
  rangeFrom: '',
  rangeTo: '',
  mandatoryAssignees: 1,
  saturdays: false,
  sundays: false,
  publicHolidays: false,
  startTime: '',
  endTime: ''
})

/** Months for selects ('01' … '12') and the narrow names for the year timeline. */
export const useMonthItems = () => {
  const { locale } = useI18n()
  return computed(() => Array.from({ length: 12 }, (_, i) => {
    const date = new Date(Date.UTC(REFERENCE_YEAR, i, 1))
    return {
      value: pad(i + 1),
      label: date.toLocaleDateString(locale.value, { month: 'long', timeZone: 'UTC' }),
      short: date.toLocaleDateString(locale.value, { month: 'narrow', timeZone: 'UTC' }),
      start: indexOf(`${pad(i + 1)}-01`)
    }
  }))
}
