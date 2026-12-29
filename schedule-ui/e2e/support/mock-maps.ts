import type { Page } from '@playwright/test'

/** A made up base map: woods, a river and a town, drawn without tiles or fonts. */
const area = (corners: number[][]) => ({ type: 'geojson', data: { type: 'Feature', properties: {}, geometry: { type: 'Polygon', coordinates: [[...corners, corners[0]]] } } })
const STYLE = {
  version: 8,
  sources: {
    wood: area([[8.4, 51], [9.3, 51.3], [9.7, 50.9], [8.9, 50.7]]),
    wood2: area([[10.8, 49.9], [11.9, 50.2], [11.6, 49.6], [10.9, 49.5]]),
    town: area([[10, 50.52], [10.3, 50.5], [10.35, 50.64], [10.1, 50.7]]),
    river: { type: 'geojson', data: { type: 'Feature', properties: {}, geometry: { type: 'LineString', coordinates: [[7.5, 50], [8.6, 50.15], [9.5, 50.05], [10.15, 50.6], [11.3, 50.7], [12.8, 51.4]] } } },
  },
  layers: [
    { id: 'land', type: 'background', paint: { 'background-color': '#f5f3ea' } },
    { id: 'wood', type: 'fill', source: 'wood', paint: { 'fill-color': '#d5e6c8' } },
    { id: 'wood2', type: 'fill', source: 'wood2', paint: { 'fill-color': '#d5e6c8' } },
    { id: 'town', type: 'fill', source: 'town', paint: { 'fill-color': '#ddd6cd' } },
    { id: 'river', type: 'line', source: 'river', paint: { 'line-color': '#9cc4e0', 'line-width': 4 } },
  ],
}

/** Answers the providers of the maps, so no test asks a real one; returns the hosts the page asked. */
export async function mockMaps(page: Page, { reachable = true } = {}) {
  const asked: string[] = []
  await page.route(/^https:\/\/(tiles\.openfreemap\.org|tiles\.mapterhorn\.com)\//, (route) => {
    const url = new URL(route.request().url())
    asked.push(url.host)
    const headers = { 'access-control-allow-origin': '*' }
    if (!reachable) return route.fulfill({ status: 503, headers })
    if (url.pathname.startsWith('/styles/')) return route.fulfill({ headers, json: STYLE })
    // no tiles: the hill shading stays empty
    if (url.pathname.endsWith('.json')) return route.fulfill({ headers, json: { tilejson: '3.0.0', tiles: ['https://tiles.mapterhorn.com/{z}/{x}/{y}.webp'], minzoom: 0, maxzoom: 1 } })
    return route.fulfill({ status: 404, headers })
  })
  return asked
}
