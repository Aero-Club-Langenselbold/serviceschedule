import { mockMaps } from './support/mock-maps'
import { expect, expectPath, test } from './support/test'

const middle = async (page: import('@playwright/test').Page) => {
  const box = (await page.locator('[data-flight-map]').boundingBox())!
  return { position: { x: box.width / 2, y: box.height / 2 } }
}

test.describe('Flugvorbereitung', () => {
  test('lädt die Karte erst nach der Zustimmung und zeigt Klasse, Grenzen und Stand', async ({ page, loginAs }) => {
    const asked = await mockMaps(page)
    await loginAs('user')
    await page.goto('/')
    await page.locator('main').getByRole('link', { name: 'Flugvorbereitung' }).click()
    await expectPath(page, '/flight-preparation')
    await expect(page.locator('[data-map-consent]')).toContainText('tiles.openfreemap.org')
    await expect(page.locator('[data-aviation-loaded]')).toContainText('01.12.2026, 04:20 (03:20 UTC)')
    expect(asked).toEqual([])

    // the notice is there before anything is loaded
    await page.locator('[data-privacy-link]').click()
    await expect(page.locator('[data-map-hosts] li')).toHaveText(['tiles.openfreemap.org', 'tiles.mapterhorn.com'])
    expect(asked).toEqual([])
    await page.goBack()

    const points = page.waitForResponse(/flight-preparation\/airspaces/)
    await page.locator('[data-load-map]').click()
    await points
    await expect(page.locator('[data-flight-map] canvas')).toBeVisible()
    expect(asked).toContain('tiles.openfreemap.org')
    await expect(page.locator('.maplibregl-ctrl-attrib a', { hasText: 'openAIP' })).toHaveAttribute('href', 'https://www.openaip.net')

    // both airspaces above the middle of the map, the lower one first
    await expect(async () => {
      await page.locator('[data-flight-map] canvas').click(await middle(page))
      await expect(page.locator('[data-airspace]')).toHaveCount(2, { timeout: 1000 })
    }).toPass()
    const zone = page.locator('[data-airspace]').first()
    await expect(zone).toContainText('Kontrollzone (CTR) · Klasse D')
    await expect(zone.locator('[data-limit="lower"]')).toHaveText('GND')
    await expect(zone.locator('[data-limit="upper"]')).toContainText('2500 ft MSL ≈ 760 m')
    await expect(page.locator('[data-airspace="tma"] [data-limit="lower"]')).toContainText('FL 65')
  })

  test('findet einen Flugplatz und zeigt ihn', async ({ page, loginAs }) => {
    // the map jumps instead of flying: a click on the way would stop it
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await mockMaps(page)
    await loginAs('user')
    await page.goto('/flight-preparation')
    await page.locator('[data-load-map]').click()
    await expect(page.locator('[data-flight-map] canvas')).toBeVisible()
    await page.locator('[data-place-search] input').fill('edxx')
    await page.locator('[data-place="field"]').click()
    await expect(async () => {
      await page.locator('[data-flight-map] canvas').click(await middle(page))
      await expect(page.locator('[data-airfield="field"]')).toContainText('Bahn 07/25: 950 m, Gras', { timeout: 1000 })
    }).toPass()
    // nothing sticks out on a phone
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
  })

  test('zeigt die Lufträume auch ohne Grundkarte', async ({ page, loginAs }) => {
    await mockMaps(page, { reachable: false })
    await loginAs('user')
    await page.goto('/flight-preparation')
    await page.locator('[data-load-map]').click()
    await expect(page.locator('[data-map-no-base]')).toBeVisible()
    await expect(async () => {
      await page.locator('[data-flight-map] canvas').click(await middle(page))
      await expect(page.locator('[data-airspace="ctr"]')).toBeVisible({ timeout: 1000 })
    }).toPass()
  })

  test('plant eine Strecke auf der Karte, speichert und exportiert sie', async ({ page, api, loginAs }) => {
    await mockMaps(page)
    await loginAs('user')
    await page.goto('/flight-preparation')
    const loaded = page.waitForResponse(/flight-preparation\/airspaces/)
    await page.locator('[data-load-map]').click()
    await loaded
    const canvas = page.locator('[data-flight-map] canvas')
    await expect(canvas).toBeVisible()
    await page.locator('[data-plan-route]').click()
    const { position } = await middle(page)
    await expect(async () => {
      await canvas.click({ position })
      await expect(page.locator('[data-point]')).toHaveCount(1, { timeout: 1000 })
    }).toPass()
    await canvas.click({ position: { x: position.x + 70, y: position.y } })
    await expect(page.locator('[data-point]')).toHaveCount(2)
    await expect(page.locator('[data-leg-line="0"]')).toContainText('Kurs 090°')
    await expect(page.locator('[data-crossing="ctr"]')).toContainText('Höhe prüfen')

    // drag the second place down: the course turns south
    const marker = page.locator('[data-route-point="1"]')
    await marker.scrollIntoViewIfNeeded()
    const box = (await marker.boundingBox())!
    await page.mouse.move(box.x + box.width / 2, box.y + box.height / 2)
    await page.mouse.down()
    await page.mouse.move(box.x + box.width / 2, box.y + box.height / 2 + 70, { steps: 5 })
    await page.mouse.up()
    await expect(page.locator('[data-leg-line="0"]')).toContainText('Kurs 135°')
    await expect(page.locator('[data-point]')).toHaveCount(2)

    await page.locator('[data-point="0"] input').fill('Start')
    await page.locator('[data-point="1"] input').fill('Ziel')
    await page.locator('[data-save-route]').click()
    await page.getByRole('switch', { name: 'Mit dem Verein teilen' }).click()
    await page.locator('[data-confirm-save]').click()
    await expect(page.locator('[data-route-message]')).toHaveText('Gespeichert.')
    expect(api.state.flightPrep.routes).toMatchObject([{ name: 'Start – Ziel', shared: true, content: { points: [{ name: 'Start' }, { name: 'Ziel' }] } }])

    await page.locator('[data-route-files]').click()
    const download = page.waitForEvent('download')
    await page.getByRole('menuitem', { name: 'Als CUP exportieren' }).click()
    expect((await download).suggestedFilename()).toBe('Start-Ziel.cup')

    // still there after loading the page anew, and gone after clearing
    await page.reload()
    await expect(page.locator('[data-point]')).toHaveCount(2)
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
  })

  test('berechnet den Kurs ohne Karte und druckt das Formblatt', async ({ page, loginAs }) => {
    const asked = await mockMaps(page)
    await loginAs('user')
    await page.goto('/flight-preparation/calculation')
    const field = (name: string) => page.locator(`[data-field="${name}"] input`)
    for (const [name, value] of Object.entries({ course: '322', distance: '36', tas: '70', windFrom: '300', windSpeed: '10.8', variation: '3', deviation: '-2' })) await field(name).fill(value)
    await expect(page.locator('[data-result="compassHeading"]')).toHaveText('315°')
    await expect(page.locator('[data-result="duration"]')).toHaveText('42 min')
    await expect(page.locator('[data-wind-triangle] svg')).toBeVisible()
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)

    await page.locator('[data-print-sheet]').click()
    await expect(page.locator('[data-cell="magneticHeading-0"]')).toHaveText('313°')
    await expect(page.locator('[data-print-drawing]')).toHaveCount(1)
    await page.goBack()
    await field('windSpeed').fill('90')
    await expect(page.locator('[data-impossible]')).toContainText('Nicht fliegbar')
    expect(asked).toEqual([])
  })

  test('importiert eine Aufgabe und öffnet geteilte Strecken als Kopie', async ({ page, api, loginAs }) => {
    await mockMaps(page)
    await loginAs('user')
    await page.goto('/flight-preparation/calculation')
    await page.locator('[data-route-files]').click()
    await page.getByRole('menuitem', { name: 'CUP-Datei importieren' }).click()
    await page.locator('[data-cup-file]').setInputFiles({ name: 'a.cup', mimeType: 'text/plain',
      buffer: Buffer.from('name,lat,lon\r\nPlatz,5000.000N,00900.000E\r\nWende,5100.000N,00900.000E\r\n-----Related Tasks-----\r\nTag 1,Platz,Wende,Platz\r\n') })
    await page.locator('[data-use-task]').click()
    await expect(page.locator('[data-leg]')).toHaveCount(2)
    await expect(page.locator('[data-leg="1"] [data-field="course"] input')).toHaveAttribute('placeholder', '180')

    const content = { points: [{ name: 'A', lon: 9, lat: 50, elevation: null }, { name: 'B', lon: 10, lat: 50, elevation: null }], legs: [{ altitude: 900, windFrom: null, windSpeed: null, course: null, distance: null, variation: null, deviation: null, tas: null, climb: null, qnh: null, notes: null }],
      aircraft: { type: null, registration: null, glideRatio: null, glideSpeed: null, minSink: null, minSinkSpeed: null, climb: null, climbSpeed: null, cruiseSpeed: null, deviations: [] }, weather: null, remarks: null }
    api.state.flightPrep.routes.push({ id: 'theirs', owner: 'ben@example.org', ownerName: 'Becker, Ben', name: 'Bens Runde', shared: true, version: 0, content })
    await page.locator('[data-open-library]').click()
    await expect(page.locator('[data-route="theirs"]')).toContainText('Becker, Ben')
    await page.locator('[data-route="theirs"] [data-choose-route]').click()
    await expect(page.locator('[data-route-message]')).toContainText('Als Kopie geöffnet')
    await expect(page.locator('[data-leg]')).toHaveCount(1)
    await page.locator('[data-save-route]').click()
    await page.locator('[data-confirm-save]').click()
    await expect(page.locator('[data-route-message]')).toHaveText('Gespeichert.')
    expect(api.state.flightPrep.routes.map(route => route.owner)).toEqual(['ben@example.org', 'user@example.org'])
  })

  test('zeigt Windfahnen über die Zeit und das Wetter an einer Stelle', async ({ page, loginAs }) => {
    await page.emulateMedia({ reducedMotion: 'reduce' })
    await mockMaps(page)
    await loginAs('user')
    await page.goto('/flight-preparation')
    await page.locator('[data-load-map]').click()
    const bar = page.locator('[data-forecast-bar]')
    // source, model and run stand beside the time
    await expect(bar.locator('[data-forecast-time]')).toContainText(/Gültig .* UTC\), ICON-D2/)
    await expect(bar.locator('[data-run="ICON_D2"]')).toContainText('ICON-D2, Modelllauf vom')
    await expect(bar).toContainText('Deutscher Wetterdienst über Open-Meteo')

    const wind = page.waitForResponse(/forecast\/wind/)
    await bar.getByRole('switch', { name: 'Windfahnen' }).click()
    const first = new URL((await wind).url()).searchParams.get('at')
    // the map may ask for the first hour once more when it settles
    const next = page.waitForResponse(response => /forecast\/wind/.test(response.url()) && new URL(response.url()).searchParams.get('at') !== first)
    await bar.locator('[data-later]').click()
    expect(Date.parse(new URL((await next).url()).searchParams.get('at')!) - Date.parse(first!)).toBe(3_600_000)

    await expect(async () => {
      await page.locator('[data-flight-map] canvas').click(await middle(page))
      await page.locator('[data-show-weather]').click({ timeout: 1000 })
    }).toPass()
    const panel = page.locator('[data-weather-panel]')
    await expect(panel.locator('[data-fact="cloudBase"]')).toContainText('m AGL')
    await expect(panel.locator('[data-weather-hour]')).toContainText('ICON-D2')
    await expect(panel.locator('[data-airport="EDYY"]')).toContainText('METAR EDYY')
    await expect(panel.locator('[data-reports-source]')).toContainText('Aviation Weather Center (NOAA)')
    // the last day is the one of the coarser model
    await bar.locator('[data-forecast-day]').last().click()
    await expect(panel.locator('[data-weather-hour]')).toContainText('ICON-EU')
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
  })

  test('zeigt Thermikkarten mit Legende, Stand und Werten an einer Stelle', async ({ page, api, loginAs }) => {
    api.state.flightPrep.now = new Date().setUTCHours(11, 0, 0, 0)
    await mockMaps(page)
    await loginAs('user')
    await page.goto('/flight-preparation')
    await page.locator('[data-load-map]').click()
    await expect(page.locator('[data-flight-map] canvas')).toBeVisible()
    const tiles = () => api.requests.filter(request => request.path === '/flight-preparation/thermals/tile')
    expect(tiles()).toHaveLength(0)

    const trophy = page.waitForRequest(request => request.url().endsWith('/achievements/thermal-forecast'))
    const tile = page.waitForRequest(/thermals\/tile/)
    await page.locator('[data-thermal-layer]').click()
    await page.getByRole('option', { name: 'Steigwert', exact: true }).click()
    // the pictures come from the own server, which has to know who asks
    expect((await tile).headers().authorization).toMatch(/^Bearer /)
    await trophy
    const legend = page.locator('[data-thermal-legend]')
    await expect(legend.locator('[data-legend-step]')).toHaveText(['< 0,5 m/s', '0,5–1 m/s', '1–1,5 m/s', '1,5–2 m/s', '2–3 m/s', '≥ 3 m/s'])
    await expect(legend).toContainText('Schätzung')
    await expect(legend.locator('[data-run="ICON_D2"]')).toContainText('Modelllauf vom')
    await expect(legend.locator('[data-dwd-source]')).toContainText('Datenbasis: Deutscher Wetterdienst (CC BY 4.0)')
    await expect(page.locator('.maplibregl-ctrl-attrib a', { hasText: 'DWD' }).first()).toBeAttached()

    // every cloud, in the colour of the climb
    await page.locator('[data-thermal-layer]').click()
    await page.getByRole('option', { name: 'Bewölkung nach Steigwert' }).click()
    await expect(legend.locator('[data-legend-step]').first()).toHaveText('kein Steigen')
    await expect(legend.locator('[data-density]')).toHaveCount(4)
    await expect.poll(() => tiles().at(-1)!.query.get('layer')).toBe('COVER')

    // another hour, another day: other maps, and the later ones are marked
    const first = tiles()[0]!.query.get('at')
    await page.locator('[data-later]').click()
    await expect.poll(() => tiles().at(-1)!.query.get('at')).not.toBe(first)
    await page.locator('[data-forecast-day]').last().click()
    await expect(legend.locator('[data-uncertain]')).toBeVisible()
    await expect(legend.locator('[data-run="ICON_EU"]')).toBeVisible()
    await expect.poll(() => tiles().at(-1)!.query.get('model')).toBe('ICON_EU')

    await expect(async () => {
      await page.locator('[data-flight-map] canvas').click(await middle(page))
      await page.locator('[data-show-weather]').click({ timeout: 1000 })
    }).toPass()
    const place = page.locator('[data-thermal-place]')
    await expect(place.locator('[data-thermal-fact="climb"]')).toContainText('m/s')
    await expect(place.locator('[data-thermal-fact="condensation"]')).toContainText('m AGL')
    await expect(place.locator('[data-thermal-course] tbody tr')).not.toHaveCount(0)
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
  })

  test('füllt den Wind der Schenkel aus der Vorhersage, Eingetragenes geht vor', async ({ page, loginAs }) => {
    await mockMaps(page)
    await loginAs('user')
    await page.goto('/flight-preparation/calculation')
    await page.locator('[data-route-files]').click()
    await page.getByRole('menuitem', { name: 'CUP-Datei importieren' }).click()
    await page.locator('[data-cup-file]').setInputFiles({ name: 'a.cup', mimeType: 'text/plain',
      buffer: Buffer.from('name,lat,lon\r\nPlatz,5000.000N,01000.000E\r\nWende,5030.000N,01000.000E\r\n-----Related Tasks-----\r\nTag 1,Platz,Wende\r\n') })
    await page.locator('[data-use-task]').click()
    const leg = page.locator('[data-leg="0"]')
    const field = (name: string) => leg.locator(`[data-field="${name}"] input`)
    await field('altitude').fill('1500')
    await field('tas').fill('100')
    await page.locator('[data-departure-day]').click()
    await page.getByRole('option').nth(2).click()
    await page.locator('input[type="time"]').fill('13:20')
    await expect(leg.locator('[data-leg-wind-source]')).toContainText(/ICON-(D2|EU), Modelllauf vom .* UTC\), gültig/)
    await expect(field('windSpeed')).toHaveAttribute('placeholder', /\d+/)
    await expect(leg.locator('[data-result="groundSpeed"]')).not.toHaveText('–')
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)

    await field('windFrom').fill('90')
    await field('windSpeed').fill('5')
    await expect(leg.locator('[data-leg-wind-replaced]')).toContainText('Es gilt dein eingetragener Wind.')
    await field('windFrom').fill('')
    await field('windSpeed').fill('')
    await expect(leg.locator('[data-leg-wind-source]')).toBeVisible()

    // straight ahead 56 km, with a climb the circling is added
    const arrival = page.locator('[data-schedule-point="1"] [data-arrival]')
    await expect(page.locator('[data-schedule-point="0"] [data-arrival]')).toContainText('13:20')
    await expect(arrival).toContainText('UTC')
    const straight = await arrival.textContent()
    await page.getByLabel('Gleitzahl').fill('40')
    await page.getByLabel('Bestes Gleiten').fill('100')
    await page.locator('[data-adopt-climb]').click()
    await expect(field('climb')).not.toHaveValue('')
    await expect(arrival).not.toHaveText(straight!)
    await expect(page.locator('[data-schedule] [data-dwd-source]')).toBeVisible()
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)

    await page.locator('[data-print-sheet]').click()
    await expect(page.locator('[data-cell="wind-0"]')).toContainText('kt')
    await expect(page.locator('[data-schedule-point="1"] [data-arrival]')).toContainText('UTC')
    await expect(page.locator('[data-print-reports]').first()).toContainText('METAR')
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
    // the map only for who agreed to it
    await expect(page.locator('[data-print-no-consent]')).toBeVisible()
    await page.locator('[data-print-no-consent] a').click()
    await page.locator('[data-load-map]').click()
    await expect(page.locator('[data-flight-map] canvas')).toBeVisible()
    await page.goto('/flight-preparation/print')
    await expect(page.locator('[data-map-picture]')).toHaveAttribute('src', /^data:image/)
    await page.getByRole('checkbox', { name: 'Karte' }).click()
    await expect(page.locator('[data-print-map]')).toHaveCount(0)
    await expect(page.locator('[data-print-sources]')).toContainText('Modelllauf vom')
  })

  test('nennt die Quellen mit ihren Lizenzen', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/flight-preparation')
    await page.locator('[data-sources-link]').click()
    await expectPath(page, '/flight-preparation/sources')
    await expect(page.locator('[data-source]')).toHaveCount(7)
    await expect(page.locator('[data-source="thermals"]')).toContainText('Deutscher Wetterdienst')
  })

  test('mit dem Recht lassen sich Flugzeuge pflegen', async ({ page, api, loginAs }) => {
    await loginAs('admin')
    await page.goto('/settings?tab=flightPreparation&section=aircraft')
    // the aircraft of the club are there already and only get their values
    const club = page.locator('[data-aircraft="a1"]')
    await expect(club.locator('[data-of-club]')).toBeVisible()
    await club.locator('[data-edit-flight-aircraft]').click()
    await expect(page.locator('[data-club-name]')).toHaveText('D-1234 · ASK 21')
    await page.locator('[data-form-field="cruiseSpeed"] input').fill('90')
    await page.locator('[data-every-thirty]').click()
    await page.locator('[data-deviation="3"] input').nth(1).fill('2')
    await page.locator('[data-ballast-switch]').click()
    await expect(page.locator('[data-save-flight-aircraft]')).toBeDisabled()
    await page.locator('[data-ballast-field="litres"] input').fill('100')
    await page.locator('[data-ballast-field="cruiseSpeed"] input').fill('120')
    await page.locator('[data-save-flight-aircraft]').click()
    await expect(page.locator('[data-aircraft]', { hasText: 'D-1234' })).toContainText('Mit 100 l Wasserballast')
    expect(api.state.flightPrep.aircraft[1]).toMatchObject({ aircraftId: 'a1', cruiseSpeed: 90, deviations: [{ heading: 90, deviation: 2 }], ballast: { litres: 100, cruiseSpeed: 120, glideRatio: null } })

    await page.goto('/flight-preparation/calculation')
    await page.locator('[data-choose-aircraft]').click()
    await page.getByRole('option', { name: 'ASK 21 · D-1234' }).click()
    const speed = page.locator('[data-leg="0"] [data-field="tas"] input')
    await expect(speed).toHaveValue('90')
    await page.locator('[data-with-ballast]').click()
    await expect(speed).toHaveValue('120')
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
  })

  test('die Werte lassen sich auch am Flugzeug selbst erfassen', async ({ page, api, loginAs }) => {
    await loginAs('admin')
    await page.goto('/maintenance/a1')
    await page.locator('main [data-edit-aircraft]').click()
    const values = page.locator('[data-club-aircraft-values]')
    await values.locator('[data-form-field="glideRatio"] input').fill('34')
    await values.locator('[data-save-aircraft-values]').click()
    await expect(page.getByText('Werte gespeichert.').first()).toBeVisible()
    expect(api.state.flightPrep.aircraft[1]).toMatchObject({ aircraftId: 'a1', glideRatio: 34, ballast: null })
  })

  test('ohne das Recht bleiben die Einstellungen zu', async ({ page, loginAs }) => {
    await loginAs('user')
    await page.goto('/settings?tab=flightPreparation')
    await expectPath(page, '/permission-denied')
  })

  test('mit dem Recht lassen sich Adressen ändern und zurücksetzen', async ({ page, api, loginAs }) => {
    await loginAs('admin')
    await page.goto('/settings?tab=flightPreparation&section=weather')
    const weather = page.locator('[data-interface="DWD"]')
    await weather.locator('[data-interface-address]').fill('https://spiegel.example.org/')
    await weather.locator('[data-interface-save]').click()
    await expect(weather.getByRole('status')).toContainText('Gespeichert.')
    expect(api.state.flightPrep.interfaces.find(item => item.kind === 'DWD')!.address).toBe('https://spiegel.example.org/')
    await weather.locator('[data-interface-reset]').click()
    await expect(weather.locator('[data-interface-address]')).toHaveValue('https://opendata.dwd.de/weather/nwp/v1/m/')
  })

  test('fehlt ohne das Modul überall', async ({ page, api, loginAs }) => {
    api.state.modules = ['SCHEDULE', 'EVENTS']
    await loginAs('admin')
    await page.goto('/')
    await expect(page.locator('main').getByRole('link', { name: 'Dienstpläne' })).toBeVisible()
    await expect(page.locator('main').getByRole('link', { name: 'Flugvorbereitung' })).toHaveCount(0)
    await page.goto('/flight-preparation')
    await expectPath(page, '/permission-denied')
    await page.goto('/settings')
    await expect(page.getByRole('tab', { name: 'Flugvorbereitung' })).toHaveCount(0)
  })
})
