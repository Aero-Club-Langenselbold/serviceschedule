import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { beforeEach, expect, it, vi } from 'vitest'
import Stocktaking from '~/pages/maintenance/stocktaking.vue'

const calls = () => ((globalThis as any).__apiCalls ??= []) as { url: string, options: any }[]
const lastCall = (url: string) => calls().filter(call => call.url === url).at(-1)

const mountStocktaking = async () => {
  await useUserStore().login({ username: 'testmaintenanceadmin', password: 'howwouldiknow' })
  const page = await mountSuspended(Stocktaking, { route: '/maintenance/stocktaking' })
  await vi.waitFor(() => expect(page.find('[data-item]').exists()).toBe(true))
  return page
}

const confirmButton = () => document.querySelector('[data-confirm-save]') as HTMLButtonElement | null

beforeEach(() => {
  calls().length = 0
  localStorage.removeItem('maintenance.stocktaking')
})

it ('Lists the items by storage location, those without location last', async () => {
  const page = await mountStocktaking()
  expect(page.findAll('[data-location]').map(group => group.attributes('data-location'))).toEqual(['Regal A', ''])
  expect(page.find('[data-location="Regal A"]').findAll('[data-item]').map(item => item.attributes('data-item'))).toEqual(['i1'])
  expect(page.find('[data-item="i1"]').text()).toContain('Expected: 2 Dosen')
  expect(page.find('[data-progress]').text()).toBe('0 of 6 counted')
  expect(page.find('[data-summary]').exists()).toBe(false)
})

it ('Confirms the expected stock with one tap and shows a difference of a count', async () => {
  const page = await mountStocktaking()
  await page.find('[data-item="i1"] [data-confirm-stock]').trigger('click')
  expect(page.find('[data-item="i1"] [data-matches]').exists()).toBe(true)

  await page.find('[data-item="i2"] [data-level="0"]').trigger('click')
  expect(page.find('[data-item="i2"] [data-difference]').text()).toBe('differs')

  const battery = page.find('[data-item="i4"] input')
  await battery.setValue('1')
  await battery.trigger('blur')
  await vi.waitFor(() => expect(page.find('[data-item="i4"] [data-difference]').exists()).toBe(true))
  expect(page.find('[data-item="i4"] [data-difference]').text()).toContain('−2 Stk.')

  expect(page.find('[data-progress]').text()).toBe('3 of 6 counted')
  expect(page.find('[data-summary]').text()).toContain('3 counted, 2 of them differ.')
  // kept on the device until saved
  expect(JSON.parse(localStorage.getItem('maintenance.stocktaking')!)).toEqual({ i1: 2, i2: 0, i4: 1 })

  // counted items can be hidden
  await page.find('[data-open-only]').trigger('click')
  expect(page.findAll('[data-item]').map(item => item.attributes('data-item')).sort()).toEqual(['i3', 'i5', 'i6'])
})

it ('Saves all counts at once after the confirmation', async () => {
  const page = await mountStocktaking()
  await page.find('[data-item="i1"] [data-confirm-stock]').trigger('click')
  await page.find('[data-item="i2"] [data-level="1"]').trigger('click')
  await page.find('[data-save-stocktaking]').trigger('click')
  await vi.waitFor(() => expect(confirmButton()).not.toBeNull())
  expect(document.querySelector('[data-confirm-dialog]')!.textContent).toContain('Mehrzweckfett')

  confirmButton()!.click()
  await flushPromises()
  await vi.waitFor(() => expect(lastCall('/maintenance/inventory/stocktaking')).toBeDefined())
  expect(lastCall('/maintenance/inventory/stocktaking')!.options).toMatchObject({
    method: 'POST', body: { counts: [{ itemId: 'i1', quantity: 2 }, { itemId: 'i2', quantity: 1 }] }
  })
  await vi.waitFor(() => expect(localStorage.getItem('maintenance.stocktaking')).toBeNull())
})

it ('Restores the counts of an interrupted stocktaking and discards them', async () => {
  localStorage.setItem('maintenance.stocktaking', JSON.stringify({ i3: 4, gone: 1 }))
  const page = await mountStocktaking()
  await vi.waitFor(() => expect(page.find('[data-progress]').text()).toBe('1 of 6 counted'))
  expect(page.find('[data-item="i3"] [data-difference]').text()).toContain('+4 Stk.')

  await page.find('[data-discard]').trigger('click')
  expect(page.find('[data-progress]').text()).toBe('0 of 6 counted')
  expect(localStorage.getItem('maintenance.stocktaking')).toBeNull()
})
