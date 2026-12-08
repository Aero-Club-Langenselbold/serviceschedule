import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { beforeEach, expect, it, vi } from 'vitest'
import InventoryForm from '~/components/maintenance/inventory-form.vue'
import { NO_SELECTION } from '~/composables/useMaintenance'
import type { AircraftTypeOption, InventoryItem, InventoryKind } from '~/types/maintenance'

const calls = () => (globalThis as any).__apiCalls as { url: string, options: any }[]
const lastCall = (url: string) => calls().filter(call => call.url === url).at(-1)

const aircraftTypes: AircraftTypeOption[] = [{ category: 'AIRCRAFT', type: 'ASK 21' }, { category: 'OTHER', type: 'Winde' }]

const grease: InventoryItem = {
  id: 'i6', name: 'Seilfett', kind: 'CONSUMABLE', location: null, counting: 'LEVEL', quantity: 2, minQuantity: null, unit: null,
  comment: null, category: 'OTHER', aircraftTypes: ['Winde'], status: 'OK', compatibleItemIds: ['i7']
}
const pin: InventoryItem = { ...grease, id: 'i7', name: 'Sicherungsstift', kind: 'SPARE_PART', counting: 'COUNT', compatibleItemIds: ['i6'] }
const shackle: InventoryItem = { ...grease, id: 'i8', name: 'Schäkel', kind: 'SPARE_PART', counting: 'COUNT', compatibleItemIds: [] }

const mountForm = async (props: { item?: InventoryItem | null, kind?: InventoryKind, items?: InventoryItem[] } = {}) => {
  const wrapper = await mountSuspended(InventoryForm, { props: { open: true, aircraftTypes, ...props } })
  await vi.waitFor(() => expect(document.body.querySelector('#inventory-form')).not.toBeNull())
  await flushPromises()
  return wrapper
}
const categorySelect = (wrapper: Awaited<ReturnType<typeof mountForm>>) =>
  wrapper.findAllComponents({ name: 'USelect' }).find(select => select.vm.$attrs['data-testid'] === 'inventory-category')!
const typeSelect = (wrapper: Awaited<ReturnType<typeof mountForm>>) =>
  wrapper.findAllComponents({ name: 'USelectMenu' }).find(select => select.vm.$attrs['data-testid'] === 'inventory-types')
const setName = (value: string) => {
  const input = document.body.querySelector('#inventory-form input') as HTMLInputElement
  input.value = value
  input.dispatchEvent(new Event('input'))
}
const submit = async () => {
  document.body.querySelector('#inventory-form')!.dispatchEvent(new Event('submit'))
  await flushPromises()
}

// a modal of the test before stays in the body
beforeEach(() => {
  document.body.innerHTML = ''
})

it ('Saves a consumable for all equipment unless a category is chosen', async () => {
  const wrapper = await mountForm()
  const choices = (categorySelect(wrapper).props('items') as { value: string }[]).map(item => item.value)
  expect(choices).toEqual([NO_SELECTION, 'AIRCRAFT', 'VEHICLE', 'OTHER'])
  expect(categorySelect(wrapper).props('modelValue')).toBe(NO_SELECTION)
  // types only within a category
  expect(typeSelect(wrapper)).toBeUndefined()
  expect(document.body.textContent).toContain('Without a category the consumable fits every aircraft, vehicle and equipment.')

  setName('Reiniger')
  await submit()
  expect(lastCall('/maintenance/inventory')!.options.body).toMatchObject({ name: 'Reiniger', kind: 'CONSUMABLE', category: null, aircraftTypes: [] })
})

it ('Saves a consumable of a category with the types it fits', async () => {
  const wrapper = await mountForm()
  categorySelect(wrapper).vm.$emit('update:modelValue', 'OTHER')
  await flushPromises()
  // the suggestions are the types of the chosen category
  expect(typeSelect(wrapper)!.props('items')).toEqual(['Winde'])
  typeSelect(wrapper)!.vm.$emit('update:modelValue', ['Winde'])
  await flushPromises()

  setName('Seilfett')
  await submit()
  expect(lastCall('/maintenance/inventory')!.options.body).toMatchObject({ kind: 'CONSUMABLE', category: 'OTHER', aircraftTypes: ['Winde'] })
})

it ('Drops the types when the category of a consumable is taken away', async () => {
  const wrapper = await mountForm({ item: grease })
  expect(categorySelect(wrapper).props('modelValue')).toBe('OTHER')
  categorySelect(wrapper).vm.$emit('update:modelValue', NO_SELECTION)
  await flushPromises()
  await submit()
  expect(lastCall('/maintenance/inventory/i6')!.options.body).toMatchObject({ category: null, aircraftTypes: [] })
})

it ('Needs a category for spare parts', async () => {
  const wrapper = await mountForm({ kind: 'SPARE_PART' })
  const choices = (categorySelect(wrapper).props('items') as { value: string }[]).map(item => item.value)
  // no "all equipment" for spare parts, they start with aircraft
  expect(choices).toEqual(['AIRCRAFT', 'VEHICLE', 'OTHER'])
  expect(categorySelect(wrapper).props('modelValue')).toBe('AIRCRAFT')

  setName('Batterie')
  await submit()
  expect(lastCall('/maintenance/inventory')!.options.body).toMatchObject({ kind: 'SPARE_PART', category: 'AIRCRAFT' })
})

const compatibleSelect = (wrapper: Awaited<ReturnType<typeof mountForm>>) =>
  wrapper.findAllComponents({ name: 'USelectMenu' }).find(select => select.vm.$attrs['data-testid'] === 'inventory-compatible')!

it ('Links compound material the item works with, never the item itself', async () => {
  const wrapper = await mountForm({ item: grease, items: [grease, pin, shackle] })
  // the links of the item, also those set in the other item
  expect(compatibleSelect(wrapper).props('modelValue')).toEqual(['i7'])
  expect((compatibleSelect(wrapper).props('items') as { value: string }[]).map(item => item.value)).toEqual(['i7', 'i8'])

  compatibleSelect(wrapper).vm.$emit('update:modelValue', ['i7', 'i8'])
  await flushPromises()
  await submit()
  expect(lastCall('/maintenance/inventory/i6')!.options).toMatchObject({ method: 'PUT', body: { compatibleItemIds: ['i7', 'i8'] } })
})

it ('Starts a new item without compound material', async () => {
  await mountForm({ items: [grease, pin] })
  setName('Mutter M8')
  await submit()
  expect(lastCall('/maintenance/inventory')!.options.body).toMatchObject({ name: 'Mutter M8', compatibleItemIds: [] })
})
