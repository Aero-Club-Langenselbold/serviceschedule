import type {
    AircraftSchema, DefectLocation, DefectZone, SchemaEngine, SchemaLandingGear, SchemaSeats, SchemaTail, SchemaView, SchemaWingPosition, SchemaWingSpan
} from '~/types/maintenance'

/*
 * The uniform schematic drawing of an aircraft, drawn from its schema (a few properties, not a picture), and the locations of
 * defects on it. Every part is a zone (DefectZone of the backend, MaintenanceAircraftSchema#zones mirrors schemaZones); a location
 * is a point within its part, relative to the frame of the part (not to the picture), so it stays on the part when the schema
 * changes (e.g. a longer span).
 *
 * Model coordinates: x from the nose (0) to the end of the fuselage (100); from above/below y to the right of the pilot, from the
 * side z downwards. The views turn them into the picture: from above the nose points up and the left wing is on the left, from
 * below the left wing is on the right; the left side has the nose on the left, the right side on the right.
 */

export const SCHEMA_VIEWS: SchemaView[] = ['TOP', 'BOTTOM', 'LEFT', 'RIGHT']
export const SCHEMA_ENGINES: SchemaEngine[] = ['NONE', 'RETRACTABLE', 'FES', 'NOSE']
export const SCHEMA_TAILS: SchemaTail[] = ['T', 'CROSS', 'CONVENTIONAL', 'V']
export const SCHEMA_WING_POSITIONS: SchemaWingPosition[] = ['HIGH', 'MID', 'LOW']
export const SCHEMA_WING_SPANS: SchemaWingSpan[] = ['LONG', 'MEDIUM', 'SHORT']
export const SCHEMA_SEATS: SchemaSeats[] = ['SINGLE', 'TANDEM', 'SIDE_BY_SIDE']
export const SCHEMA_LANDING_GEARS: SchemaLandingGear[] = ['CENTRAL', 'CENTRAL_NOSE', 'TRICYCLE', 'TAILDRAGGER']

/** Starting points of the form (names: maintenance.schema.presets.*), no types or makers. */
export const SCHEMA_PRESETS: Record<string, AircraftSchema> = {
    gliderSingle: { engine: 'NONE', tail: 'T', wingPosition: 'MID', wingSpan: 'LONG', seats: 'SINGLE', landingGear: 'CENTRAL', winglets: false, flaps: false, airbrakes: true, wingStruts: false },
    gliderSingleCross: { engine: 'NONE', tail: 'CROSS', wingPosition: 'MID', wingSpan: 'LONG', seats: 'SINGLE', landingGear: 'CENTRAL', winglets: false, flaps: false, airbrakes: true, wingStruts: false },
    gliderFlaps: { engine: 'NONE', tail: 'T', wingPosition: 'MID', wingSpan: 'LONG', seats: 'SINGLE', landingGear: 'CENTRAL', winglets: true, flaps: true, airbrakes: true, wingStruts: false },
    gliderVTail: { engine: 'NONE', tail: 'V', wingPosition: 'MID', wingSpan: 'LONG', seats: 'SINGLE', landingGear: 'CENTRAL', winglets: false, flaps: false, airbrakes: true, wingStruts: false },
    gliderTandem: { engine: 'NONE', tail: 'T', wingPosition: 'MID', wingSpan: 'LONG', seats: 'TANDEM', landingGear: 'CENTRAL_NOSE', winglets: false, flaps: false, airbrakes: true, wingStruts: false },
    motorGliderRetractable: { engine: 'RETRACTABLE', tail: 'T', wingPosition: 'MID', wingSpan: 'LONG', seats: 'TANDEM', landingGear: 'CENTRAL_NOSE', winglets: true, flaps: false, airbrakes: true, wingStruts: false },
    motorGliderFes: { engine: 'FES', tail: 'T', wingPosition: 'MID', wingSpan: 'LONG', seats: 'SINGLE', landingGear: 'CENTRAL', winglets: true, flaps: false, airbrakes: true, wingStruts: false },
    touringMotorGlider: { engine: 'NOSE', tail: 'T', wingPosition: 'LOW', wingSpan: 'MEDIUM', seats: 'SIDE_BY_SIDE', landingGear: 'TAILDRAGGER', winglets: false, flaps: false, airbrakes: true, wingStruts: false },
    lowWing: { engine: 'NOSE', tail: 'CONVENTIONAL', wingPosition: 'LOW', wingSpan: 'SHORT', seats: 'SIDE_BY_SIDE', landingGear: 'TRICYCLE', winglets: false, flaps: true, airbrakes: false, wingStruts: false },
    lowWingTaildragger: { engine: 'NOSE', tail: 'CONVENTIONAL', wingPosition: 'LOW', wingSpan: 'SHORT', seats: 'SIDE_BY_SIDE', landingGear: 'TAILDRAGGER', winglets: false, flaps: true, airbrakes: false, wingStruts: false },
    highWingStruts: { engine: 'NOSE', tail: 'CONVENTIONAL', wingPosition: 'HIGH', wingSpan: 'SHORT', seats: 'TANDEM', landingGear: 'TAILDRAGGER', winglets: false, flaps: false, airbrakes: false, wingStruts: true }
}

export const SCHEMA_PRESET_KEYS = Object.keys(SCHEMA_PRESETS)

