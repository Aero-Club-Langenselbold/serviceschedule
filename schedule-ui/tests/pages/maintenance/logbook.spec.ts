import { mountSuspended } from '@nuxt/test-utils/runtime'
import { expect, it, vi } from 'vitest'
import Logbook from '~/pages/maintenance/logbook.vue'

const stubs = { ConfirmationDialog: true }
const calls = () => (globalThis as any).__apiCalls as { url: string, options: any }[]

const mountLogbook = async (route = '/maintenance/logbook', username = 'testuser') => {
  await useUserStore().login({ username, password: 'howwouldiknow' })
  const page = await mountSuspended(Logbook, { route, global: { stubs } })
  await vi.waitFor(() => expect(page.find('[data-aircraft-filter]').exists()).toBe(true))
  await vi.waitFor(() => expect(page.findAll('[data-entry]').length + page.findAll('[data-logbook-empty]').length).toBeGreaterThan(0))
  return page
}
const shownIds = (page: Awaited<ReturnType<typeof mountLogbook>>) => page.findAll('[data-entry]').map(item => item.attributes('data-entry'))
const lastListCall = () => calls().filter(call => call.url.startsWith('/maintenance/logbook?')).at(-1)!

it ('Lists the logbook of all aircraft and equipment, latest first', async () => {
  const page = await mountLogbook()
  expect(shownIds(page)).toEqual(['lb1', 'lb2', 'lb3'])
  const first = page.find('[data-entry="lb1"]').text()
  expect(first).toContain('Haube geklebt')
  expect(first).toContain('Repair')
  expect(first).toContain('D-1234 · ASK 21')
  expect(first).toContain('testuser')
  expect(first).toContain('Politur')
  expect(first).toContain('1 defect')
  expect(first).toContain('1 photo')
  expect(page.find('[data-entry="lb2"]').text()).toContain('Maintenance')
})

it ('Filters by aircraft or equipment and by kind through the URL', async () => {
  const page = await mountLogbook('/maintenance/logbook?aircraft=a1&kind=MAINTENANCE')
  expect(shownIds(page)).toEqual(['lb3'])
  expect(lastListCall().url).toContain('aircraftId=a1')
  expect(lastListCall().url).toContain('kind=MAINTENANCE')
  expect(page.find('[data-kind-filter="MAINTENANCE"]').attributes('aria-pressed')).toBe('true')

  const empty = await mountLogbook('/maintenance/logbook?aircraft=w1&kind=REPAIR')
  expect(empty.find('[data-logbook-empty]').text()).toBe('No entries for this selection.')
})

it ('Opens an entry from the URL with everything that belongs to it', async () => {
  const page = await mountLogbook('/maintenance/logbook?entry=lb1')
  await vi.waitFor(() => expect(document.body.querySelector('[data-logbook-detail]')).not.toBeNull())
  const detail = document.body.querySelector('[data-logbook-detail]')!
  expect(detail.querySelector('[data-entry-details]')?.textContent).toContain('Mit Acrifix')
  expect(detail.querySelector('[data-entry-performers]')?.textContent).toContain('testuser')
  expect(detail.querySelector('[data-entry-materials]')?.textContent).toContain('1 Dosen')
  expect(detail.querySelector('[data-entry-defects] a')?.getAttribute('href')).toBe('/maintenance/defects?defect=d1')
  expect(detail.querySelector('[data-entry-photos] [data-photo="lp1"]')).not.toBeNull()
  expect(detail.querySelector('[data-edit-entry]')).not.toBeNull()
  expect(detail.querySelector('[data-add-photo]')).not.toBeNull()
  expect(detail.querySelector('[data-entry-meta]')?.textContent).toContain('Written by testuser')
  page.unmount()
})

it ('Shows the entries of others without edit controls', async () => {
  const page = await mountLogbook('/maintenance/logbook?entry=lb2')
  await vi.waitFor(() => expect(document.body.querySelector('[data-entry-performers]')?.textContent).toContain('Becker, Ben'))
  const detail = document.body.querySelector('[data-logbook-detail]')!
  expect(detail.querySelector('[data-edit-entry]')).toBeNull()
  expect(detail.querySelector('[data-add-photo]')).toBeNull()
  // a fill level is only noted as used
  expect(detail.querySelector('[data-entry-materials]')?.textContent).toContain('used')
  page.unmount()
})

it ('Opens the form for a defect when coming from the defect book', async () => {
  const page = await mountLogbook('/maintenance/logbook?new=1&aircraft=a1&defect=d1')
  await vi.waitFor(() => expect(document.body.querySelector('[data-logbook-form]')).not.toBeNull())
  await vi.waitFor(() => expect(document.body.querySelector('[data-logbook-defects]')?.textContent).toContain('Riss in der Haube'))
  expect(document.body.querySelector('[data-logbook-aircraft]')?.textContent).toContain('D-1234 · ASK 21')
  expect(document.body.querySelector('[data-logbook-kind]')?.textContent).toContain('Repair')
  expect(document.body.querySelector('[data-logbook-performers]')?.textContent).toContain('testuser')
  // the defect is still open, so it can be reported as done right away
  expect(document.body.querySelector('[data-mark-defects-done]')).not.toBeNull()
  page.unmount()
})
