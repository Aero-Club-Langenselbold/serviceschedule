import { mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import Flight from '~/pages/operations/flight.vue'

const calls = () => (globalThis as any).__apiCalls as { url: string, options: any }[]
const stubs = { ConfirmationDialog: true }
const mounted: { unmount: () => void }[] = []
const open = async (route: string) => {
  const page = await mountSuspended(Flight, { route, global: { stubs } })
  mounted.push(page)
  return page
}

beforeEach(async () => {
  // the live channel stays open without signals
  vi.stubGlobal('fetch', vi.fn(async () => ({ ok: true, body: new ReadableStream() })))
  await useUserStore().login({ username: 'testoperationsadmin', password: 'x' })
})
afterEach(async () => {
  // what is still loading must not patch a page whose elements are gone
  await new Promise(resolve => setTimeout(resolve, 400))
  mounted.splice(0).forEach(page => page.unmount())
  vi.unstubAllGlobals()
  delete (globalThis as any).__flightOps
  delete (globalThis as any).__flightOpsStatus
  document.body.innerHTML = ''
})

const type = (selector: string, value: string) => {
  const input = document.querySelector(selector) as HTMLInputElement
  input.value = value
  input.dispatchEvent(new Event('input'))
}

it('shows the running operations: director, direction, ropes, releases, contacts and the course of the day', async () => {
  const page = await open('/operations/flight')
  await vi.waitFor(() => expect(page.find('[data-flight-director]').exists()).toBe(true))

  expect(page.find('[data-flight-status]').text()).toBe('Running')
  expect(page.find('[data-flight-director]').text()).toContain('Albers, Anna')
  expect(page.find('[data-flight-direction-value]').text()).toBe('25')
  expect(page.find('[data-flight-ropes]').text()).toContain('Rope links (Stoffseil)')
  expect(page.find('[data-set-direction="07"]').exists()).toBe(true)
  expect(page.find('[data-flight-release="Sektor Nord"]').text()).toContain('Sektor Nord · GND – FL 75')
  expect(page.find('[data-flight-release="Sektor Nord"]').text()).toContain('granted by Langen Radar')
  expect(page.find('[data-flight-contact="Rettungsdienst"] a').attributes('href')).toBe('tel:112')
  expect(page.find('[data-flight-document="Betriebshandbuch"]').exists()).toBe(true)
  expect(page.findAll('[data-flight-event]')).toHaveLength(4)
  expect(page.find('[data-flight-event="SECTOR_GRANTED"]').text()).toContain('Sector Sektor Nord released, GND – FL 75, granted by Langen Radar')
})

it('changes the direction', async () => {
  const page = await open('/operations/flight')
  await vi.waitFor(() => expect(page.find('[data-set-direction="07"]').exists()).toBe(true))

  await page.find('[data-set-direction="07"]').trigger('click')
  await vi.waitFor(() => expect(calls().some(call => call.url === '/operations/flight/today/direction' && call.options.body.directionId === 'dir-07')).toBe(true))
})

it('tells the direction the winch driver set, which the names of the ropes follow', async () => {
  ;(globalThis as any).__flightOps = { winchDirection: '07' }
  const page = await open('/operations/flight')
  await vi.waitFor(() => expect(page.find('[data-flight-winch-direction]').exists()).toBe(true))
  expect(page.find('[data-flight-winch-direction]').text()).toBe('The winch driver set 07. The names of the ropes follow it.')
  expect(page.find('[data-flight-direction-value]').text()).toBe('25')
})

it('withdraws a release with who withdrew it', async () => {
  const page = await open('/operations/flight')
  await vi.waitFor(() => expect(page.find('[data-flight-withdraw]').exists()).toBe(true))

  await page.find('[data-flight-withdraw]').trigger('click')
  await vi.waitFor(() => expect(document.querySelector('[data-withdraw-contact]')).not.toBeNull())
  // preset with who granted it
  expect((document.querySelector('[data-withdraw-contact]') as HTMLInputElement).value).toBe('Langen Radar')
  type('[data-withdraw-contact]', 'Langen Info')
  await vi.waitFor(() => expect((document.querySelector('[data-withdraw-save]') as HTMLButtonElement).disabled).toBe(false))
  ;(document.querySelector('[data-withdraw-save]') as HTMLElement).click()

  await vi.waitFor(() => expect(calls().some(call => call.url === '/operations/flight/today/releases/fe3/withdraw')).toBe(true))
  const body = calls().find(call => call.url === '/operations/flight/today/releases/fe3/withdraw')!.options.body
  expect(body).toEqual({ contact: 'Langen Info', occurredAt: null })
})

it('offers to start the operations when they do not run', async () => {
  ;(globalThis as any).__flightOps = { exists: false, running: false, director: null, direction: null, directionId: null, openReleases: [], events: [], isDirector: false, correctable: false }
  const page = await open('/operations/flight')
  await vi.waitFor(() => expect(page.find('[data-flight-start-button]').exists()).toBe(true))

  expect(page.find('[data-flight-status]').text()).toBe('Not started')
  expect(page.find('[data-flight-releases]').exists()).toBe(false)
  await page.find('[data-flight-start-button]').trigger('click')
  await vi.waitFor(() => expect(calls().some(call => call.url === '/operations/flight/today/start' && call.options.body.directionId === null)).toBe(true))
})

it('shows only the state to who does not run the operations', async () => {
  ;(globalThis as any).__flightOps = { operable: false, isDirector: false, correctable: false, contacts: null, documents: null }
  const page = await open('/operations/flight')
  await vi.waitFor(() => expect(page.find('[data-flight-director]').exists()).toBe(true))

  expect(page.find('[data-flight-take-over]').exists()).toBe(false)
  expect(page.find('[data-set-direction="07"]').exists()).toBe(false)
  expect(page.find('[data-flight-release-add]').exists()).toBe(false)
  expect(page.find('[data-flight-withdraw]').exists()).toBe(false)
  expect(page.find('[data-correct-event]').exists()).toBe(false)
  expect(page.find('[data-flight-contacts]').exists()).toBe(false)
  expect(page.find('[data-flight-protocol]').exists()).toBe(true)
})

it('offers flight directors who are not responsible to take over', async () => {
  ;(globalThis as any).__flightOps = { isDirector: false }
  const page = await open('/operations/flight')
  await vi.waitFor(() => expect(page.find('[data-flight-take-over]').exists()).toBe(true))

  expect(page.find('[data-flight-release-add]').exists()).toBe(false)
  await page.find('[data-flight-take-over]').trigger('click')
  await vi.waitFor(() => expect(calls().some(call => call.url === '/operations/flight/today/take-over')).toBe(true))
})

it('reads an earlier day with its minutes', async () => {
  const page = await open('/operations/flight?date=2026-05-02')
  await vi.waitFor(() => expect(page.find('[data-flight-status]').exists()).toBe(true))

  expect(calls().some(call => call.url === '/operations/flight/days/2026-05-02')).toBe(true)
  expect(page.find('[data-flight-status]').text()).toBe('Ended')
  expect(page.find('[data-flight-start]').exists()).toBe(false)
  window.URL.createObjectURL = vi.fn(() => 'blob:minutes')
  window.URL.revokeObjectURL = vi.fn()
  const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})
  await page.find('[data-flight-protocol]').trigger('click')
  await vi.waitFor(() => expect(click).toHaveBeenCalled())
  click.mockRestore()
  expect(calls().some(call => call.url === '/operations/flight/days/2026-05-02/protocol?lang=en')).toBe(true)
})

