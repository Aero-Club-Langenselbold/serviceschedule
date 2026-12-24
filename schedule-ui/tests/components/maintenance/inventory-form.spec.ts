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
  id: 'i6', name: 'Seilfett', kind: 'CONSUMABLE', stocks: [], counting: 'LEVEL', quantity: 2, minQuantity: null, unit: null,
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
  expect(document.body.textContent).toContain('Without a kind of equipment the consumable fits every aircraft, vehicle and equipment.')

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

it ('Takes the stock as a typed value without steppers', async () => {
  const wrapper = await mountForm({ item: pin })
  const stock = wrapper.findAllComponents({ name: 'UInputNumber' }).find(input => input.vm.$attrs['data-testid'] === 'inventory-quantity')!
  expect(stock.props('increment')).toBe(false)
  expect(stock.props('decrement')).toBe(false)
})

it ('Saves the master data and checks phone and website', async () => {
  await mountForm({ item: { ...pin, supplier: 'Meier', supplierPhone: null, supplierWebsite: null, articleNumber: null, price: 4.2 } })
  const input = (testId: string) => document.body.querySelector<HTMLInputElement>(`[data-testid="${testId}"] input, input[data-testid="${testId}"]`)!
  const type = async (testId: string, value: string) => {
    input(testId).value = value
    input(testId).dispatchEvent(new Event('input'))
    await flushPromises()
  }
  expect(input('inventory-supplier').value).toBe('Meier')
  const save = () => document.body.querySelector<HTMLButtonElement>('button[form="inventory-form"]')!

  await type('inventory-website', 'keine website')
  expect(document.body.textContent).toContain('Not a valid website address.')
  expect(save().disabled).toBe(true)
  await type('inventory-website', 'www.meier.de')
  // no browser URL check, it would refuse an address without http(s):// before the form is sent
  expect(input('inventory-website').type).toBe('text')
  expect(input('inventory-website').checkValidity()).toBe(true)
  await type('inventory-phone', 'call me')
  expect(document.body.textContent).toContain('Only digits')
  expect(save().disabled).toBe(true)
  await type('inventory-phone', '06184 1234')
  await type('inventory-article-number', ' P-7 ')
  expect(save().disabled).toBe(false)

  await submit()
  expect(lastCall('/maintenance/inventory/i7')!.options.body).toMatchObject({
    supplier: 'Meier', supplierPhone: '06184 1234', supplierWebsite: 'www.meier.de', articleNumber: 'P-7', price: 4.2
  })
})

it ('Keeps a stock per storage location that adds up to the total', async () => {
  await mountForm({ item: { ...pin, quantity: 5, unit: 'Stk.', stocks: [] } })
  const rows = () => [...document.body.querySelectorAll('[data-stock-row]')]
  const click = async (selector: string, index = 0) => {
    document.body.querySelectorAll<HTMLButtonElement>(selector)[index]!.click()
    await flushPromises()
  }
  const typeIn = async (input: HTMLInputElement, value: string) => {
    input.value = value
    input.dispatchEvent(new Event('input'))
    await flushPromises()
  }

  // the first location takes over the stock kept without location
  await click('[data-add-location]')
  expect(rows()).toHaveLength(1)
  expect(document.body.querySelector('[data-testid="inventory-quantity"]')).toBeNull()
  expect(document.body.querySelector('[data-stock-total]')!.textContent).toContain('Total stock: 5 Stk.')
  // a location needs a name, and each name once
  expect(document.body.textContent).toContain('Every storage location needs a name.')
  await typeIn(rows()[0]!.querySelector('input')!, 'Regal A')
  await click('[data-add-location]')
  await typeIn(rows()[1]!.querySelector('input')!, 'regal a')
  expect(document.body.textContent).toContain('Each storage location may appear only once.')
  expect(document.body.querySelector<HTMLButtonElement>('button[form="inventory-form"]')!.disabled).toBe(true)
  await typeIn(rows()[1]!.querySelector('input')!, 'Keller')
  expect(document.body.querySelector<HTMLButtonElement>('button[form="inventory-form"]')!.disabled).toBe(false)

  await submit()
  expect(lastCall('/maintenance/inventory/i7')!.options.body).toMatchObject({
    quantity: 5, stocks: [{ location: 'Regal A', quantity: 5 }, { location: 'Keller', quantity: 0 }]
  })
})

