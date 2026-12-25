import { describe, expect, it } from 'vitest'
import type { AircraftSchema, DefectZone } from '~/types/maintenance'
import {
  SCHEMA_ENGINES, SCHEMA_LANDING_GEARS, SCHEMA_PRESETS, SCHEMA_SEATS, SCHEMA_TAILS, SCHEMA_VIEWS, SCHEMA_WING_POSITIONS, SCHEMA_WING_SPANS,
  locationAt, placeLocation, positionWords, schemaDrawing, schemaZones
} from '~/composables/useAircraftSchema'

const glider = SCHEMA_PRESETS.gliderSingle!

/** Every combination of what decides the parts (span and seats vary along), with the switches on and off together. */
const everySchema = (): AircraftSchema[] => SCHEMA_ENGINES.flatMap(engine => SCHEMA_TAILS.flatMap(tail => SCHEMA_WING_POSITIONS.flatMap(wingPosition =>
  SCHEMA_LANDING_GEARS.flatMap((landingGear, index) => [true, false].map(on => ({
    engine, tail, wingPosition, landingGear, wingSpan: SCHEMA_WING_SPANS[index % 3]!, seats: SCHEMA_SEATS[(index + (on ? 1 : 0)) % 3]!,
    winglets: on, flaps: on, airbrakes: !on, wingStruts: on
  }))))))

const drawnZones = (schema: AircraftSchema) => {
  const drawing = schemaDrawing(schema)
  return new Set(SCHEMA_VIEWS.flatMap(view => drawing[view].shapes.map(shape => shape.zone)))
}

describe('The drawing of a schema', () => {
  it('Draws exactly the parts the server accepts, every one in some view', () => {
    for (const schema of everySchema()) {
      expect([...drawnZones(schema)].sort(), JSON.stringify(schema)).toEqual([...schemaZones(schema)].sort())
    }
  })

  it('Shows only the parts of one side from that side', () => {
    const drawing = schemaDrawing({ ...SCHEMA_PRESETS.highWingStruts!, flaps: true })
    const left = drawing.LEFT.shapes.map(shape => shape.zone)
    const right = drawing.RIGHT.shapes.map(shape => shape.zone)
    expect(left).toContain('WING_LEFT')
    expect(left.some(zone => zone.endsWith('_RIGHT'))).toBe(false)
    expect(right.some(zone => zone.endsWith('_LEFT'))).toBe(false)
    // the canopy is seen from above but not from below, the wheels from below but not from above
    expect(drawing.TOP.shapes.map(shape => shape.zone)).toContain('CANOPY')
    expect(drawing.BOTTOM.shapes.map(shape => shape.zone)).not.toContain('CANOPY')
    expect(drawing.TOP.shapes.map(shape => shape.zone)).not.toContain('MAIN_GEAR_LEFT')
    expect(drawing.BOTTOM.shapes.map(shape => shape.zone)).toContain('MAIN_GEAR_LEFT')
    // struts are below a high wing
    expect(drawing.BOTTOM.shapes.map(shape => shape.zone)).toContain('STRUT_LEFT')
    expect(drawing.TOP.shapes.map(shape => shape.zone)).not.toContain('STRUT_LEFT')
  })

  it('Puts the left wing on the left from above and on the right from below', () => {
    const drawing = schemaDrawing(glider)
    const top = placeLocation(drawing, { view: 'TOP', zone: 'WING_LEFT', u: 1, v: 0.5 })!
    const bottom = placeLocation(drawing, { view: 'BOTTOM', zone: 'WING_LEFT', u: 1, v: 0.5 })!
    expect(top.x).toBeLessThan(0)
    expect(bottom.x).toBeGreaterThan(0)
    // the nose points left on the left side and right on the right side
    expect(placeLocation(drawing, { view: 'LEFT', zone: 'NOSE', u: 0, v: 0.5 })!.x).toBeLessThan(placeLocation(drawing, { view: 'LEFT', zone: 'TAIL_BOOM', u: 1, v: 0.5 })!.x)
    expect(placeLocation(drawing, { view: 'RIGHT', zone: 'NOSE', u: 0, v: 0.5 })!.x).toBeGreaterThan(placeLocation(drawing, { view: 'RIGHT', zone: 'TAIL_BOOM', u: 1, v: 0.5 })!.x)
  })
})