/** The parts the drawing of the schema has; the server accepts locations on these only (MaintenanceAircraftSchema#zones). */
export const schemaZones = (schema: AircraftSchema): Set<DefectZone> => {
    const zones = new Set<DefectZone>(['WING_LEFT', 'WING_RIGHT', 'AILERON_LEFT', 'AILERON_RIGHT', 'NOSE', 'COCKPIT', 'CANOPY', 'FUSELAGE', 'TAIL_BOOM'])
    const add = (...more: DefectZone[]) => more.forEach(zone => zones.add(zone))
    if (schema.tail === 'V') {
        add('VTAIL_LEFT', 'VTAIL_RIGHT', 'RUDDERVATOR_LEFT', 'RUDDERVATOR_RIGHT')
    } else {
        add('FIN', 'RUDDER', 'STABILIZER_LEFT', 'STABILIZER_RIGHT', 'ELEVATOR_LEFT', 'ELEVATOR_RIGHT')
    }
    if (schema.flaps) {
        add('FLAP_LEFT', 'FLAP_RIGHT')
    }
    if (schema.airbrakes) {
        add('AIRBRAKE_LEFT', 'AIRBRAKE_RIGHT')
    }
    if (schema.winglets) {
        add('WINGLET_LEFT', 'WINGLET_RIGHT')
    }
    if (schema.wingStruts) {
        add('STRUT_LEFT', 'STRUT_RIGHT')
    }
    if (schema.engine === 'NOSE') {
        add('COWLING', 'PROPELLER')
    } else if (schema.engine === 'FES') {
        add('PROPELLER')
    } else if (schema.engine === 'RETRACTABLE') {
        add('ENGINE_BAY')
    }
    switch (schema.landingGear) {
        case 'CENTRAL': add('MAIN_WHEEL', 'TAIL_WHEEL'); break
        case 'CENTRAL_NOSE': add('MAIN_WHEEL', 'NOSE_WHEEL', 'TAIL_WHEEL'); break
        case 'TRICYCLE': add('NOSE_WHEEL', 'MAIN_GEAR_LEFT', 'MAIN_GEAR_RIGHT'); break
        case 'TAILDRAGGER': add('MAIN_GEAR_LEFT', 'MAIN_GEAR_RIGHT', 'TAIL_WHEEL'); break
    }
    return zones
}

/**
 * Where a location goes when its part is no longer in the drawing (the schema changed): the part it belongs to. A winglet goes
 * to the tip of its wing; the parts of a V tail and of an ordinary tail stand in for each other.
 */
export const ZONE_FALLBACK: Partial<Record<DefectZone, DefectZone>> = {
    AILERON_LEFT: 'WING_LEFT', AILERON_RIGHT: 'WING_RIGHT', FLAP_LEFT: 'WING_LEFT', FLAP_RIGHT: 'WING_RIGHT',
    AIRBRAKE_LEFT: 'WING_LEFT', AIRBRAKE_RIGHT: 'WING_RIGHT', WINGLET_LEFT: 'WING_LEFT', WINGLET_RIGHT: 'WING_RIGHT',
    STRUT_LEFT: 'WING_LEFT', STRUT_RIGHT: 'WING_RIGHT',
    STABILIZER_LEFT: 'VTAIL_LEFT', STABILIZER_RIGHT: 'VTAIL_RIGHT', ELEVATOR_LEFT: 'RUDDERVATOR_LEFT', ELEVATOR_RIGHT: 'RUDDERVATOR_RIGHT',
    VTAIL_LEFT: 'STABILIZER_LEFT', VTAIL_RIGHT: 'STABILIZER_RIGHT', RUDDERVATOR_LEFT: 'ELEVATOR_LEFT', RUDDERVATOR_RIGHT: 'ELEVATOR_RIGHT',
    FIN: 'TAIL_BOOM', RUDDER: 'TAIL_BOOM',
    COWLING: 'NOSE', PROPELLER: 'NOSE', ENGINE_BAY: 'FUSELAGE',
    MAIN_WHEEL: 'FUSELAGE', NOSE_WHEEL: 'NOSE', TAIL_WHEEL: 'TAIL_BOOM', MAIN_GEAR_LEFT: 'FUSELAGE', MAIN_GEAR_RIGHT: 'FUSELAGE'
}

/**
 * How the frame of a part lies: span = from the root (u 0) to the tip, v from the leading to the trailing edge (wings and tail
 * surfaces from above/below); length = u from the nose to the tail, v across (from above/below from left to right, from the
 * side from top to bottom); height = u from the bottom to the top, v from the leading to the trailing edge (fin, winglet and
 * V tail from the side); none = small parts without position.
 */
type FrameMode = 'span' | 'length' | 'height' | 'none'
/** How the part is drawn. */
export type ShapeKind = 'structure' | 'control' | 'canopy' | 'gear' | 'engine'
type Point = [number, number]

type Frame = { origin: Point, u: Point, v: Point }

export type SchemaShape = {
    zone: DefectZone
    kind: ShapeKind
    /** SVG path in the coordinates of the picture. */
    d: string
    mode: FrameMode
    /** Whether the position names leading/trailing edge (not for narrow strips like control surfaces). */
    chord: boolean
    /** In model coordinates of the view. */
    frame: Frame
}

export type SchemaViewDrawing = {
    view: SchemaView
    viewBox: string
    shapes: SchemaShape[]
}

export type SchemaDrawing = Record<SchemaView, SchemaViewDrawing>

/** A location as it is shown: the point in the picture of its view, approximate when its part is no longer drawn. */
export type PlacedLocation = { x: number, y: number, zone: DefectZone, approximate: boolean }

// --- geometry

const SPANS: Record<SchemaWingSpan, { half: number, root: number, tip: number }> = {
    LONG: { half: 105, root: 13, tip: 5.5 },
    MEDIUM: { half: 78, root: 15, tip: 8 },
    SHORT: { half: 52, root: 16, tip: 14 }
}

/** Linear interpolation through points sorted by x. */
const interpolate = (points: Point[], x: number) => {
    if (x <= points[0]![0]) {
        return points[0]![1]
    }
    for (let i = 1; i < points.length; i++) {
        const [x1, y1] = points[i]!
        const [x0, y0] = points[i - 1]!
        if (x <= x1) {
            return y0 + (y1 - y0) * (x - x0) / (x1 - x0)
        }
    }
    return points[points.length - 1]![1]
}

