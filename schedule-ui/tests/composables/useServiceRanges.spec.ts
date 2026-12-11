import { describe, expect, it } from 'vitest'
import { formatServiceRange, isOnlyOnRequest, newParticipantService, parseRangeInput, participantServicesValid, serviceRangeError } from '~/composables/useServiceRanges'

const t = (key: string, params?: Record<string, unknown>) => `${key.split('.').pop()}${params ? JSON.stringify(params) : ''}`

describe('service ranges', () => {
  it ('accepts 0 ≤ min ≤ max ≤ 99 and no maximum', () => {
    expect(serviceRangeError(2, 5)).toBeNull()
    expect(serviceRangeError(0, 0)).toBeNull()
    expect(serviceRangeError(3, null)).toBeNull()
    expect(serviceRangeError(99, 99)).toBeNull()
    expect(serviceRangeError(null, 5)).toBe('invalidNumber')
    expect(serviceRangeError(Number.NaN, 5)).toBe('invalidNumber')
    expect(serviceRangeError(2, Number.NaN)).toBe('invalidNumber')
    expect(serviceRangeError(-1, 5)).toBe('invalidNumber')
    expect(serviceRangeError(1.5, 5)).toBe('invalidNumber')
    expect(serviceRangeError(100, null)).toBe('tooHigh')
    expect(serviceRangeError(2, 100)).toBe('tooHigh')
    expect(serviceRangeError(5, 4)).toBe('minAboveMax')
  })

  it ('reads typed numbers: empty is none, anything but digits is no number', () => {
    expect(parseRangeInput(' 4 ')).toBe(4)
    expect(parseRangeInput('')).toBeNull()
    expect(parseRangeInput(null)).toBeNull()
    expect(parseRangeInput(7)).toBe(7)
    expect(parseRangeInput('-1')).toBeNaN()
    expect(parseRangeInput('2,5')).toBeNaN()
  })

  it ('describes a range for people', () => {
    expect(formatServiceRange({ minAssignments: 0, maxAssignments: 0 }, t)).toBe('onlyOnRequest')
    expect(formatServiceRange({ minAssignments: 2, maxAssignments: 5 }, t)).toBe('between{"min":2,"max":5}')
    expect(formatServiceRange({ minAssignments: 3, maxAssignments: 3 }, t)).toBe('exactly{"count":3}')
    expect(formatServiceRange({ minAssignments: 2, maxAssignments: null }, t)).toBe('atLeast{"min":2}')
    expect(formatServiceRange({ minAssignments: 0, maxAssignments: null }, t)).toBe('unlimited')
  })

  it ('gives every new service its own copy of the range', () => {
    const service = { id: 's1', servicename: 'Flugleiter' } as any
    const first = newParticipantService(service)
    expect(first).toEqual({ participant: null, service, minAssignments: 2, maxAssignments: 5 })
    expect(newParticipantService(service, { minAssignments: 1, maxAssignments: null })).toMatchObject({ minAssignments: 1, maxAssignments: null })
    first.minAssignments = 4
    expect(newParticipantService(service).minAssignments).toBe(2)
    expect(isOnlyOnRequest({ maxAssignments: 0 })).toBe(true)
    expect(isOnlyOnRequest({ maxAssignments: null })).toBe(false)
    expect(participantServicesValid([first, { ...first, maxAssignments: 1 }])).toBe(false)
    expect(participantServicesValid(undefined)).toBe(true)
  })
})