describe('A location', () => {
  it('Is the point within its part and comes back to the same point', () => {
    const drawing = schemaDrawing(glider)
    const placed = placeLocation(drawing, { view: 'TOP', zone: 'WING_RIGHT', u: 0.75, v: 0.25 })!
    const location = locationAt(drawing, 'TOP', 'WING_RIGHT', [placed.x, placed.y])!
    expect(location).toEqual({ view: 'TOP', zone: 'WING_RIGHT', u: 0.75, v: 0.25 })
    // points beyond the part (a tapered tip) stay within it
    const outside = locationAt(drawing, 'TOP', 'WING_RIGHT', [placed.x + 1000, placed.y])!
    expect(outside.u).toBe(1)
  })

  it('Stays on its part when the span changes', () => {
    const location = { view: 'TOP' as const, zone: 'WING_LEFT' as DefectZone, u: 0.5, v: 0.5 }
    const long = schemaDrawing(glider)
    const short = schemaDrawing({ ...glider, wingSpan: 'SHORT' })
    const onLong = placeLocation(long, location)!
    const onShort = placeLocation(short, location)!
    expect(onShort.x).toBeGreaterThan(onLong.x)
    expect(locationAt(short, 'TOP', 'WING_LEFT', [onShort.x, onShort.y])).toEqual(location)
  })

  it('Goes to the part it belongs to when its part is no longer drawn', () => {
    const withWinglets = { view: 'TOP' as const, zone: 'WINGLET_LEFT' as DefectZone, u: 0.3, v: 0.5 }
    const placed = placeLocation(schemaDrawing(glider), withWinglets)!
    expect(placed.zone).toBe('WING_LEFT')
    expect(placed.approximate).toBe(true)
    // at the tip of the wing
    const tip = placeLocation(schemaDrawing(glider), { view: 'TOP', zone: 'WING_LEFT', u: 1, v: 0.5 })!
    expect(placed.x).toBe(tip.x)
    // a V tail stands in for an ordinary one
    expect(placeLocation(schemaDrawing(SCHEMA_PRESETS.gliderVTail!), { view: 'TOP', zone: 'ELEVATOR_RIGHT', u: 0.5, v: 0.5 })!.zone).toBe('RUDDERVATOR_RIGHT')
    // nothing fits: the wheel of a glider seen from above
    expect(placeLocation(schemaDrawing(glider), { view: 'TOP', zone: 'MAIN_GEAR_LEFT', u: 0.5, v: 0.5 })!.zone).toBe('FUSELAGE')
  })

  it('Names its position within the part', () => {
    const drawing = schemaDrawing(glider)
    expect(positionWords(drawing, { view: 'TOP', zone: 'WING_LEFT', u: 0.9, v: 0.05 })).toEqual(['tip', 'leadingEdge'])
    expect(positionWords(drawing, { view: 'BOTTOM', zone: 'WING_RIGHT', u: 0.1, v: 0.5 })).toEqual(['root'])
    expect(positionWords(drawing, { view: 'LEFT', zone: 'FIN', u: 0.9, v: 0.95 })).toEqual(['high', 'trailingEdge'])
    expect(positionWords(drawing, { view: 'TOP', zone: 'FUSELAGE', u: 0.1, v: 0.9 })).toEqual(['front', 'right'])
    expect(positionWords(drawing, { view: 'LEFT', zone: 'TAIL_BOOM', u: 0.5, v: 0.1 })).toEqual(['middleLength', 'upper'])
    // control surfaces are narrow strips: only along the span
    expect(positionWords(drawing, { view: 'TOP', zone: 'AILERON_LEFT', u: 0.5, v: 0.9 })).toEqual(['middleSpan'])
    expect(positionWords(drawing, { view: 'BOTTOM', zone: 'MAIN_WHEEL', u: 0.5, v: 0.5 })).toEqual([])
  })
})