/** Values of x from a to b, at most a step of 1 apart, both included. */
const steps = (a: number, b: number) => {
    const count = Math.max(1, Math.ceil(Math.abs(b - a)))
    return Array.from({ length: count + 1 }, (_, i) => a + (b - a) * i / count)
}

const ellipse = (cx: number, cy: number, rx: number, ry: number, count = 20): Point[] =>
    Array.from({ length: count }, (_, i) => [cx + rx * Math.cos(2 * Math.PI * i / count), cy + ry * Math.sin(2 * Math.PI * i / count)])

const quad = (a: Point, b: Point, c: Point, d: Point): Point[] => [a, b, c, d]

const lerp = (a: Point, b: Point, t: number): Point => [a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t]

/** Everything the views share: the shape of fuselage and wing. */
const layout = (schema: AircraftSchema) => {
    const nose = schema.engine === 'NOSE'
    const wide = schema.seats === 'SIDE_BY_SIDE'
    const span = SPANS[schema.wingSpan]
    const canopy: Point = nose
        ? { SINGLE: [20, 34], TANDEM: [19, 40], SIDE_BY_SIDE: [20, 36] }[schema.seats] as Point
        : { SINGLE: [8, 26], TANDEM: [7, 33], SIDE_BY_SIDE: [9, 28] }[schema.seats] as Point
    const wingLE = nose ? 26 : schema.seats === 'TANDEM' ? 34 : 30

    // half the width of the fuselage seen from above
    let width: Point[] = wide
        ? [[0, 0], [1, 2], [4, 3.8], [8, 5], [12, 5.6], [30, 5.6], [40, 4.2], [55, 2.4], [75, 1.4], [100, 0.8]]
        : schema.seats === 'TANDEM'
            ? [[0, 0], [1, 1.4], [3, 2.4], [6, 3.1], [10, 3.5], [32, 3.4], [40, 2.8], [50, 2.1], [65, 1.4], [85, 1.0], [100, 0.6]]
            : [[0, 0], [1, 1.4], [3, 2.4], [6, 3.1], [10, 3.4], [24, 3.4], [34, 3.0], [45, 2.2], [60, 1.5], [80, 1.0], [100, 0.6]]
    // top and bottom of the fuselage seen from the side (z downwards)
    let top: Point[] = [[0, 0], [1, -1.4], [3, -2.6], [6, -3.4], [canopy[0], -3.8], [canopy[1] + 2, -3.8], [50, -2.6], [80, -1.6], [100, -1.2]]
    let bottom: Point[] = [[0, 0], [1, 1.6], [3, 2.8], [7, 3.8], [14, 4.4], [32, 4.4], [45, 3.2], [60, 2.2], [80, 1.4], [100, 0.9]]
    if (wide) {
        top = top.map(([x, z]) => [x, x > 3 && x < 60 ? z - 0.6 : z])
        bottom = bottom.map(([x, z]) => [x, x > 3 && x < 60 ? z + 0.6 : z])
    }
    if (nose) {
        // a blunt engine cowling instead of a pointed nose
        const front = (points: Point[], replacement: Point[]) => [...replacement, ...points.filter(([x]) => x > replacement[replacement.length - 1]![0])]
        width = front(width, [[0, 3.2], [4, 4.4], [12, Math.max(interpolate(width, 12), 4.8)]])
        top = front(top, [[0, -3.0], [4, -4.0], [14, -4.4]])
        bottom = front(bottom, [[0, 3.2], [4, 4.4], [14, 4.8], [35, 4.6]])
        // a fuselage that tapers less than the one of a glider
        const fuller = (points: Point[], factor: number) => points.map(([x, value]): Point => [x, x > 35 ? value * (1 + factor * Math.min(1, (x - 35) / 30)) : value])
        width = fuller(width, 0.6)
        top = fuller(top, 0.5)
        bottom = fuller(bottom, 0.5)
    }
    // under a high wing the cabin reaches up to the wing, its windows are in its sides
    const cabin = schema.wingPosition === 'HIGH'
    if (cabin) {
        top = top.map(([x, z]): Point => [x, x >= canopy[0] - 2 && x <= canopy[1] + 2 ? z - 2.6 : z])
    }
    const halfWidth = (x: number) => interpolate(width, x)
    const topAt = (x: number) => interpolate(top, x)
    const bottomAt = (x: number) => interpolate(bottom, x)

    const cockpitEnd = canopy[1] + 2
    const fuselageEnd = Math.max(wingLE + span.root + 6, cockpitEnd + 8)
    const noseEnd = nose ? 14 : canopy[0]

    const rootY = halfWidth(wingLE + span.root / 2)
    const leAt = (s: number) => wingLE + s * (span.root - span.tip) * 0.3
    const chordAt = (s: number) => span.root + s * (span.tip - span.root)
    const yAt = (s: number) => rootY + s * (span.half - rootY)

    const tailX = schema.tail === 'T' ? 90 : schema.tail === 'CROSS' ? 87 : 86
    const stabHalf = schema.wingSpan === 'SHORT' ? 17 : schema.wingSpan === 'MEDIUM' ? 15 : 14
    const finHeight = schema.wingSpan === 'LONG' ? 18 : 15

    return { nose, cabin, span, canopy, wingLE, halfWidth, topAt, bottomAt, cockpitEnd, fuselageEnd, noseEnd, rootY, leAt, chordAt, yAt, tailX, stabHalf, finHeight }
}

type Layout = ReturnType<typeof layout>

type ModelShape = { zone: DefectZone, kind: ShapeKind, polygons: Point[][], mode: FrameMode, chord?: boolean }

/** From above/below: a piece of the fuselage from x0 to x1, its width scaled by factor. */
const fuselagePiece = (l: Layout, x0: number, x1: number, factor = 1): Point[] => [
    ...steps(x0, x1).map((x): Point => [x, l.halfWidth(x) * factor]),
    ...steps(x1, x0).map((x): Point => [x, -l.halfWidth(x) * factor])
]