it('says so when a change was refused because others changed the operations', async () => {
  ;(globalThis as any).__flightOpsStatus = 409
  const page = await open('/operations/flight')
  await vi.waitFor(() => expect(page.find('[data-set-direction="07"]').exists()).toBe(true))

  await page.find('[data-set-direction="07"]').trigger('click')
  // loaded anew
  await vi.waitFor(() => expect(calls().filter(call => call.url === '/operations/flight/today').length).toBeGreaterThan(1))
})

it('enters a release of a sector not released yet, from the ground to a flight level', async () => {
  const page = await open('/operations/flight')
  await vi.waitFor(() => expect(page.find('[data-flight-release-add]').exists()).toBe(true))

  await page.find('[data-flight-release-add]').trigger('click')
  await vi.waitFor(() => expect(document.querySelector('[data-release-contact]')).not.toBeNull())
  // Sektor Nord is released already
  expect(document.querySelector('[data-release-sector]')!.textContent).toContain('Sektor Süd')
  type('[data-release-upper] [data-altitude-value]', '65')
  type('[data-release-contact]', 'Langen Radar')
  await vi.waitFor(() => expect((document.querySelector('[data-release-save]') as HTMLButtonElement).disabled).toBe(false))
  ;(document.querySelector('[data-release-save]') as HTMLElement).click()

  await vi.waitFor(() => expect(calls().some(call => call.url === '/operations/flight/today/releases')).toBe(true))
  expect(calls().find(call => call.url === '/operations/flight/today/releases')!.options.body)
    .toEqual({ sectorId: 'sec-s', lower: null, upper: { value: 65, unit: 'FL' }, contact: 'Langen Radar', occurredAt: null })
})