it ('Gives the stock back to the item when the last location is removed', async () => {
  await mountForm({ item: { ...pin, quantity: 4, stocks: [{ location: 'Regal A', quantity: 4 }] } })
  document.body.querySelector<HTMLButtonElement>('[data-remove-location]')!.click()
  await flushPromises()
  expect(document.body.querySelector('[data-stock-row]')).toBeNull()
  await submit()
  expect(lastCall('/maintenance/inventory/i7')!.options.body).toMatchObject({ quantity: 4, stocks: [] })
})

it ('Lists only the names of the locations of a fill level', async () => {
  await mountForm({ item: { ...grease, stocks: [{ location: 'Winde', quantity: 0 }] } })
  expect(document.body.querySelectorAll('[data-stock-row]')).toHaveLength(1)
  expect(document.body.querySelector('[data-stock-quantity]')).toBeNull()
  expect(document.body.querySelector('[data-stock-total]')).toBeNull()
  await submit()
  expect(lastCall('/maintenance/inventory/i6')!.options.body).toMatchObject({ quantity: 2, stocks: [{ location: 'Winde', quantity: 0 }] })
})

const photoPicker = (wrapper: Awaited<ReturnType<typeof mountForm>>) =>
  wrapper.findAllComponents({ name: 'PhotoPicker' }).find(picker => picker.vm.$attrs['data-choose-inventory-photo'] !== undefined)!

it ('Uploads a chosen photo after saving the item', async () => {
  const wrapper = await mountForm({ item: grease })
  expect(document.body.querySelector('[data-inventory-photo]')).toBeNull()
  photoPicker(wrapper).vm.$emit('files', [new File(['jpeg'], 'fett.jpg', { type: 'image/jpeg' })])
  await flushPromises()
  // shown before it is uploaded
  expect(document.body.querySelector('[data-inventory-photo="new"]')).not.toBeNull()
  expect(lastCall('/maintenance/inventory/i6/photo')).toBeUndefined()

  await submit()
  const upload = lastCall('/maintenance/inventory/i6/photo')!
  expect(upload.options.method).toBe('PUT')
  expect((upload.options.body as FormData).get('file')).toBeInstanceOf(File)
  expect((wrapper.emitted('saved')!.at(-1)![0] as InventoryItem).photoId).toBe('iph-new')
})

it ('Removes the stored photo with saving', async () => {
  const wrapper = await mountForm({ item: { ...grease, photoId: 'iph-old' } })
  expect(document.body.querySelector('[data-inventory-photo="iph-old"]')).not.toBeNull()
  ;(document.body.querySelector('[data-remove-inventory-photo]') as HTMLButtonElement).click()
  await flushPromises()
  expect(document.body.querySelector('[data-inventory-photo]')).toBeNull()

  await submit()
  expect(lastCall('/maintenance/inventory/i6/photo')!.options.method).toBe('DELETE')
  expect((wrapper.emitted('saved')!.at(-1)![0] as InventoryItem).photoId).toBeNull()
})

it ('Offers the compound material with the small photos', async () => {
  const wrapper = await mountForm({ item: grease, items: [grease, pin, { ...shackle, photoId: 'iph8' }] })
  const select = wrapper.findAllComponents({ name: 'USelectMenu' }).find(menu => menu.vm.$attrs['data-testid'] === 'inventory-compatible')!
  expect(select.props('items')).toEqual([
    expect.objectContaining({ value: 'i7', photoId: null }),
    expect.objectContaining({ value: 'i8', photoId: 'iph8' })
  ])
})
