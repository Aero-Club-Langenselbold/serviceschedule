import type { RoutePoint } from '~/types/flight-preparation'

/** Reads and writes the files other programs for gliders use: CUP (SeeYou) and GPX. They never leave the device. */

export type CupFile = {
  waypoints: RoutePoint[]
  /** the places of a task from the take-off to the landing */
  tasks: { name: string, points: RoutePoint[] }[]
  /** lines that hold no place */
  skipped: number
}

const NAME_LENGTH = 100

/** Values in quotes may hold commas, line breaks and doubled quotes. */
const readCsv = (text: string): string[][] => {
  const rows: string[][] = [[]]
  let value = ''
  let quoted = false
  for (let i = 0; i < text.length; i++) {
    const char = text[i]!
    if (quoted) {
      if (char !== '"') value += char
      else if (text[i + 1] === '"') {
        value += '"'
        i++
      } else quoted = false
    } else if (char === '"') quoted = true
    else if (char === ',') {
      rows.at(-1)!.push(value)
      value = ''
    } else if (char === '\n') {
      rows.at(-1)!.push(value)
      value = ''
      rows.push([])
    } else if (char !== '\r') value += char
  }
  rows.at(-1)!.push(value)
  return rows.map(row => row.map(item => item.trim())).filter(row => row.some(item => item))
}

/** "5107.830N", "01113.400E": degrees and minutes. */
const readAngle = (text: string | undefined, digits: 2 | 3, positive: string, negative: string) => {
  const match = text?.toUpperCase().match(new RegExp(`^(\\d{${digits}})(\\d{2}(?:\\.\\d+)?)([${positive}${negative}])$`))
  if (!match) return null
  const [degrees, minutes] = [Number(match[1]), Number(match[2])]
  const angle = degrees + minutes / 60
  return minutes >= 60 || angle > (digits === 2 ? 90 : 180) ? null : match[3] === positive ? angle : -angle
}

const readElevation = (text: string | undefined) => {
  const match = text?.toLowerCase().match(/^(-?\d+(?:\.\d+)?)\s*(m|ft)?$/)
  return match ? Math.round(Number(match[1]) * (match[2] === 'ft' ? UNIT_FACTORS.metresPerFoot : 1)) : null
}

/** Older programs write Windows-1252, newer ones UTF-8. */
export function decodeText(bytes: ArrayBuffer) {
  try {
    return new TextDecoder('utf-8', { fatal: true }).decode(bytes)
  } catch {
    return new TextDecoder('windows-1252').decode(bytes)
  }
}

/** Null: no CUP file. The order of the columns is the one of the first line. */
export function readCup(text: string): CupFile | null {
  const [head = '', tasksText = ''] = text.replace(/^\uFEFF/, '').split(/^-+\s*Related Tasks\s*-+.*$/mi)
  const [header, ...rows] = readCsv(head)
  const column = (name: string) => header?.findIndex(title => title.toLowerCase() === name) ?? -1
  const [name, lat, lon, elevation] = [column('name'), column('lat'), column('lon'), column('elev')]
  if (name < 0 || lat < 0 || lon < 0) return null

  const waypoints: RoutePoint[] = []
  let skipped = 0
  for (const row of rows) {
    const point = { name: (row[name] ?? '').slice(0, NAME_LENGTH), lat: readAngle(row[lat], 2, 'N', 'S'), lon: readAngle(row[lon], 3, 'E', 'W'), elevation: readElevation(row[elevation]) }
    if (point.name && hasPosition(point)) waypoints.push(point)
    else skipped++
  }

  const byName = new Map(waypoints.map(point => [point.name.toLowerCase(), point]))
  const tasks: CupFile['tasks'] = []
  for (const [title = '', ...names] of readCsv(tasksText)) {
    // the lines after a task describe it
    if (/^(options|obszone\s*=|omitted|multiplestarts|version\s*=)/i.test(title)) continue
    // take-off and landing may be left open ("???" or nothing)
    const known = names.filter(item => item && item !== '???')
    const points = known.map(item => byName.get(item.slice(0, NAME_LENGTH).toLowerCase()))
    if (points.some(point => !point)) skipped++
    else if (points.length > 1) tasks.push({ name: title.slice(0, NAME_LENGTH), points: points.map(point => ({ ...point! })) })
  }
  return { waypoints, tasks, skipped }
}

const cupAngle = (angle: number, digits: 2 | 3, positive: string, negative: string) => {
  // in thousandths of a minute, so 59.9996 never becomes 60.000
  const thousandths = Math.round(Math.abs(angle) * 60_000)
  const minutes = thousandths % 60_000
  return `${String(Math.floor(thousandths / 60_000)).padStart(digits, '0')}${(minutes / 1000).toFixed(3).padStart(6, '0')}${angle < 0 ? negative : positive}`
}

const quote = (text: string) => `"${text.replaceAll('"', '""').replace(/[\r\n]+/g, ' ')}"`

type Place = RoutePoint & { lon: number, lat: number }

/** Every place once, then the route as a task from the first to the last one. Places need names of their own there. */
export function writeCup(name: string, points: Place[]) {
  const names = new Map<string, string>()
  const lines: string[] = []
  const inOrder = points.map((point, index) => {
    const key = `${point.name}|${point.lon}|${point.lat}`
    const known = names.get(key)
    if (known) return known
    const wanted = point.name.trim() || `WP${index + 1}`
    const taken = new Set([...names.values()].map(other => other.toLowerCase()))
    let own = wanted
    for (let number = 2; taken.has(own.toLowerCase()); number++) own = `${wanted} ${number}`
    names.set(key, own)
    lines.push([quote(own), '', '', cupAngle(point.lat, 2, 'N', 'S'), cupAngle(point.lon, 3, 'E', 'W'), `${(point.elevation ?? 0).toFixed(1)}m`, '1', '', '', '', ''].join(','))
    return own
  })
  // SeeYou takes the first and the last place as take-off and landing
  const task = [name, ...inOrder].map(quote).join(',')
  return ['name,code,country,lat,lon,elev,style,rwdir,rwlen,freq,desc', ...lines, '-----Related Tasks-----', task, ''].join('\r\n')
}

const xml = (text: string) => text.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;').replaceAll('"', '&quot;').replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F]/g, '')

export function writeGpx(name: string, points: Place[]) {
  const places = points.map(point => [
    `    <rtept lat="${point.lat.toFixed(6)}" lon="${point.lon.toFixed(6)}">`,
    ...(point.elevation === null ? [] : [`      <ele>${point.elevation}</ele>`]),
    `      <name>${xml(point.name)}</name>`,
    '    </rtept>'
  ].join('\n'))
  return ['<?xml version="1.0" encoding="UTF-8"?>', '<gpx version="1.1" creator="flight-preparation" xmlns="http://www.topografix.com/GPX/1/1">', '  <rte>', `    <name>${xml(name)}</name>`, ...places, '  </rte>', '</gpx>', ''].join('\n')
}
