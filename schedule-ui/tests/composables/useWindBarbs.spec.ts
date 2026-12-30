import { expect, it } from 'vitest'
import { barbName, barbParts, barbShape } from '~/composables/useWindBarbs'

it('counts flags, long and short strokes in steps of 5 kt', () => {
  expect(barbParts(2.4)).toEqual({ flags: 0, long: 0, short: 0 })
  expect(barbParts(2.6)).toEqual({ flags: 0, long: 0, short: 1 })
  expect(barbParts(12)).toEqual({ flags: 0, long: 1, short: 0 })
  expect(barbParts(47)).toEqual({ flags: 0, long: 4, short: 1 })
  expect(barbParts(48)).toEqual({ flags: 1, long: 0, short: 0 })
  expect(barbParts(65)).toEqual({ flags: 1, long: 1, short: 1 })
})

it('draws a circle for calm and strokes on the right side of a wind from the north', () => {
  expect(barbShape(1)).toEqual({ calm: true, lines: [], flags: [] })
  const { lines: [staff, first, second], calm } = barbShape(15)
  expect(calm).toBe(false)
  // the staff points to where the wind comes from, up in the picture
  expect(staff).toEqual([30, 30, 30, 5])
  expect(first![2]).toBeGreaterThan(30)
  expect(first![3]).toBeLessThan(first![1])
  expect(second![2] - 30).toBe((first![2] - 30) / 2)
  // 5 kt: the short stroke does not stand at the end
  expect(barbShape(5).lines[1]![1]).toBeGreaterThan(5)
  expect(barbShape(60)).toMatchObject({ flags: [expect.anything()], lines: [expect.anything(), expect.anything()] })
})

it('keeps the signs inside of their picture, however strong the wind is', () => {
  for (let knots = 5; knots <= 400; knots += 5) {
    const { lines, flags } = barbShape(knots)
    expect([...lines.flat(), ...flags.flat(2)].every(value => value >= 0 && value <= 60)).toBe(true)
    // no stroke below the place
    expect([...lines, ...flags.map(flag => flag.flat())].every(values => values[1]! <= 30)).toBe(true)
  }
  expect(barbName(12)).toBe('barb-10')
  expect(barbName(400)).toBe('barb-100')
})
