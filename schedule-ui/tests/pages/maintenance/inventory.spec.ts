import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { expect, it, vi } from 'vitest'
import Inventory from '~/pages/maintenance/inventory.vue'

// The tooltip of the confirmation dialog needs the provider of UApp, which the test mount lacks.
const stubs = { ConfirmationDialog: true, MaintenanceInventoryForm: true, MaintenanceInventoryHistory: true }

const mountInventory = async (username = 'testuser', route = '/maintenance/inventory') => {
  await useUserStore().login({ username, password: 'howwouldiknow' })
  const page = await mountSuspended(Inventory, { route, global: { stubs } })
  await vi.waitFor(() => expect(page.find('[data-item]').exists()).toBe(true))
  return page
}

it ('Lists the consumables with stock, location and minimum', async () => {
  const page = await mountInventory()
  expect(page.findAll('[data-item]').map(item => item.attributes('data-item'))).toEqual(['i1', 'i2', 'i6'])
  const politur = page.find('[data-item="i1"]')
  expect(politur.text()).toContain('Running low')
  expect(politur.text()).toContain('Regal A')
  expect(politur.text()).toContain('Min. 2 Dosen')
  expect(page.find('[data-item="i2"]').text()).toContain('Enough')
})

it ('Shows the spare parts with the aircraft types they fit and filters them', async () => {
  const page = await mountInventory('testuser', '/maintenance/inventory?kind=SPARE_PART')
  expect(page.findAll('[data-item]')).toHaveLength(3)
  expect(page.find('[data-item="i3"]').text()).toContain('ASK 21')
  expect(page.find('[data-item="i3"]').text()).toContain('Empty')
  expect(page.find('[data-item="i3"]').text()).toContain('Aircraft · ASK 21')
  expect(page.find('[data-item="i4"]').text()).toContain('Aircraft · all types')

  await page.find('input[placeholder="Search items"]').setValue('brems')
  expect(page.findAll('[data-item]').map(item => item.attributes('data-item'))).toEqual(['i5'])

  await page.find('input[placeholder="Search items"]').setValue('')
  await page.find('button[role="switch"]').trigger('click')
  expect(page.findAll('[data-item]').map(item => item.attributes('data-item'))).toEqual(['i3'])
})

it ('Lets every user count a fill level', async () => {
  const page = await mountInventory()
  const low = page.find('[data-item="i2"]').findAll('button').find(button => button.text() === 'Low')!
  await low.trigger('click')
  expect(low.attributes('aria-pressed')).toBe('true')
  await vi.waitFor(() => expect(page.find('[data-item="i2"]').text()).toContain('Running low'))
})

it ('Offers the administration only to maintenance administrators', async () => {
  const userPage = await mountInventory()
  expect(userPage.html()).not.toContain('Add item')
  expect(userPage.find('[aria-label="Edit item"]').exists()).toBe(false)
  expect(userPage.find('[aria-label="History"]').exists()).toBe(true)

  const adminPage = await mountInventory('testmaintenanceadmin')
  expect(adminPage.html()).toContain('Add item')
  expect(adminPage.find('[aria-label="Edit item"]').exists()).toBe(true)
})

it ('Shows the category of consumables and filters them like spare parts', async () => {
  const page = await mountInventory()
  // only consumables of a category say what they fit, the others fit everything
  expect(page.find('[data-item="i1"] [data-item-fits]').exists()).toBe(false)
  expect(page.find('[data-item="i6"] [data-item-fits]').text()).toBe('Other equipment · Winde')

  const router = useRouter()
  await router.replace('/maintenance/inventory?fits=AIRCRAFT')
  await flushPromises()
  // consumables without category fit aircraft too, the grease of the winch does not
  expect(page.findAll('[data-item]').map(item => item.attributes('data-item'))).toEqual(['i1', 'i2'])
  await router.replace('/maintenance/inventory?fits=OTHER|Winde')
  await flushPromises()
  expect(page.findAll('[data-item]').map(item => item.attributes('data-item'))).toEqual(['i1', 'i2', 'i6'])
  await router.replace('/maintenance/inventory?fits=OTHER|Winde&kind=SPARE_PART')
  await flushPromises()
  // no spare part fits the winch
  expect(page.find('[data-item]').exists()).toBe(false)
})

it ('Filters by the aircraft/equipment named in the link', async () => {
  const page = await mountInventory('testuser', '/maintenance/inventory?kind=SPARE_PART&aircraft=a1')
  // the ASK 21 becomes the filter of its category and type
  await vi.waitFor(() => expect(useRoute().query.fits).toBe('AIRCRAFT|ASK 21'))
  expect(useRoute().query.aircraft).toBeUndefined()
  await flushPromises()
  expect(page.findAll('[data-item]').map(item => item.attributes('data-item'))).toEqual(['i3', 'i4'])
})

it ('Duplicates an item and opens the copy for editing right away', async () => {
  await useUserStore().login({ username: 'testmaintenanceadmin', password: 'howwouldiknow' })
  const page = await mountSuspended(Inventory, {
    route: '/maintenance/inventory', global: { stubs: { ConfirmationDialog: true, MaintenanceInventoryHistory: true } }
  })
  await vi.waitFor(() => expect(page.find('[data-item="i1"]').exists()).toBe(true))

  await page.find('[data-item="i1"] [data-duplicate]').trigger('click')

  const calls = (globalThis as any).__apiCalls as { url: string, options: any }[]
  await vi.waitFor(() => expect(calls.some(call => call.url === '/maintenance/inventory/i1/duplicate')).toBe(true))
  const duplicated = calls.filter(call => call.url === '/maintenance/inventory/i1/duplicate').at(-1)!
  expect(duplicated.options.method).toBe('POST')
  expect(duplicated.options.body).toEqual({ name: 'Politur (copy)' })

  // the form edits the copy (not a new item and not the original)
  await vi.waitFor(() => expect(document.body.querySelector<HTMLInputElement>('form#inventory-form input')?.value).toBe('Politur (copy)'))
  expect(document.body.textContent).toContain('Edit item')
  document.body.querySelector<HTMLButtonElement>('button[form="inventory-form"]')!.click()
  await vi.waitFor(() => expect(calls.some(call => call.url === '/maintenance/inventory/i-copy' && call.options.method === 'PUT')).toBe(true))
  expect(calls.some(call => call.url === '/maintenance/inventory/i1' && call.options.method === 'PUT')).toBe(false)
  page.unmount()
})

it ('Offers duplicating only to maintenance administrators', async () => {
  const userPage = await mountInventory()
  expect(userPage.find('[data-duplicate]').exists()).toBe(false)
  const adminPage = await mountInventory('testmaintenanceadmin')
  expect(adminPage.findAll('[data-duplicate]')).toHaveLength(3)
})

it ('Names the compound material an item works with', async () => {
  const page = await mountInventory()
  expect(page.find('[data-item="i1"] [data-item-compatible]').text()).toBe('Works with: Reifenschlauch 4.00-4')
  expect(page.find('[data-item="i2"] [data-item-compatible]').text()).toBe('Works with: Batterie 12 V')
  expect(page.find('[data-item="i6"] [data-item-compatible]').exists()).toBe(false)
})