/** From the side: a piece of the fuselage from x0 to x1. */
const sidePiece = (l: Layout, x0: number, x1: number): Point[] => [
    ...steps(x0, x1).map((x): Point => [x, l.topAt(x)]),
    ...steps(x1, x0).map((x): Point => [x, l.bottomAt(x)])
]

/** From above/below: the strip of a wing between the span fractions s0 and s1 and the chord fractions c0 and c1, on the side (1 right, -1 left). */
const wingStrip = (l: Layout, side: number, s0: number, s1: number, c0: number, c1: number): Point[] => [
    ...steps(0, 10).map(i => s0 + (s1 - s0) * i / 10).map((s): Point => [l.leAt(s) + l.chordAt(s) * c0, side * l.yAt(s)]),
    ...steps(0, 10).map(i => s1 - (s1 - s0) * i / 10).map((s): Point => [l.leAt(s) + l.chordAt(s) * c1, side * l.yAt(s)])
]

/** From above/below: a tail surface (root chord, tip chord, half span) between the chord fractions c0 and c1. */
const tailStrip = (x: number, root: number, tip: number, half: number, side: number, c0: number, c1: number): Point[] => {
    const le = (s: number) => x + s * (root - tip) * 0.5
    const chord = (s: number) => root + s * (tip - root)
    const y = (s: number) => side * (0.6 + s * (half - 0.6))
    return [[le(0) + chord(0) * c0, y(0)], [le(1) + chord(1) * c0, y(1)], [le(1) + chord(1) * c1, y(1)], [le(0) + chord(0) * c1, y(0)]]
}

const sideZone = (base: string, side: number) => `${base}_${side > 0 ? 'RIGHT' : 'LEFT'}` as DefectZone

