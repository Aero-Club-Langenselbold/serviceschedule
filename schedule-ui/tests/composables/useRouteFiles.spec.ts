import { describe, expect, it } from 'vitest'
import { decodeText, readCup, writeCup, writeGpx } from '~/composables/useRouteFiles'

const CUP = `name,code,country,lat,lon,elev,style,rwdir,rwlen,freq,desc
"Cross Hands",CSS,UK,5147.809N,00405.003W,525.0ft,1,,,,"Turn Point, A48/A476, Between Cross Hands and Gorslas"
"Süd ""West""","SW",AU,3338.922S,15032.500E,100m,1,,,,"two
lines"
"No place",,,,,,1,,,,
-----Related Tasks-----
"First","Cross Hands","Cross Hands","Süd ""West""","???"
Options,NoStart=12:34:56,TaskTime=01:45:12
ObsZone=0,Style=2,R1=400m,A1=180
"Unknown","Cross Hands","Nowhere"
,,"Süd ""West""","Cross Hands",
`

describe('CUP files', () => {
  it('reads places and tasks', () => {
    const { waypoints, tasks, skipped } = readCup(CUP)!
    expect(waypoints.map(point => point.name)).toEqual(['Cross Hands', 'Süd "West"'])
    expect(waypoints[0]).toMatchObject({ lat: expect.closeTo(51.796817, 6), lon: expect.closeTo(-4.083383, 6), elevation: 160 })
    expect(waypoints[1]).toMatchObject({ lat: expect.closeTo(-33.6487, 5), lon: expect.closeTo(150.541667, 6), elevation: 100 })
    expect(tasks.map(task => [task.name, task.points.map(point => point.name)])).toEqual([
      ['First', ['Cross Hands', 'Cross Hands', 'Süd "West"']], ['', ['Süd "West"', 'Cross Hands']]
    ])
    // the line without a place and the task with an unknown one
    expect(skipped).toBe(2)
  })

  it('takes the columns from the first line and refuses other files', () => {
    expect(readCup('Title,Lat,Lon\nx,5000.000N,00900.000E')).toBeNull()
    expect(readCup('<gpx></gpx>')).toBeNull()
    expect(readCup('')).toBeNull()
    expect(readCup('\uFEFFlat,lon,name\r\n5030.000N,00900.000E,A\r\n')!.waypoints).toEqual([{ name: 'A', lat: 50.5, lon: 9, elevation: null }])
    // 61 minutes and 95 degrees are no angles
    expect(readCup('name,lat,lon\nA,5061.000N,00900.000E\nB,9500.000N,00900.000E')).toEqual({ waypoints: [], tasks: [], skipped: 2 })
  })

  it('reads both encodings', () => {
    expect(decodeText(new TextEncoder().encode('Süd').buffer as ArrayBuffer)).toBe('Süd')
    expect(decodeText(new Uint8Array([0x53, 0xFC, 0x64]).buffer)).toBe('Süd')
  })

  it('reads what it writes, with every place once and a closed route', () => {
    const points = [
      { name: 'Home "A", west', lon: -8.123456, lat: 50.999999, elevation: 120 },
      { name: 'Turn', lon: 11.5, lat: -0.25, elevation: null },
      { name: 'Turn', lon: 12, lat: 0, elevation: 0 }
    ]
    const text = writeCup('My route', [...points, points[0]!])
    expect(text).toContain('5100.000N')
    expect(text.split('\r\n')).toHaveLength(7)
    const { waypoints, tasks, skipped } = readCup(text)!
    expect(skipped).toBe(0)
    expect(waypoints.map(point => point.name)).toEqual(['Home "A", west', 'Turn', 'Turn 2'])
    expect(tasks[0]!.name).toBe('My route')
    expect(tasks[0]!.points.map(point => point.name)).toEqual(['Home "A", west', 'Turn', 'Turn 2', 'Home "A", west'])
    // a thousandth of a minute are two metres
    expect(tasks[0]!.points[0]!.lon).toBeCloseTo(-8.123456, 4)
  })
})

describe('GPX files', () => {
  it('writes a route', () => {
    const text = writeGpx('A & B', [{ name: '<Home>', lon: 9.1234567, lat: 50, elevation: 120 }, { name: 'Turn', lon: 10, lat: 51, elevation: null }])
    const file = new DOMParser().parseFromString(text, 'application/xml')
    expect(file.querySelector('parsererror')).toBeNull()
    expect(file.querySelector('rte > name')!.textContent).toBe('A & B')
    const [home, turn] = [...file.querySelectorAll('rtept')]
    expect([home!.getAttribute('lat'), home!.getAttribute('lon'), home!.querySelector('ele')!.textContent, home!.querySelector('name')!.textContent]).toEqual(['50.000000', '9.123457', '120', '<Home>'])
    expect(turn!.querySelector('ele')).toBeNull()
  })
})
