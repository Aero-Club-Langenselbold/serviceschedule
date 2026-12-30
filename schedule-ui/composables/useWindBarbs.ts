/** The signs for the wind on weather maps: 50 kt a flag, 10 kt a long and 5 kt a short stroke, a circle for calm. No Vue in here. */

/** Rounded to 5 kt, as the signs do. */
export function barbParts(knots: number) {
  const rounded = Math.round(knots / 5) * 5
  return { flags: Math.floor(rounded / 50), long: Math.floor((rounded % 50) / 10), short: rounded % 10 === 5 ? 1 : 0 }
}

/** Signs beyond this look the same, there is no gliding in such winds. */
export const MOST_KNOTS = 100
const SIZE = 60
const STAFF = 25
const STEP = 4

export type BarbShape = { calm: boolean, lines: [number, number, number, number][], flags: [number, number][][] }

/**
 * The sign for a wind from the north in a square of 60 with the place in its middle: the staff points to where the wind
 * comes from, the strokes stand on its right side (northern hemisphere). The map turns it.
 */
export function barbShape(knots: number): BarbShape {
  const middle = SIZE / 2
  const { flags, long, short } = barbParts(Math.min(knots, MOST_KNOTS))
  if (!flags && !long && !short) return { calm: true, lines: [], flags: [] }
  const top = middle - STAFF
  const shape: BarbShape = { calm: false, lines: [[middle, middle, middle, top]], flags: [] }
  let y = top
  for (let flag = 0; flag < flags; flag++) {
    shape.flags.push([[middle, y], [middle + 10, y + 1], [middle, y + 6]])
    y += 7
  }
  // one short stroke alone does not stand at the end, it could be taken for a long one
  if (!flags && !long) y += STEP
  for (let stroke = 0; stroke < long + short; stroke++) {
    const length = stroke < long ? 1 : 0.5
    shape.lines.push([middle, y, middle + 10 * length, y - 4 * length])
    y += STEP
  }
  return shape
}

export const barbName = (knots: number) => `barb-${Math.min(MOST_KNOTS, Math.round(knots / 5) * 5)}`

/** Drawn in twice the size for sharp displays; null without canvas. */
export function drawBarb(knots: number, color: string, edge: string) {
  const canvas = document.createElement('canvas')
  canvas.width = canvas.height = SIZE * 2
  const context = canvas.getContext('2d')
  if (!context) return null
  context.scale(2, 2)
  context.lineCap = context.lineJoin = 'round'
  const { calm, lines, flags } = barbShape(knots)
  // first the light edge, so the sign can be read on every background
  for (const [style, width] of [[edge, 5], [color, 2]] as const) {
    context.strokeStyle = context.fillStyle = style
    context.lineWidth = width
    context.beginPath()
    if (calm) context.arc(SIZE / 2, SIZE / 2, 5, 0, 2 * Math.PI)
    for (const [fromX, fromY, toX, toY] of lines) {
      context.moveTo(fromX, fromY)
      context.lineTo(toX, toY)
    }
    context.stroke()
    for (const corners of flags) {
      context.beginPath()
      corners.forEach(([x, y]) => context.lineTo(x, y))
      context.closePath()
      context.stroke()
      context.fill()
    }
    if (!calm) {
      context.beginPath()
      context.arc(SIZE / 2, SIZE / 2, style === edge ? 3.5 : 2.5, 0, 2 * Math.PI)
      context.fill()
    }
  }
  return context.getImageData(0, 0, canvas.width, canvas.height)
}