/** From above (top) or below. */
const planView = (schema: AircraftSchema, l: Layout, fromAbove: boolean): ModelShape[] => {
    const shapes: ModelShape[] = []
    const wings: ModelShape[] = []
    for (const side of [-1, 1]) {
        wings.push({ zone: sideZone('WING', side), kind: 'structure', mode: 'span', chord: true, polygons: [wingStrip(l, side, 0, 1, 0, 1)] })
        const aileronStart = schema.flaps ? 0.58 : 0.55
        wings.push({ zone: sideZone('AILERON', side), kind: 'control', mode: 'span', polygons: [wingStrip(l, side, aileronStart, 0.97, 0.76, 1)] })
        if (schema.flaps) {
            wings.push({ zone: sideZone('FLAP', side), kind: 'control', mode: 'span', polygons: [wingStrip(l, side, 0.04, 0.57, 0.76, 1)] })
        }
        if (schema.airbrakes) {
            const chord: Point = schema.wingSpan === 'LONG' ? [0.45, 0.55] : [0.4, 0.5]
            wings.push({ zone: sideZone('AIRBRAKE', side), kind: 'control', mode: 'span', polygons: [wingStrip(l, side, 0.22, 0.45, chord[0], chord[1])] })
        }
        if (schema.winglets) {
            const le = l.leAt(1)
            const chord = l.chordAt(1)
            const y = side * l.span.half
            wings.push({ zone: sideZone('WINGLET', side), kind: 'structure', mode: 'span',
                polygons: [[[le + chord * 0.15, y], [le + chord * 0.95, y], [le + chord * 1.05, y + side * 3], [le + chord * 0.55, y + side * 3]]] })
        }
    }
    // struts are below a high wing and above a low one
    const struts: ModelShape[] = []
    if (schema.wingStruts && (fromAbove === (schema.wingPosition === 'LOW'))) {
        for (const side of [-1, 1]) {
            const x0 = l.wingLE + l.span.root * 0.35
            const x1 = l.leAt(0.45) + l.chordAt(0.45) * 0.3
            const y0 = side * l.halfWidth(x0)
            const y1 = side * l.yAt(0.45)
            struts.push({ zone: sideZone('STRUT', side), kind: 'structure', mode: 'span', polygons: [quad([x0 - 0.7, y0], [x1 - 0.7, y1], [x1 + 0.7, y1], [x0 + 0.7, y0])] })
        }
    }

    const fuselage: ModelShape[] = []
    if (l.nose) {
        fuselage.push({ zone: 'COWLING', kind: 'engine', mode: 'length', polygons: [fuselagePiece(l, 0, l.noseEnd)] })
    }
    fuselage.push({ zone: 'NOSE', kind: 'structure', mode: 'length', polygons: [fuselagePiece(l, l.nose ? l.noseEnd : 0, l.canopy[0])] })
    fuselage.push({ zone: 'COCKPIT', kind: 'structure', mode: 'length', polygons: [fuselagePiece(l, l.canopy[0], l.cockpitEnd)] })
    fuselage.push({ zone: 'FUSELAGE', kind: 'structure', mode: 'length', polygons: [fuselagePiece(l, l.cockpitEnd, l.fuselageEnd)] })
    fuselage.push({ zone: 'TAIL_BOOM', kind: 'structure', mode: 'length', polygons: [fuselagePiece(l, l.fuselageEnd, 100)] })
    if (fromAbove) {
        const [c0, c1] = l.canopy
        fuselage.push({ zone: 'CANOPY', kind: 'canopy', mode: 'length', polygons: [[
            ...steps(0, 16).map(i => i / 16).map((t): Point => [c0 + (c1 - c0) * t, l.halfWidth(c0 + (c1 - c0) * t) * 0.78 * Math.sqrt(Math.sin(Math.PI * t))]),
            ...steps(0, 16).map(i => 1 - i / 16).map((t): Point => [c0 + (c1 - c0) * t, -l.halfWidth(c0 + (c1 - c0) * t) * 0.78 * Math.sqrt(Math.sin(Math.PI * t))])
        ]] })
        if (schema.engine === 'RETRACTABLE') {
            fuselage.push({ zone: 'ENGINE_BAY', kind: 'engine', mode: 'length', polygons: [fuselagePiece(l, l.cockpitEnd + 1, l.cockpitEnd + 11, 0.7)] })
        }
    }
    if (schema.engine === 'NOSE' || schema.engine === 'FES') {
        const blade = schema.engine === 'NOSE' ? (schema.wingSpan === 'SHORT' ? 12 : 10.5) : 6
        const spinner = schema.engine === 'NOSE' ? 2.2 : 1.2
        fuselage.push({ zone: 'PROPELLER', kind: 'engine', mode: 'none', polygons: [
            quad([-1.6, -blade], [-1.6, blade], [-0.4, blade], [-0.4, -blade]),
            [...steps(0, 10).map(i => i / 10).map((t): Point => [-spinner * 1.6 * Math.cos(t * Math.PI / 2), spinner * Math.sin(t * Math.PI / 2)]),
                ...steps(0, 10).map(i => 1 - i / 10).map((t): Point => [-spinner * 1.6 * Math.cos(t * Math.PI / 2), -spinner * Math.sin(t * Math.PI / 2)])]
        ] })
    }

    const tail: ModelShape[] = []
    const fin: ModelShape[] = []
    if (schema.tail === 'V') {
        const half = l.stabHalf * 0.78
        for (const side of [-1, 1]) {
            tail.push({ zone: sideZone('VTAIL', side), kind: 'structure', mode: 'span', chord: true, polygons: [tailStrip(85, 9, 5, half, side, 0, 0.6)] })
            tail.push({ zone: sideZone('RUDDERVATOR', side), kind: 'control', mode: 'span', polygons: [tailStrip(85, 9, 5, half, side, 0.6, 1)] })
        }
    } else {
        for (const side of [-1, 1]) {
            tail.push({ zone: sideZone('STABILIZER', side), kind: 'structure', mode: 'span', chord: true, polygons: [tailStrip(l.tailX, 8, 5, l.stabHalf, side, 0, 0.55)] })
            tail.push({ zone: sideZone('ELEVATOR', side), kind: 'control', mode: 'span', polygons: [tailStrip(l.tailX, 8, 5, l.stabHalf, side, 0.55, 1)] })
        }
        if (fromAbove) {
            fin.push({ zone: 'FIN', kind: 'structure', mode: 'length', polygons: [quad([83, -0.7], [95, -0.7], [95, 0.7], [83, 0.7])] })
            fin.push({ zone: 'RUDDER', kind: 'control', mode: 'length', polygons: [quad([95, -0.55], [100.5, -0.55], [100.5, 0.55], [95, 0.55])] })
        }
    }

    const gear: ModelShape[] = []
    if (!fromAbove) {
        const mainX = l.wingLE + l.span.root * 0.25
        if (schema.landingGear === 'CENTRAL' || schema.landingGear === 'CENTRAL_NOSE') {
            gear.push({ zone: 'MAIN_WHEEL', kind: 'gear', mode: 'none', polygons: [ellipse(mainX, 0, 2.5, 1.6)] })
        }
        if (schema.landingGear === 'CENTRAL_NOSE') {
            gear.push({ zone: 'NOSE_WHEEL', kind: 'gear', mode: 'none', polygons: [ellipse(l.canopy[0] + 1, 0, 1.5, 1.1)] })
        }
        if (schema.landingGear === 'TRICYCLE') {
            gear.push({ zone: 'NOSE_WHEEL', kind: 'gear', mode: 'none', polygons: [ellipse(5, 0, 2, 1.4)] })
        }
        if (schema.landingGear !== 'TRICYCLE') {
            gear.push({ zone: 'TAIL_WHEEL', kind: 'gear', mode: 'none', polygons: [ellipse(97, 0, 1.3, 0.9)] })
        }
        if (schema.landingGear === 'TRICYCLE' || schema.landingGear === 'TAILDRAGGER') {
            const x = schema.landingGear === 'TRICYCLE' ? l.wingLE + l.span.root * 0.55 : l.wingLE - 2
            const track = schema.wingSpan === 'SHORT' ? 9 : 7.5
            for (const side of [-1, 1]) {
                const inner = side * l.halfWidth(x)
                gear.push({ zone: sideZone('MAIN_GEAR', side), kind: 'gear', mode: 'none', polygons: [
                    quad([x - 0.6, inner], [x - 0.6, side * track], [x + 0.6, side * track], [x + 0.6, inner]),
                    quad([x - 2.6, side * (track - 1)], [x + 2.6, side * (track - 1)], [x + 2.6, side * (track + 1)], [x - 2.6, side * (track + 1)])
                ] })
            }
        }
    }

    // what is closer to the viewer comes later; a mid wing goes through the fuselage, which hides its root
    const wingAbove = fromAbove ? schema.wingPosition === 'HIGH' : schema.wingPosition === 'LOW'
    const finFirst = schema.tail === 'T'
    shapes.push(...(finFirst ? fin : []), ...tail, ...(finFirst ? [] : fin))
    if (wingAbove) {
        shapes.push(...fuselage, ...wings, ...struts)
    } else {
        shapes.push(...struts, ...wings, ...fuselage)
    }
    shapes.push(...gear)
    return shapes
}

