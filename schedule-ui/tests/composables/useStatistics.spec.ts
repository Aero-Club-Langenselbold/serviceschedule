import { expect, it } from 'vitest'
import { isIsoDay, matchingPreset, presetPeriod } from '~/composables/useStatistics'

const today = new Date(2026, 11, 1)

it ('Computes the periods of the presets', () => {
  expect(presetPeriod('currentYear', today)).toEqual({ from: '2026-01-01', to: '2026-12-31' })
  expect(presetPeriod('previousYear', today)).toEqual({ from: '2025-01-01', to: '2025-12-31' })
  expect(presetPeriod('last12Months', today)).toEqual({ from: '2026-01-01', to: '2026-12-01' })
  expect(presetPeriod('last12Months', new Date(2026, 2, 15))).toEqual({ from: '2025-04-01', to: '2026-03-15' })
})

it ('Recognises a preset in a period', () => {
  expect(matchingPreset({ from: '2025-01-01', to: '2025-12-31' }, today)).toBe('previousYear')
  expect(matchingPreset({ from: '2026-01-01', to: '2026-12-31' }, today)).toBe('currentYear')
  expect(matchingPreset({ from: '2025-02-01', to: '2025-12-31' }, today)).toBe('custom')
})

it ('Accepts ISO days only', () => {
  expect(isIsoDay('2025-01-31')).toBe(true)
  expect(isIsoDay('31.01.2025')).toBe(false)
  expect(isIsoDay(['2025-01-31'])).toBe(false)
})
