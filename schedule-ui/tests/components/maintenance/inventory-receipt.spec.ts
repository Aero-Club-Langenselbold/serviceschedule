import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { beforeEach, expect, it, vi } from 'vitest'
import InventoryReceipt from '~/components/maintenance/inventory-receipt.vue'
import type { InventoryItem } from '~/types/maintenance'

const calls = () => (globalThis as any).__apiCalls as { url: string, options: any }[]

const politur: InventoryItem = {
  id: 'i1', name: 'Politur', kind: 'CONSUMABLE', stocks: [{ location: 'Regal A', quantity: 2 }], counting: 'COUNT', quantity: 2, minQuantity: 2, unit: 'Dosen',
  comment: null, category: null, aircraftTypes: [], status: 'LOW', compatibleItemIds: []
}
const grease: InventoryItem = { ...politur, id: 'i2', name: 'Mehrzweckfett', counting: 'LEVEL', quantity: 0, minQuantity: null, unit: null, status: 'EMPTY' }

const mountReceipt = async (item: InventoryItem) => {
  const wrapper = await mountSuspended(InventoryReceipt, { props: { open: true, item } })
  await vi.waitFor(() => expect(document.body.querySelector('#inventory-receipt')).not.toBeNull())
  await flushPromises()
  return wrapper
}
const submitButton = () => document.body.querySelector<HTMLButtonElement>('button[form="inventory-receipt"]')!

// a modal of the test before stays in the body
beforeEach(() => {
  document.body.innerHTML = ''
})

it ('Adds the quantity received to the stock, typed in without steppers', async () => {
  const wrapper = await mountReceipt(politur)
  expect(document.body.querySelector('[data-stock-now]')!.textContent).toContain('Current stock: 2 Dosen')
  const number = wrapper.findComponent({ name: 'UInputNumber' })
  expect(number.props('increment')).toBe(false)
  expect(number.props('decrement')).toBe(false)
  expect(submitButton().disabled).toBe(true)

  number.vm.$emit('update:modelValue', 5)
  await flushPromises()
  expect(document.body.querySelector('[data-stock-after]')!.textContent).toContain('New stock: 7 Dosen')
  expect(submitButton().disabled).toBe(false)

  document.body.querySelector('#inventory-receipt')!.dispatchEvent(new Event('submit'))
  await flushPromises()
  expect(calls().filter(call => call.url === '/maintenance/inventory/i1/receipt').at(-1)!.options).toMatchObject({ method: 'POST', body: { quantity: 5 } })
  expect(wrapper.emitted('saved')![0]![0]).toMatchObject({ id: 'i1', quantity: 7 })
})

it ('Raises a fill level to one of the levels above it', async () => {
  const wrapper = await mountReceipt({ ...grease, quantity: 1, status: 'LOW' })
  const radio = wrapper.findAllComponents({ name: 'URadioGroup' }).find(group => group.vm.$attrs['data-testid'] === 'receipt-level')!
  expect((radio.props('items') as { value: number }[]).map(item => item.value)).toEqual([2])
  expect(radio.props('modelValue')).toBe(2)

  document.body.querySelector('#inventory-receipt')!.dispatchEvent(new Event('submit'))
  await flushPromises()
  expect(calls().filter(call => call.url === '/maintenance/inventory/i2/receipt').at(-1)!.options.body).toEqual({ quantity: 2 })
})

it ('Puts a receipt into the chosen storage location', async () => {
  const wrapper = await mountReceipt({ ...politur, stocks: [{ location: 'Regal A', quantity: 2 }, { location: 'Keller', quantity: 0 }] })
  const select = wrapper.findAllComponents({ name: 'USelect' }).find(item => item.vm.$attrs['data-testid'] === 'receipt-location')!
  expect(select.props('modelValue')).toBe('Regal A')
  expect((select.props('items') as { label: string }[]).map(item => item.label)).toEqual(['Regal A (2 Dosen)', 'Keller (0 Dosen)'])
  select.vm.$emit('update:modelValue', 'Keller')
  wrapper.findComponent({ name: 'UInputNumber' }).vm.$emit('update:modelValue', 3)
  await flushPromises()

  document.body.querySelector('#inventory-receipt')!.dispatchEvent(new Event('submit'))
  await flushPromises()
  expect(calls().filter(call => call.url === '/maintenance/inventory/i1/receipt').at(-1)!.options.body).toEqual({ quantity: 3, location: 'Keller' })
})

it ('Names the only storage location a receipt goes into', async () => {
  await mountReceipt(politur)
  expect(document.body.querySelector('[data-receipt-location]')!.textContent).toContain('Will be stored in: Regal A')
})
