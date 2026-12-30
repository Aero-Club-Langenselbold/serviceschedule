import { crc32, deflateSync } from 'node:zlib'

/** Invented thermals: strongest in the afternoon and over the hills in the middle, blue in the east, clouds and showers in the west. */
const HOUR = 3_600_000
const CLIMB = ['#fbd9bd', '#f7b384', '#f08a4b', '#d96420', '#ab4510', '#74290a']
const HEIGHTS = ['#e4dcfb', '#c3b4f4', '#9f89ec', '#7c5fe0', '#5b3dc4', '#3c2491']
const steps = (from: number[], colors: string[]) => colors.map((color, index) => ({ from: from[index]!, code: null as string | null, color }))
const code = (name: string, color: string) => ({ from: null as number | null, code: name, color })
const heights = steps([-500, 1000, 1500, 2000, 2500, 3000], HEIGHTS)
const LAYERS = [
  { layer: 'CLIMB', legend: steps([0.05, 0.5, 1, 1.5, 2, 3], CLIMB) },
  { layer: 'CEILING', legend: heights },
  { layer: 'CLOUD_BASE', legend: [...heights, code('BLUE', '#f2a600')] },
  { layer: 'COVER', legend: [code('NO_CLIMB', '#8a94a6'), ...steps([0.05, 0.5, 1, 1.5, 2, 3], CLIMB)], densities: [[12.5, 0.6], [37.5, 0.75], [62.5, 0.9], [87.5, 1]].map(([from, opacity]) => ({ from, opacity })) },
  { layer: 'HINTS', legend: [code('SPREADING', '#00b894'), code('SHOWERS', '#257de0'), code('THUNDERSTORMS', '#f47230')] },
]

const valuesAt = (at: string, lon: number, lat: number) => {
  const sun = Math.max(0, Math.sin((new Date(at).getUTCHours() - 6) / 13 * Math.PI))
  const hills = Math.sin(lon * 2.1 + 1) * Math.cos(lat * 2.9) + 0.4 * Math.sin(lon * 7 + lat * 5)
  // a front without thermals
  const front = lon > 8.7 + 0.2 * hills && lon < 9.2 + 0.2 * hills
  const climb = front ? 0 : Math.max(0, sun * (1.9 + 0.8 * hills) - 0.3)
  const top = Math.round(700 + sun * (1200 + 350 * hills))
  const cloudSource = front ? 'OTHER' : !climb ? 'NONE' : lon > 10.2 + 0.4 * hills ? 'BLUE' : 'MODEL'
  const cloudBase = cloudSource === 'MODEL' ? top - 60 : front ? 900 : null
  const hint = cloudSource !== 'MODEL' ? 'NONE' : lon < 7.6 + 0.3 * hills ? 'SHOWERS' : lon < 8.6 + 0.4 * hills ? 'SPREADING' : 'NONE'
  const cover = Math.max(0, Math.min(100, Math.round(95 - (lon - 6) * 20 + 15 * hills)))
  return { climb: Math.round(climb * 100) / 100, top, ceiling: climb ? cloudBase ?? top : null, cloudBase, cloudSource, condensation: cloudSource === 'BLUE' ? top + 400 : top - 20, hint, cover, lowCover: cover }
}

/** From `now` on, every hour of daylight up to the last day; the ones after 78 hours lie between those of the model. */
const stepsFrom = (now: number) => Array.from({ length: 84 }, (_, index) => index).flatMap((index) => {
  const at = new Date(now + index * HOUR)
  const fine = index <= 45
  const hour = at.getUTCHours()
  const day = Math.round((new Date(at).setHours(0, 0, 0, 0) - new Date(now).setHours(0, 0, 0, 0)) / 24 / HOUR)
  return hour < 5 || hour > 19 || day > 3 ? [] : [{ at: at.toISOString().replace('.000Z', 'Z'), model: fine ? 'ICON_D2' : 'ICON_EU', run: new Date(now - (fine ? 3 : 6) * HOUR).toISOString().replace('.000Z', 'Z'), interpolated: !fine && index + 6 > 78 && index % 3 > 0, uncertain: day > 1 }]
})
const runsOf = (list: { model: string, run: string }[]) => [...new Map(list.map(({ model, run }) => [model, { model, run, outdated: false, loadedAt: new Date(Date.parse(run) + 100 * 60_000).toISOString().replace('.000Z', 'Z') }])).values()]

export const thermalTimeline = (now: number, on: boolean) => {
  const list = on ? stepsFrom(now) : []
  return { problem: on ? null : 'OFF', runs: runsOf(list), steps: list, layers: LAYERS.map(layer => ({ densities: [], ...layer })), ownSink: 1, maxZoom: 7 }
}

export const thermalPoint = (now: number, on: boolean, lon: number, lat: number) => {
  const hours = (on ? stepsFrom(now) : []).map(step => ({ step, ...valuesAt(step.at, lon, lat), heat: 180, cape: 60, rain: 0, temperature: 22, dewPoint: 9 }))
  return { problem: on ? null : 'OFF', lon, lat, terrain: 240, runs: runsOf(hours.map(({ step }) => step)), hours }
}

const chunk = (type: string, data: Buffer) => {
  const content = Buffer.concat([Buffer.from(type), data])
  const frame = Buffer.alloc(8)
  frame.writeUInt32BE(data.length, 0)
  frame.writeUInt32BE(crc32(content), 4)
  return Buffer.concat([frame.subarray(0, 4), content, frame.subarray(4)])
}

/** A tile as the server draws it: PNG with a palette, transparent where there is nothing. */
export const thermalTile = (query: URLSearchParams) => {
  const SIZE = 512
  const legend = LAYERS.find(({ layer }) => layer === query.get('layer'))!.legend
  const [z, x, y] = ['z', 'x', 'y'].map(name => Number(query.get(name))) as [number, number, number]
  const pixels = Buffer.alloc((SIZE + 1) * SIZE)
  for (let row = 0; row < SIZE; row++) {
    const lat = Math.atan(Math.sinh(Math.PI * (1 - 2 * (y + row / SIZE) / 2 ** z))) * 180 / Math.PI
    for (let column = 0; column < SIZE; column++) {
      const at = valuesAt(query.get('at')!, (x + column / SIZE) / 2 ** z * 360 - 180, lat)
      const value = { CLIMB: at.climb, CEILING: at.ceiling, CLOUD_BASE: at.cloudBase, COVER: null, HINTS: null }[query.get('layer')!] ?? null
      const byClimb = query.get('layer') === 'COVER' && at.cover >= 12.5 ? legend.filter(step => step.from === null || at.climb >= step.from).length : 0
      const byCode = legend.findIndex(step => step.code !== null && (step.code === at.hint || (step.code === 'BLUE' && at.cloudSource === 'BLUE')))
      pixels[row * (SIZE + 1) + column + 1] = byClimb ? byClimb : value === null ? byCode + 1 : legend.filter(step => step.from !== null && value >= step.from).length
    }
  }
  const header = Buffer.from([0, 0, 0, 0, 0, 0, 0, 0, 8, 3, 0, 0, 0])
  header.writeUInt32BE(SIZE, 0)
  header.writeUInt32BE(SIZE, 4)
  const palette = Buffer.from(['000000', ...legend.map(({ color }) => color.slice(1))].join(''), 'hex')
  return Buffer.concat([Buffer.from([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A]), chunk('IHDR', header), chunk('PLTE', palette), chunk('tRNS', Buffer.from([0])), chunk('IDAT', deflateSync(pixels)), chunk('IEND', Buffer.alloc(0))])
}
