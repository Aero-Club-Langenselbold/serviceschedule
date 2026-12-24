import { describe, expect, it } from 'vitest'
import { CHECKLIST_STATE_CLASSES, checklistState } from '~/composables/useOperations'

describe('checklistState', () => {
  it ('tells how far the checklist of today is', () => {
    expect(checklistState(false, null)).toBeNull()
    expect(checklistState(true, null)).toBe('NOT_STARTED')
    expect(checklistState(true, { status: 'IN_PROGRESS' })).toBe('IN_PROGRESS')
    expect(checklistState(true, { status: 'SUBMITTED' })).toBe('SUBMITTED')
    expect(checklistState(true, { status: 'APPROVED' })).toBe('DONE')
    // without approval it is done once confirmed
    expect(checklistState(true, { status: 'COMPLETED' })).toBe('DONE')
  })

  it ('colours red, orange, blue and green', () => {
    expect(CHECKLIST_STATE_CLASSES.NOT_STARTED).toContain('bg-error')
    expect(CHECKLIST_STATE_CLASSES.IN_PROGRESS).toContain('bg-orange')
    expect(CHECKLIST_STATE_CLASSES.SUBMITTED).toContain('bg-info')
    expect(CHECKLIST_STATE_CLASSES.DONE).toContain('bg-success')
  })
})