/** From the side; side 1 = right, -1 = left (only the parts of that side are seen). */
const sideView = (schema: AircraftSchema, l: Layout, side: number): ModelShape[] => {
    const shapes: ModelShape[] = []

    // the far side is hidden: wing, stabilizer and gear of this side come in front of the fuselage
    const fuselage: ModelShape[] = []
    if (l.nose) {
        fuselage.push({ zone: 'COWLING', kind: 'engine', mode: 'length', polygons: [sidePiece(l, 0, l.noseEnd)] })
    }
    fuselage.push({ zone: 'NOSE', kind: 'structure', mode: 'length', polygons: [sidePiece(l, l.nose ? l.noseEnd : 0, l.canopy[0])] })
    fuselage.push({ zone: 'COCKPIT', kind: 'structure', mode: 'length', polygons: [sidePiece(l, l.canopy[0], l.cockpitEnd)] })
    fuselage.push({ zone: 'FUSELAGE', kind: 'structure', mode: 'length', polygons: [sidePiece(l, l.cockpitEnd, l.fuselageEnd)] })
    fuselage.push({ zone: 'TAIL_BOOM', kind: 'structure', mode: 'length', polygons: [sidePiece(l, l.fuselageEnd, 100)] })
    const [c0, c1] = l.canopy
    const canopyHeight = schema.seats === 'TANDEM' ? 3.6 : 3.2
    fuselage.push({ zone: 'CANOPY', kind: 'canopy', mode: 'length', polygons: [l.cabin
        // windows in the side of the cabin
        ? [...steps(c0 + 0.5, c1 - 0.5).map((x): Point => [x, l.topAt(x) + 0.8]), [c1 - 1.5, l.topAt(c1) + 3.6], [c0 + 2, l.topAt(c0) + 3.6]]
        : [
            ...steps(0, 16).map(i => i / 16).map((t): Point => [c0 + (c1 - c0) * t, l.topAt(c0 + (c1 - c0) * t) - canopyHeight * Math.pow(Math.sin(Math.PI * t), 0.6)]),
            ...steps(0, 16).map(i => 1 - i / 16).map((t): Point => [c0 + (c1 - c0) * t, l.topAt(c0 + (c1 - c0) * t) + 0.2])
        ]] })
    if (schema.engine === 'RETRACTABLE') {
        const x0 = l.cockpitEnd + 1
        const x1 = l.cockpitEnd + 11
        fuselage.push({ zone: 'ENGINE_BAY', kind: 'engine', mode: 'length', polygons: [[
            ...steps(x0, x1).map((x): Point => [x, l.topAt(x) - 1.2 * Math.sqrt(Math.sin(Math.PI * (x - x0) / (x1 - x0)))]),
            ...steps(x1, x0).map((x): Point => [x, l.topAt(x) + 0.2])
        ]] })
    }
    if (schema.engine === 'NOSE' || schema.engine === 'FES') {
        const blade = schema.engine === 'NOSE' ? (schema.wingSpan === 'SHORT' ? 12 : 10.5) : 6
        const spinner = schema.engine === 'NOSE' ? 2.2 : 1.2
        const center = schema.engine === 'NOSE' ? 0.1 : 0
        fuselage.push({ zone: 'PROPELLER', kind: 'engine', mode: 'none', polygons: [
            quad([-1.6, center - blade], [-0.4, center - blade], [-0.4, center + blade], [-1.6, center + blade]),
            [...steps(0, 10).map(i => i / 10).map((t): Point => [-spinner * 1.6 * Math.cos(t * Math.PI / 2), center - spinner * Math.sin(t * Math.PI / 2)]),
                ...steps(0, 10).map(i => 1 - i / 10).map((t): Point => [-spinner * 1.6 * Math.cos(t * Math.PI / 2), center + spinner * Math.sin(t * Math.PI / 2)])]
        ] })
    }

    // the tail: fin with rudder, the stabilizer of this side (a T tail on top of the fin) or the V tail surface of this side
    const tail: ModelShape[] = []
    const front: ModelShape[] = []
    if (schema.tail === 'V') {
        const height = l.stabHalf * 0.72
        const a: Point = [85, l.topAt(85)]
        const d: Point = [94, l.topAt(94)]
        const b: Point = [87, l.topAt(87) - height]
        const c: Point = [92, l.topAt(92) - height]
        front.push({ zone: sideZone('VTAIL', side), kind: 'structure', mode: 'height', chord: true, polygons: [quad(a, b, lerp(b, c, 0.6), lerp(a, d, 0.6))] })
        front.push({ zone: sideZone('RUDDERVATOR', side), kind: 'control', mode: 'height', polygons: [quad(lerp(a, d, 0.6), lerp(b, c, 0.6), c, d)] })
    } else {
        const a: Point = [83, l.topAt(83) + 0.2]
        const b: Point = [91, -l.finHeight]
        const c: Point = [97.5, -l.finHeight]
        const d: Point = [100, l.topAt(100) + 0.2]
        tail.push({ zone: 'FIN', kind: 'structure', mode: 'height', chord: true, polygons: [quad(a, b, lerp(b, c, 0.6), lerp(a, d, 0.6))] })
        tail.push({ zone: 'RUDDER', kind: 'control', mode: 'height', chord: true, polygons: [quad(lerp(a, d, 0.6), lerp(b, c, 0.6), c, d)] })
        const z = schema.tail === 'T' ? -l.finHeight - 0.4 : schema.tail === 'CROSS' ? -l.finHeight * 0.5 : l.topAt(l.tailX + 4) - 0.2
        const x0 = l.tailX
        const x1 = l.tailX + 8
        const split = x0 + 8 * 0.55
        front.push({ zone: sideZone('STABILIZER', side), kind: 'structure', mode: 'length', chord: true, polygons: [quad([x0, z - 0.5], [split, z - 0.6], [split, z + 0.6], [x0, z + 0.5])] })
        front.push({ zone: sideZone('ELEVATOR', side), kind: 'control', mode: 'length', polygons: [quad([split, z - 0.6], [x1, z - 0.2], [x1, z + 0.2], [split, z + 0.6])] })
    }

    // the wing of this side, seen edge on as its profile at the root
    const chord = l.span.root
    const thickness = chord * 0.13
    const xMid = l.wingLE + chord / 2
    const zc = schema.wingPosition === 'HIGH' ? l.topAt(xMid) - thickness * 0.4 : schema.wingPosition === 'LOW' ? l.bottomAt(xMid) - thickness * 0.3 : 0.3
    const profile = (t: number) => 2.6 * Math.sqrt(t) * (1 - t)
    const wing: ModelShape = { zone: sideZone('WING', side), kind: 'structure', mode: 'length', chord: true, polygons: [[
        ...steps(0, 20).map(i => i / 20).map((t): Point => [l.wingLE + chord * t, zc - thickness * 0.65 * profile(t)]),
        ...steps(0, 20).map(i => 1 - i / 20).map((t): Point => [l.wingLE + chord * t, zc + thickness * 0.35 * profile(t)])
    ]] }
    // winglets are only drawn from above and below: seen from the side they would stand above the fuselage
    const wingParts: ModelShape[] = [wing]
    if (schema.wingStruts) {
        const x0 = l.wingLE + chord * 0.35
        const x1 = l.wingLE + chord * 0.3
        const z0 = schema.wingPosition === 'LOW' ? l.topAt(x0) : l.bottomAt(x0) - 0.3
        const z1 = zc
        wingParts.push({ zone: sideZone('STRUT', side), kind: 'structure', mode: 'length',
            polygons: [quad([x0 - 0.6, z0], [x1 - 0.6, z1], [x1 + 0.6, z1], [x0 + 0.6, z0])] })
    }

    const gear: ModelShape[] = []
    const mainX = l.wingLE + l.span.root * 0.25
    if (schema.landingGear === 'CENTRAL' || schema.landingGear === 'CENTRAL_NOSE') {
        gear.push({ zone: 'MAIN_WHEEL', kind: 'gear', mode: 'none', polygons: [ellipse(mainX, l.bottomAt(mainX) + 0.6, 2.3, 2.3)] })
    }
    if (schema.landingGear === 'CENTRAL_NOSE') {
        const x = l.canopy[0] + 1
        gear.push({ zone: 'NOSE_WHEEL', kind: 'gear', mode: 'none', polygons: [ellipse(x, l.bottomAt(x) + 0.4, 1.4, 1.4)] })
    }
    if (schema.landingGear === 'TRICYCLE') {
        const bottom = l.bottomAt(5)
        gear.push({ zone: 'NOSE_WHEEL', kind: 'gear', mode: 'none', polygons: [quad([4.4, bottom - 0.5], [5.6, bottom - 0.5], [5.6, bottom + 6], [4.4, bottom + 6]), ellipse(5, bottom + 7, 2.2, 2.2)] })
    }
    if (schema.landingGear === 'CENTRAL' || schema.landingGear === 'CENTRAL_NOSE') {
        gear.push({ zone: 'TAIL_WHEEL', kind: 'gear', mode: 'none', polygons: [ellipse(98, l.bottomAt(98) + 0.5, 0.8, 0.8)] })
    }
    if (schema.landingGear === 'TAILDRAGGER') {
        const bottom = l.bottomAt(97)
        gear.push({ zone: 'TAIL_WHEEL', kind: 'gear', mode: 'none', polygons: [quad([96.6, bottom - 0.3], [97.4, bottom - 0.3], [97.4, bottom + 1.4], [96.6, bottom + 1.4]), ellipse(97, bottom + 2.2, 1.2, 1.2)] })
    }
    if (schema.landingGear === 'TRICYCLE' || schema.landingGear === 'TAILDRAGGER') {
        const x = schema.landingGear === 'TRICYCLE' ? l.wingLE + l.span.root * 0.55 : l.wingLE - 2
        const bottom = l.bottomAt(x)
        gear.push({ zone: sideZone('MAIN_GEAR', side), kind: 'gear', mode: 'none', polygons: [quad([x - 0.7, bottom - 0.5], [x + 0.7, bottom - 0.5], [x + 0.7, bottom + 7], [x - 0.7, bottom + 7]), ellipse(x, bottom + 8, 2.8, 2.8)] })
    }

    shapes.push(...tail, ...fuselage, ...front, ...wingParts, ...gear)
    return shapes
}

