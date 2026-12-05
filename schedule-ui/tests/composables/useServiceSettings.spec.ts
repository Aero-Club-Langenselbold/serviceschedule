import { describe, expect, it } from 'vitest'
import type { Settings } from '~/types/settings'

const setting = (overrides: Partial<Settings> = {}): Settings => ({
    rangeFrom: '04-01', rangeTo: '10-15', mandatoryAssignees: 2,
    saturdays: true, sundays: false, publicHolidays: false, startTime: '09:00', endTime: '17:00',
    ...overrides
})
const utc = (date: string) => new Date(`${date}T00:00:00.000Z`)

describe('useServiceSettings', () => {
    it('accepts days of the year including the leap day', () => {
        expect(isDayOfYear('04-01')).toBe(true)
        expect(isDayOfYear('02-29')).toBe(true)
        expect(isDayOfYear('12-31')).toBe(true)
        expect(isDayOfYear('02-30')).toBe(false)
        expect(isDayOfYear('04-31')).toBe(false)
        expect(isDayOfYear('13-01')).toBe(false)
        expect(isDayOfYear('')).toBe(false)
        expect(isDayOfYear(undefined)).toBe(false)
    })

    it('includes both ends of a range', () => {
        expect(rangeIncludes('04-01', '10-15', '04-01')).toBe(true)
        expect(rangeIncludes('04-01', '10-15', '10-15')).toBe(true)
        expect(rangeIncludes('04-01', '10-15', '10-16')).toBe(false)
        expect(rangeIncludes('04-01', '10-15', '03-31')).toBe(false)
    })

    it('runs over the turn of the year when the end lies before the start', () => {
        expect(rangeWrapsYear('11-01', '02-29')).toBe(true)
        expect(rangeIncludes('11-01', '02-29', '12-24')).toBe(true)
        expect(rangeIncludes('11-01', '02-29', '02-28')).toBe(true)
        expect(rangeIncludes('11-01', '02-29', '03-01')).toBe(false)
        expect(rangeIncludes('11-01', '02-29', '10-31')).toBe(false)
    })

    it('finds the setting for a day of the plan by range and kind of day', () => {
        const summer = setting()
        const winter = setting({ rangeFrom: '10-16', rangeTo: '03-31', mandatoryAssignees: 1, sundays: true })
        // 2027-10-15 is a Friday, the plan editor treats it as public holiday only if listed as such
        expect(settingFor([summer, winter], utc('2027-10-16'), 'saturdays')).toBe(winter)
        expect(settingFor([summer, winter], utc('2027-10-09'), 'saturdays')).toBe(summer)
        expect(settingFor([summer, winter], utc('2027-10-10'), 'sundays')).toBeUndefined()
        expect(settingFor([summer, winter], utc('2027-01-03'), 'sundays')).toBe(winter)
        expect(settingFor([summer], utc('2027-10-15'), 'publicHolidays')).toBeUndefined()
    })

    it('ignores settings without a complete range', () => {
        expect(settingFor([setting({ rangeFrom: '' })], utc('2027-05-01'), 'saturdays')).toBeUndefined()
    })

    it('splits a range over the turn of the year into two segments', () => {
        expect(rangeSegments('01-01', '12-31')).toEqual([{ start: 0, end: 366 }])
        expect(rangeSegments('04-01', '04-01')).toEqual([{ start: 91, end: 92 }])
        expect(rangeSegments('12-01', '01-31')).toEqual([{ start: 0, end: 31 }, { start: 335, end: 366 }])
        expect(rangeSegments('', '01-31')).toEqual([])
    })

    it('reports settings that apply to the same days', () => {
        const summer = setting()
        expect(settingsOverlap(summer, setting({ rangeFrom: '10-15', rangeTo: '12-31' }))).toBe(true)
        expect(settingsOverlap(summer, setting({ rangeFrom: '10-16', rangeTo: '03-31' }))).toBe(false)
        expect(settingsOverlap(summer, setting({ saturdays: false, sundays: true }))).toBe(false)
        expect(settingsOverlap(summer, setting({ rangeFrom: '12-01', rangeTo: '04-01' }))).toBe(true)
        expect([...overlappingSettings([summer, setting({ sundays: true, saturdays: false }), setting({ rangeFrom: '05-01', rangeTo: '05-31' })])]).toEqual([0, 2])
    })

    it('sorts settings by the start of their range', () => {
        const sorted = sortSettings([setting({ rangeFrom: '10-16' }), setting({ rangeFrom: '04-01', startTime: '13:00' }), setting({ rangeFrom: '04-01' })])
        expect(sorted.map(s => `${s.rangeFrom} ${s.startTime}`)).toEqual(['04-01 09:00', '04-01 13:00', '10-16 09:00'])
    })

    it('formats days of the year and times', () => {
        expect(formatDayOfYear('04-01', 'de-DE')).toBe('01.04.')
        expect(formatDayOfYear('02-29', 'de-DE')).toBe('29.02.')
        expect(formatServiceTime('09:00:00')).toBe('09:00')
        expect(formatServiceTime(null)).toBe('')
    })

    it('knows the length of every month', () => {
        expect(daysInMonth(2)).toBe(29)
        expect(daysInMonth(4)).toBe(30)
        expect(daysInMonth(12)).toBe(31)
    })

    it('lists the twelve months', () => {
        const months = useMonthItems()
        expect(months.value.map(m => m.value)).toEqual(['01', '02', '03', '04', '05', '06', '07', '08', '09', '10', '11', '12'])
        expect(months.value[0]!.start).toBe(0)
        expect(months.value[2]!.start).toBe(60)
    })
})
