import { mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import Settings from '~/components/settings/flight-preparation.vue'

const calls = () => ((globalThis as any).__apiCalls ??= []) as { url: string, options: any }[]
const item = (kind: string, fetchedBy: string, changes: Record<string, unknown> = {}) => ({
  kind, address: `https://${kind.toLowerCase()}.example.org/`, defaultAddress: `https://${kind.toLowerCase()}.example.org/`, enabled: true, fetchedBy, keyUse: 'NONE', keySet: false, unreadable: false,
  lastSuccessAt: null, lastError: null, lastErrorAt: null, dataLoadedAt: null, failingSince: null, loading: false, ...changes
})
const prep = () => (globalThis as any).__flightPrep
const openAip = () => prep().settings.interfaces[0]

beforeEach(async () => {
  calls().length = 0
  ;(globalThis as any).__flightPrep = { settings: { encryptionAvailable: true, interfaces: [
    item('OPENAIP', 'SERVER', { keyUse: 'REQUIRED', keySet: true, lastSuccessAt: '2026-12-01T03:20:00Z', dataLoadedAt: '2026-12-01T03:20:00Z' }), item('DWD', 'SERVER'), item('BASE_MAP', 'BROWSER'), item('AIP_LINK', 'LINK')
  ] } }
  await useUserStore().login({ username: 'testflightprepadmin', password: 'x' })
})
afterEach(() => {
  vi.unstubAllGlobals()
  delete (globalThis as any).__flightPrep
})

const mount = async (section = 'aviationData') => {
  const component = await mountSuspended(Settings, { props: { section } as any, global: { stubs: { ConfirmationDialog: true } } })
  await vi.waitFor(() => expect(component.findAll('[data-interface]')).toHaveLength(4))
  return component
}
const card = (component: Awaited<ReturnType<typeof mount>>, kind: string) => component.find(`[data-interface="${kind}"]`)
const sent = (method: string) => calls().filter(call => call.url.startsWith('/flight-preparation/') && call.options.method === method)

it('shows one section at a time with the state of its interfaces', async () => {
  const component = await mount()
  const visible = component.findAll('[data-interface]').filter(element => (element.element as HTMLElement).style.display !== 'none').map(element => element.attributes('data-interface'))
  expect(visible).toEqual(['OPENAIP', 'AIP_LINK'])
  expect(card(component, 'OPENAIP').find('[data-data-loaded]').text()).toContain('03:20 UTC')
  // only opened, never fetched
  expect(card(component, 'AIP_LINK').find('[data-interface-check]').exists()).toBe(false)
})

it('names the sources that deliver nothing and the runs of the maps', async () => {
  Object.assign(prep().settings.interfaces[1], { lastError: 'STORAGE', lastErrorAt: '2026-12-02T03:20:00Z', failingSince: '2026-12-01T05:20:00Z' })
  // nobody waits for what is switched off
  Object.assign(prep().settings.interfaces[2], { enabled: false, lastError: 'UNREACHABLE', failingSince: '2026-12-01T05:20:00Z' })
  prep().weather = { thermals: { problem: null, runs: [{ model: 'ICON_D2', run: '2026-12-01T00:00:00Z', outdated: true, loadedAt: '2026-12-01T01:40:00Z' }], steps: [], layers: [], ownSink: 1, maxZoom: 7 } }
  const component = await mount('weather')
  await vi.waitFor(() => expect(component.find('[data-thermal-runs]').exists()).toBe(true))
  expect(component.findAll('[data-failing]').map(line => line.attributes('data-failing'))).toEqual(['DWD'])
  expect(component.find('[data-failing="DWD"]').text()).toMatch(/At least 2 GB have to be free\..*05:20 UTC/)
  expect(component.find('[data-thermal-runs]').text()).toMatch(/01:40 UTC.*out of date|out of date.*01:40 UTC/)
})

it('saves a new key and forgets it', async () => {
  const component = await mount()
  const save = () => card(component, 'OPENAIP').find('[data-interface-save]')
  expect(save().attributes('disabled')).toBeDefined()
  await card(component, 'OPENAIP').find('[data-interface-key]').setValue(' secret ')
  await card(component, 'OPENAIP').find('form').trigger('submit')
  await vi.waitFor(() => expect(component.text()).toContain('Saved.'))
  expect(sent('PUT')[0]).toMatchObject({ url: '/flight-preparation/settings/OPENAIP', options: { body: { address: 'https://openaip.example.org/', enabled: true, apiKey: 'secret' } } })
  expect((card(component, 'OPENAIP').find('[data-interface-key]').element as HTMLInputElement).value).toBe('')
})

it('wants the key again for a new address, before anything is sent', async () => {
  const component = await mount()
  await card(component, 'OPENAIP').find('[data-interface-address]').setValue('https://other.example.org/')
  await card(component, 'OPENAIP').find('form').trigger('submit')
  await vi.waitFor(() => expect(component.find('[role="alert"]').text()).toContain('needs the key entered again'))
  expect(sent('PUT')).toEqual([])
})

it('explains why something was refused', async () => {
  const component = await mount()
  prep().status = 400
  await card(component, 'DWD').find('[data-interface-address]').setValue('http://intranet/')
  await card(component, 'DWD').find('form').trigger('submit')
  await vi.waitFor(() => expect(component.find('[role="alert"]').text()).toContain('Only public https addresses'))
})

it('goes back to the default', async () => {
  prep().settings.interfaces[1].address = 'https://mirror.example.org/'
  const component = await mount()
  expect(card(component, 'OPENAIP').find('[data-interface-reset]').exists()).toBe(false)
  prep().settings.interfaces[1].address = 'https://dwd.example.org/'
  await card(component, 'DWD').find('[data-interface-reset]').trigger('click')
  await vi.waitFor(() => expect(component.text()).toContain('The default applies again.'))
  expect(sent('DELETE').map(call => call.url)).toEqual(['/flight-preparation/settings/DWD'])
  expect((card(component, 'DWD').find('[data-interface-address]').element as HTMLInputElement).value).toBe('https://dwd.example.org/')
})

it('checks server interfaces on the server and maps in the browser', async () => {
  const fetched = vi.fn().mockResolvedValue({ ok: true, status: 200, json: async () => ({ version: 8, layers: [] }) })
  vi.stubGlobal('fetch', fetched)
  const component = await mount('maps')
  await card(component, 'BASE_MAP').find('[data-interface-check]').trigger('click')
  await vi.waitFor(() => expect(card(component, 'BASE_MAP').text()).toContain('The connection works.'))
  expect(fetched.mock.calls[0]![0]).toBe('https://base_map.example.org/')
  expect(sent('POST')).toEqual([])
  fetched.mockResolvedValue({ ok: true, status: 200, json: async () => ({}) })
  await card(component, 'BASE_MAP').find('[data-interface-check]').trigger('click')
  await vi.waitFor(() => expect(card(component, 'BASE_MAP').text()).toContain('not what is expected'))

  prep().checkError = 'REFUSED'
  await card(component, 'OPENAIP').find('[data-interface-check]').trigger('click')
  await vi.waitFor(() => expect(card(component, 'OPENAIP').text()).toContain('refuses access'))
  expect(sent('POST').map(call => call.url)).toEqual(['/flight-preparation/settings/OPENAIP/check'])
})

it('needs a key to load and shows failures with their time', async () => {
  Object.assign(openAip(), { keySet: false, lastError: 'REFUSED', lastErrorAt: '2026-12-02T03:20:00Z' })
  const component = await mount()
  expect(card(component, 'OPENAIP').find('[data-interface-load]').attributes('disabled')).toBeDefined()
  expect(card(component, 'OPENAIP').find('[data-last-error]').text()).toContain('refuses access')
})