// --- frames and pictures

const bounds = (polygons: Point[][]) => {
    const points = polygons.flat()
    const xs = points.map(([x]) => x)
    const ys = points.map(([, y]) => y)
    return { minX: Math.min(...xs), maxX: Math.max(...xs), minY: Math.min(...ys), maxY: Math.max(...ys) }
}

/** The frame of a part in model coordinates (see FrameMode). */
const frameOf = (shape: ModelShape, view: SchemaView): Frame => {
    const { minX, maxX, minY, maxY } = bounds(shape.polygons)
    const width = maxX - minX
    const height = maxY - minY
    const plan = view === 'TOP' || view === 'BOTTOM'
    if (shape.mode === 'span' && plan) {
        // from the root to the tip, whichever side it is on
        const left = minY + maxY < 0
        return left
            ? { origin: [minX, maxY], u: [0, -height], v: [width, 0] }
            : { origin: [minX, minY], u: [0, height], v: [width, 0] }
    }
    if (shape.mode === 'height') {
        return { origin: [minX, maxY], u: [0, -height], v: [width, 0] }
    }
    return { origin: [minX, minY], u: [width, 0], v: [0, height] }
}

/** Model coordinates of a view to the picture. */
const toPicture = (view: SchemaView, [a, b]: Point): Point => {
    switch (view) {
        // + 0 turns -0 into 0
        case 'TOP': return [b, a]
        case 'BOTTOM': return [-b + 0, a]
        case 'LEFT': return [a, b]
        case 'RIGHT': return [-a + 0, b]
    }
}

const fromPicture = (view: SchemaView, [px, py]: Point): Point => {
    switch (view) {
        case 'TOP': return [py, px]
        case 'BOTTOM': return [py, -px + 0]
        case 'LEFT': return [px, py]
        case 'RIGHT': return [-px + 0, py]
    }
}

const round = (value: number) => Math.round(value * 100) / 100

const path = (view: SchemaView, polygons: Point[][]) => polygons
    .map(polygon => polygon.map(point => toPicture(view, point)).map(([x, y], i) => `${i ? 'L' : 'M'}${round(x)} ${round(y)}`).join(' ') + ' Z')
    .join(' ')

const clamp = (value: number) => Math.min(1, Math.max(0, value))

