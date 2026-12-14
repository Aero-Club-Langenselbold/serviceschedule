import { describe, expect, it } from 'vitest'

describe('short address of a club', () => {
  it('is suggested from the name', () => {
    expect(slugOf('Flugsportverein Köln-Süd e.V.')).toBe('flugsportverein-koeln-sued-e-v')
    expect(slugOf('  Aéro Club  ')).toBe('aero-club')
    expect(slugOf('!!!')).toBe('')
    const long = slugOf(`${'a'.repeat(49)} b`)
    expect(isSlug(long)).toBe(true)
    expect(long.length).toBeLessThanOrEqual(50)
  })

  it('has lower case letters, digits and single hyphens', () => {
    expect(['fsv', 'fsv-2', 'a1'].every(isSlug)).toBe(true)
    expect(['', 'FSV', '-fsv', 'fsv-', 'a--b', 'köln', 'a b'].some(isSlug)).toBe(false)
  })
})