const select = (page: Awaited<ReturnType<typeof open>>, attribute: string) =>
  page.findAllComponents({ name: 'USelect' }).find(candidate => candidate.vm.$attrs[attribute] !== undefined)!

it('changes the flight instructor and adds a second one', async () => {
  const page = await open('/operations/flight')
  await vi.waitFor(() => expect(page.find('[data-flight-instructor-value]').exists()).toBe(true))
  expect(page.find('[data-flight-instructor-value]').text()).toBe('Lehrer, Fritz')
  expect(page.find('[data-flight-second-instructor]').exists()).toBe(false)

  await page.find('[data-flight-instructor-edit]').trigger('click')
  await vi.waitFor(() => expect(document.querySelector('[data-instructor-save]')).not.toBeNull())
  const save = () => document.querySelector('[data-instructor-save]') as HTMLButtonElement
  expect(save().disabled).toBe(true)
  // the same one twice
  select(page, 'data-instructor-second').vm.$emit('update:modelValue', 'u-fi1')
  await vi.waitFor(() => expect(document.body.textContent).toContain('The second flight instructor needs another first one.'))
  expect(save().disabled).toBe(true)
  select(page, 'data-instructor-first').vm.$emit('update:modelValue', 'u-fi2')
  await vi.waitFor(() => expect(save().disabled).toBe(false))
  save().click()

  await vi.waitFor(() => expect(calls().some(call => call.url === '/operations/flight/today/instructors')).toBe(true))
  expect(calls().find(call => call.url === '/operations/flight/today/instructors')!.options.body)
    .toEqual({ instructorId: 'u-fi2', secondInstructorId: 'u-fi1', occurredAt: null })
})

it('shows both flight instructors to everybody, only the flight director changes them', async () => {
  ;(globalThis as any).__flightOps = { operable: false, isDirector: false, correctable: false, contacts: null, documents: null, instructors: [], secondInstructor: { id: 'u-fi2', name: 'Otto, Olga' } }
  const page = await open('/operations/flight')
  await vi.waitFor(() => expect(page.find('[data-flight-second-instructor]').exists()).toBe(true))
  expect(page.find('[data-flight-second-instructor]').text()).toContain('Otto, Olga')
  expect(page.find('[data-flight-instructor-edit]').exists()).toBe(false)
})

it('tells the changes of the flight instructors in the course of the day', async () => {
  const event = (seq: number, type: string, instructor: string | null) => ({ id: `fi${seq}`, seq, type, occurredAt: '2026-11-27T09:00:00Z', recordedAt: '2026-11-27T09:00:00Z', recordedBy: 'Albers, Anna',
    director: null, instructor, direction: null, sector: null, lower: null, upper: null, contact: null, refersToId: null, voided: false, automatic: false, comment: null, correctedById: null })
  ;(globalThis as any).__flightOps = { events: [event(0, 'INSTRUCTOR_SET', 'Lehrer, Fritz'), event(1, 'SECOND_INSTRUCTOR_SET', null)] }
  const page = await open('/operations/flight')
  await vi.waitFor(() => expect(page.findAll('[data-flight-event]')).toHaveLength(2))
  expect(page.find('[data-flight-event="INSTRUCTOR_SET"]').text()).toContain('Flight instructor: Lehrer, Fritz')
  expect(page.find('[data-flight-event="SECOND_INSTRUCTOR_SET"]').text()).toContain('No second flight instructor any more')

  await page.find('[data-flight-event="INSTRUCTOR_SET"] [data-correct-event]').trigger('click')
  await vi.waitFor(() => expect(document.querySelector('[data-correction-instructor]')).not.toBeNull())
  expect(select(page, 'data-correction-instructor').props('modelValue')).toBe('u-fi1')
})
