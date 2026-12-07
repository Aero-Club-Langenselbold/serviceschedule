import { describe, expect, it } from 'vitest'
import { byCategory, itemFits, templateApplies } from '~/composables/useMaintenance'

const ask21 = { category: 'AIRCRAFT' as const, type: 'ASK 21' }
const winch = { category: 'OTHER' as const, type: 'Winde' }

describe('templateApplies', () => {
  it('applies a template without types to every aircraft/equipment of its category only', () => {
    const forAircraft = { category: 'AIRCRAFT' as const, aircraftTypes: [] }
    expect(templateApplies(forAircraft, ask21)).toBe(true)
    expect(templateApplies(forAircraft, winch)).toBe(false)
  })

  it('compares the types ignoring case', () => {
    expect(templateApplies({ category: 'AIRCRAFT', aircraftTypes: ['ask 21'] }, ask21)).toBe(true)
    expect(templateApplies({ category: 'AIRCRAFT', aircraftTypes: ['LS 8'] }, ask21)).toBe(false)
  })
})

describe('itemFits', () => {
  it('fits consumables everywhere and spare parts of the same category and types', () => {
    expect(itemFits({ kind: 'CONSUMABLE', category: null, aircraftTypes: [] }, winch)).toBe(true)
    expect(itemFits({ kind: 'SPARE_PART', category: 'AIRCRAFT', aircraftTypes: [] }, ask21)).toBe(true)
    expect(itemFits({ kind: 'SPARE_PART', category: 'AIRCRAFT', aircraftTypes: [] }, winch)).toBe(false)
    expect(itemFits({ kind: 'SPARE_PART', category: 'AIRCRAFT', aircraftTypes: ['LS 8'] }, ask21)).toBe(false)
    expect(itemFits({ kind: 'SPARE_PART', category: 'OTHER', aircraftTypes: ['Winde'] }, winch)).toBe(true)
  })

  it('fits consumables of a category like spare parts', () => {
    expect(itemFits({ kind: 'CONSUMABLE', category: 'OTHER', aircraftTypes: ['Winde'] }, winch)).toBe(true)
    expect(itemFits({ kind: 'CONSUMABLE', category: 'OTHER', aircraftTypes: [] }, ask21)).toBe(false)
    expect(itemFits({ kind: 'CONSUMABLE', category: 'AIRCRAFT', aircraftTypes: ['LS 8'] }, ask21)).toBe(false)
    expect(itemFits({ kind: 'CONSUMABLE', category: 'AIRCRAFT', aircraftTypes: [] }, null)).toBe(false)
  })

  it('offers no spare parts while no aircraft is chosen', () => {
    expect(itemFits({ kind: 'SPARE_PART', category: 'AIRCRAFT', aircraftTypes: [] }, null)).toBe(false)
    expect(itemFits({ kind: 'CONSUMABLE', category: null, aircraftTypes: [] }, undefined)).toBe(true)
  })
})

describe('byCategory', () => {
  it('sorts aircraft first, then vehicles and other equipment, each by registration', () => {
    const sorted = byCategory([
      { category: 'OTHER' as const, registration: 'Winde 1' },
      { category: 'AIRCRAFT' as const, registration: 'D-5678' },
      { category: 'VEHICLE' as const, registration: 'Lepo' },
      { category: 'AIRCRAFT' as const, registration: 'D-1234' }
    ])
    expect(sorted.map(item => item.registration)).toEqual(['D-1234', 'D-5678', 'Lepo', 'Winde 1'])
  })
})
