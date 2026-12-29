import { beforeEach, describe, expect, it } from 'vitest'
import de from '~/i18n/locales/de-DE'
import { AIRSPACE_GROUPS, type MapInfo } from '~/types/flight-preparation'

beforeEach(() => localStorage.clear())

describe('limits', () => {
  it('always say what they refer to', () => {
    expect(formatLimit({ value: 0, unit: 'FT', datum: 'GND' })).toBe('GND')
    expect(formatLimit({ value: 0, unit: 'FT', datum: 'MSL' })).toBe('0 ft MSL')
    expect(formatLimit({ value: 1000, unit: 'FT', datum: 'GND' })).toBe('1000 ft AGL')
    expect(formatLimit({ value: 762, unit: 'M', datum: 'MSL' })).toBe('762 m MSL')
    expect(formatLimit({ value: 100, unit: 'FL', datum: 'STD' })).toBe('FL 100')
  })

  it('are translated into metres where they are none', () => {
    expect(limitInMetres({ value: 2500, unit: 'FT', datum: 'MSL' }, 'en-US')).toBe('≈ 760 m')
    expect(limitInMetres({ value: 100, unit: 'FL', datum: 'STD' }, 'de-DE')).toBe('≈ 3.050 m')
    expect(limitInMetres({ value: 0, unit: 'FT', datum: 'GND' }, 'de-DE')).toBeNull()
    expect(limitInMetres({ value: 500, unit: 'M', datum: 'MSL' }, 'de-DE')).toBeNull()
    expect(compareLimits({ value: 65, unit: 'FL', datum: 'STD' }, { value: 1500, unit: 'M', datum: 'MSL' })).toBeGreaterThan(0)
  })
})

it('shows times in local time and UTC, with the day where it differs', () => {
  expect(formatTimes('2026-12-01T03:20:00Z', 'de-DE', 'Europe/Berlin')).toBe('01.12.2026, 04:20 (03:20 UTC)')
  expect(formatTimes('2026-06-30T22:30:00Z', 'de-DE', 'Europe/Berlin')).toBe('01.07.2026, 00:30 (30.06.2026, 22:30 UTC)')
})

describe('the consent for the maps', () => {
  const info = (baseMap: string | null, terrain: string | null) => ref({ baseMap, terrain } as MapInfo)

  it('is asked for once per provider', () => {
    const map = info('https://a.example.org/style', 'https://b.example.org/tiles.json')
    const consent = useMapConsent(map)
    expect(consent.hosts.value).toEqual(['a.example.org', 'b.example.org'])
    expect(consent.given.value).toBe(false)
    consent.agree()
    expect(consent.given.value).toBe(true)
    // another address of the same provider, fewer providers, another provider
    expect(useMapConsent(info('https://a.example.org/other', null)).given.value).toBe(true)
    expect(useMapConsent(info('https://c.example.org/style', null)).given.value).toBe(false)
    consent.withdraw()
    expect(useMapConsent(map).given.value).toBe(false)
  })

  it('is not needed where nothing is loaded from others', () => {
    expect(useMapConsent(info(null, null)).given.value).toBe(true)
    expect(useMapConsent(ref(null)).given.value).toBe(false)
  })

  it('survives broken storage', () => {
    localStorage.setItem('flightPreparation.mapHosts', '{')
    localStorage.setItem('flightPreparation.position', 'x')
    expect(useMapConsent(info('https://a.example.org/', null)).given.value).toBe(false)
    expect(storedPosition().zoom).toBe(7)
  })
})

it('has a colour and a name for every group', async () => {
  const texts = (await (de as any)('')).flightPrep.groups
  for (const group of AIRSPACE_GROUPS) {
    expect(AIRSPACE_COLORS[group]).toMatch(/^--color-/)
    expect(texts[group]).toBeTruthy()
  }
})