const pointInFrame = (frame: Frame, u: number, v: number): Point =>
    [frame.origin[0] + u * frame.u[0] + v * frame.v[0], frame.origin[1] + u * frame.u[1] + v * frame.v[1]]

/** u and v of a model point in a frame whose axes are parallel to the axes of the model (as frameOf makes them). */
const coordinatesInFrame = (frame: Frame, [x, y]: Point) => {
    const along = (axis: Point) => {
        const length = axis[0] * axis[0] + axis[1] * axis[1]
        return length ? ((x - frame.origin[0]) * axis[0] + (y - frame.origin[1]) * axis[1]) / length : 0.5
    }
    return { u: clamp(along(frame.u)), v: clamp(along(frame.v)) }
}

const PADDING = 3

/** The four views of the schema with every part. */
export const schemaDrawing = (schema: AircraftSchema): SchemaDrawing => {
    const l = layout(schema)
    const models: Record<SchemaView, ModelShape[]> = {
        TOP: planView(schema, l, true),
        BOTTOM: planView(schema, l, false),
        LEFT: sideView(schema, l, -1),
        RIGHT: sideView(schema, l, 1)
    }
    return Object.fromEntries(SCHEMA_VIEWS.map((view) => {
        const shapes = models[view].map((shape): SchemaShape => ({
            zone: shape.zone, kind: shape.kind, mode: shape.mode, chord: !!shape.chord, d: path(view, shape.polygons), frame: frameOf(shape, view)
        }))
        const picture = bounds(models[view].map(shape => shape.polygons.map(polygon => polygon.map(point => toPicture(view, point)))).flat())
        const viewBox = [picture.minX - PADDING, picture.minY - PADDING, picture.maxX - picture.minX + 2 * PADDING, picture.maxY - picture.minY + 2 * PADDING]
            .map(round).join(' ')
        return [view, { view, viewBox, shapes }]
    })) as SchemaDrawing
}

/** The location of a point of the picture (as the click gave it) on a part of a view. */
export const locationAt = (drawing: SchemaDrawing, view: SchemaView, zone: DefectZone, picture: [number, number]): DefectLocation | null => {
    const shape = drawing[view].shapes.find(candidate => candidate.zone === zone)
    if (!shape) {
        return null
    }
    const { u, v } = coordinatesInFrame(shape.frame, fromPicture(view, picture))
    return { view, zone, u: Math.round(u * 1000) / 1000, v: Math.round(v * 1000) / 1000 }
}

/** The middle of a part (choosing it with the keyboard). */
export const zoneCenter = (view: SchemaView, zone: DefectZone): DefectLocation => ({ view, zone, u: 0.5, v: 0.5 })

/**
 * Where a location is shown in its view; when its part is no longer drawn on the part it belongs to (approximate: a winglet at
 * the tip of its wing), null when nothing fits (the location is then only named).
 */
export const placeLocation = (drawing: SchemaDrawing, location: DefectLocation): PlacedLocation | null => {
    const shapes = drawing[location.view]?.shapes ?? []
    let zone: DefectZone | undefined = location.zone
    let { u, v } = location
    const seen = new Set<DefectZone>()
    while (zone && !seen.has(zone)) {
        seen.add(zone)
        const shape = shapes.find(candidate => candidate.zone === zone)
        if (shape) {
            const [x, y] = toPicture(location.view, pointInFrame(shape.frame, u, v))
            return { x, y, zone, approximate: zone !== location.zone }
        }
        if (zone.startsWith('WINGLET')) {
            u = 1
        }
        zone = ZONE_FALLBACK[zone]
    }
    return null
}

/** Words of the position within the part (keys below maintenance.schema.position), e.g. outer third and leading edge. */
export const positionWords = (drawing: SchemaDrawing | null, location: DefectLocation): string[] => {
    const shape = drawing?.[location.view]?.shapes.find(candidate => candidate.zone === location.zone)
    if (!shape || shape.mode === 'none') {
        return []
    }
    const third = (value: number, names: [string, string, string]) => names[value < 1 / 3 ? 0 : value < 2 / 3 ? 1 : 2]
    const edge = () => (shape.chord ? location.v < 0.2 ? ['leadingEdge'] : location.v > 0.8 ? ['trailingEdge'] : [] : [])
    const plan = location.view === 'TOP' || location.view === 'BOTTOM'
    switch (shape.mode) {
        case 'span':
            return [third(location.u, ['root', 'middleSpan', 'tip']), ...edge()]
        case 'height':
            return [third(location.u, ['low', 'middleHeight', 'high']), ...edge()]
        case 'length': {
            const across = plan
                ? location.v < 0.3 ? ['left'] : location.v > 0.7 ? ['right'] : []
                : location.v < 0.3 ? ['upper'] : location.v > 0.7 ? ['lower'] : []
            return [third(location.u, ['front', 'middleLength', 'rear']), ...across]
        }
    }
}

/** The location as text: part, view and the position within the part. */
export const useAircraftSchema = () => {
    const { t } = useI18n()

    const zoneLabel = (zone: DefectZone) => t(`maintenance.schema.zones.${zone}`)
    const viewLabel = (view: SchemaView) => t(`maintenance.schema.views.${view}`)

    const locationLabel = (location: DefectLocation, drawing: SchemaDrawing | null = null) =>
        [zoneLabel(location.zone), viewLabel(location.view), ...positionWords(drawing, location).map(word => t(`maintenance.schema.position.${word}`))].join(' · ')

    /** The content of LOCATION_* entries of the activity log: zone and view as the server keeps them, e.g. WING_LEFT/BOTTOM. */
    const eventLocationLabel = (content: string | null) => {
        const [zone, view] = (content ?? '').split('/')
        return zone && view ? `${zoneLabel(zone as DefectZone)} · ${viewLabel(view as SchemaView)}` : (content ?? '')
    }

    return { zoneLabel, viewLabel, locationLabel, eventLocationLabel }
}
