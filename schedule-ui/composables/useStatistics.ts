import type { Person } from '~/types/maintenance'
import type { StatisticsPeriod } from '~/types/statistics'

/** Areas (tabs) of the statistics page, each restricted to the administrators of the area. */
export type StatisticsArea = 'operations' | 'maintenance' | 'defects' | 'alarm' | 'schedule'
export const STATISTICS_AREAS: StatisticsArea[] = ['operations', 'maintenance', 'defects', 'alarm', 'schedule']

export type PeriodPreset = 'currentYear' | 'previousYear' | 'last12Months' | 'custom'

const pad = (value: number) => String(value).padStart(2, '0')
export const isoDay = (date: Date) => `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`

/** The period of a preset, relative to today. */
export function presetPeriod(preset: Exclude<PeriodPreset, 'custom'>, today = new Date()): StatisticsPeriod {
    const year = today.getFullYear()
    if (preset === 'previousYear') {
        return { from: `${year - 1}-01-01`, to: `${year - 1}-12-31` }
    }
    if (preset === 'last12Months') {
        const from = new Date(today.getFullYear(), today.getMonth() - 11, 1)
        return { from: isoDay(from), to: isoDay(today) }
    }
    return { from: `${year}-01-01`, to: `${year}-12-31` }
}

/** The preset matching a period, else custom. */
export function matchingPreset(period: StatisticsPeriod, today = new Date()): PeriodPreset {
    const presets: Exclude<PeriodPreset, 'custom'>[] = ['currentYear', 'previousYear', 'last12Months']
    return presets.find(preset => {
        const candidate = presetPeriod(preset, today)
        return candidate.from === period.from && candidate.to === period.to
    }) ?? 'custom'
}

const ISO_DAY = /^\d{4}-\d{2}-\d{2}$/
export const isIsoDay = (value: unknown): value is string => typeof value === 'string' && ISO_DAY.test(value)

/**
 * Loading and formatting for the statistics page. Which areas a user sees mirrors the backend: operations administrators
 * the operations (winch book, checklists), maintenance administrators the maintenance, both defects and inventory, alarm
 * and schedule administrators their area; administrators everything.
 */
export const useStatistics = () => {
    const { t, locale } = useI18n()
    const userStore = useUserStore()
    const { canManageOperations, canManageMaintenance, canManageChecklists, canManageAlarm, canManageSchedule } = storeToRefs(userStore)

    const areas = computed(() => STATISTICS_AREAS.filter(area => ({
        operations: canManageOperations.value,
        maintenance: canManageMaintenance.value,
        defects: canManageChecklists.value,
        alarm: canManageAlarm.value,
        schedule: canManageSchedule.value
    })[area]))

    /** GET /statistics/{endpoint} for the period; never throws (see useAPI). */
    const load = <T>(endpoint: string, period: StatisticsPeriod, extra: Record<string, string> = {}) => {
        const query = new URLSearchParams({ from: period.from, to: period.to, ...extra })
        return useAPI<T>(`/statistics/${endpoint}?${query}`, { method: 'GET' })
    }

    const formatNumber = (value: number | null | undefined, digits = 1) => value === null || value === undefined
        ? '–'
        : value.toLocaleString(locale.value, { maximumFractionDigits: digits })

    /** Durations given in hours: hours below two days, else days. */
    const formatHours = (hours: number | null | undefined) => {
        if (hours === null || hours === undefined) {
            return '–'
        }
        return hours < 48
            ? t('statistics.hours', { value: formatNumber(hours) })
            : t('statistics.days', { value: formatNumber(hours / 24) })
    }

    const formatDays = (days: number | null | undefined) => days === null || days === undefined ? '–' : t('statistics.days', { value: formatNumber(days) })

    /** "Mai 25" for 2025-05. */
    const monthLabel = (month: string) => {
        const [year, value] = month.split('-').map(Number)
        return new Date(year!, value! - 1, 1).toLocaleDateString(locale.value, { month: 'short', year: '2-digit' })
    }

    /** Short weekday name, 1 = Monday … 7 = Sunday (1 January 2024 was a Monday). */
    const weekdayLabel = (day: number) => new Date(2024, 0, day).toLocaleDateString(locale.value, { weekday: 'short' })

    const personName = (person: Person | null | undefined) => person?.name ?? t('common.unknownUser')

    return { areas, load, formatNumber, formatHours, formatDays, monthLabel, weekdayLabel, personName }
}
