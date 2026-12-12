import { describe, expect, it } from 'vitest'
import { daysBetween, formatDay, weekdayOf } from '~/composables/useDays'

describe('calendar days', () => {
  it('lists every day, first and last one included', () => {
    expect(daysBetween('2028-02-28', '2028-03-01')).toEqual(['2028-02-28', '2028-02-29', '2028-03-01'])
    expect(daysBetween('2026-07-01', '2026-07-01')).toEqual(['2026-07-01'])
    expect(daysBetween('2026-07-02', '2026-07-01')).toEqual([])
  })

  it('skips or repeats no day when the clock changes', () => {
    expect(daysBetween('2026-03-28', '2026-03-30')).toEqual(['2026-03-28', '2026-03-29', '2026-03-30'])
    expect(daysBetween('2026-10-24', '2026-10-26')).toEqual(['2026-10-24', '2026-10-25', '2026-10-26'])
  })

  it('knows the weekday and formats the day itself, whatever the time zone of the browser', () => {
    expect(weekdayOf('2026-12-05')).toBe(6)
    expect(weekdayOf('2026-12-06')).toBe(0)
    expect(formatDay('2026-12-05', 'de-DE')).toBe('05.12.2026')
    expect(formatDay('2026-12-05', 'en-US', { weekday: 'short' })).toBe('Sat')
    expect(formatDay(null, 'de-DE')).toBe('')
  })
})
