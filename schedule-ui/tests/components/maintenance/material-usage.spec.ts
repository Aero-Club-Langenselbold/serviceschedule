import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { expect, it, vi } from 'vitest'
import MaterialUsage from '~/components/maintenance/material-usage.vue'
import type { MaterialUsage as Line } from '~/types/maintenance'

const line = (values: Partial<Line>): Line => ({
  id: 'm1', itemId: 'i1', name: 'Politur', unit: 'Dosen', counting: 'COUNT', quantity: 2, usedBy: { id: '1', name: 'testuser' },
  usedAt: '2026-11-20T10:00:00Z', editable: true, ...values
})

const mountUsage = async (materials: Line[], locked = false, aircraftType = 'ASK 21', aircraftCategory = 'AIRCRAFT') => {
  const send = vi.fn(async () => true)
  const wrapper = await mountSuspended(MaterialUsage, { props: { materials, aircraftType, aircraftCategory, locked, busy: false, send } })
  await flushPromises()
  return { wrapper, send }
}

it ('Lists the material with who recorded it and how much', async () => {
  const { wrapper } = await mountUsage([
    line({}),
    line({ id: 'm2', itemId: 'i2', name: 'Mehrzweckfett', unit: null, counting: 'LEVEL', quantity: null, editable: false }),
    line({ id: 'm3', itemId: null, name: 'Altes Teil', unit: 'Stk.', counting: null, quantity: 1, usedBy: null, editable: false })
  ])
  const lines = wrapper.findAll('[data-material]')
  expect(lines).toHaveLength(3)
  expect(lines[0]!.text()).toContain('testuser')
  expect(lines[0]!.find('[data-material-quantity]').exists()).toBe(true)
  expect(lines[0]!.find('[data-remove-material]').exists()).toBe(true)
  expect(lines[1]!.text()).toContain('Fill level, only noted')
  expect(lines[1]!.find('[data-remove-material]').exists()).toBe(false)
  expect(lines[2]!.text()).toContain('No longer in the inventory')
  expect(lines[2]!.text()).toContain('1 Stk.')
  expect(lines[2]!.text()).toContain('Unknown user')
})

it ('Removes a line through the parent', async () => {
  const { wrapper, send } = await mountUsage([line({})])
  await wrapper.find('[data-remove-material]').trigger('click')
  expect(send).toHaveBeenCalledWith('/materials/m1', 'DELETE', undefined)
})

it ('Saves a changed quantity only when it differs', async () => {
  const { wrapper, send } = await mountUsage([line({})])
  expect(wrapper.find('[data-save-material]').exists()).toBe(false)
  wrapper.findComponent({ name: 'UInputNumber' }).vm.$emit('update:modelValue', 5)
  await flushPromises()
  await vi.waitFor(() => expect(wrapper.find('[data-save-material]').exists()).toBe(true))
  await wrapper.find('[data-save-material]').trigger('click')
  expect(send).toHaveBeenCalledWith('/materials/m1', 'PUT', { quantity: 5 })
})

it ('Offers the inventory items fitting the aircraft and adds one', async () => {
  const { wrapper, send } = await mountUsage([])
  expect(wrapper.text()).toContain('No material recorded yet')
  const choices = (wrapper.findComponent({ name: 'USelectMenu' }).props('items') as { label: string, value: string }[]).map(item => item.value)
  // spare parts for other types (i5 fits the LS 8 only) and consumables of the winch (i6) are not offered
  expect(choices).toEqual(['i1', 'i2', 'i3', 'i4'])
  // the small photo shows next to the name (Politur has one)
  expect(wrapper.findComponent({ name: 'USelectMenu' }).props('items')).toContainEqual(expect.objectContaining({ value: 'i1', photoId: 'iph1' }))

  const submit = wrapper.find('[data-add-material-submit]')
  expect(submit.attributes('disabled')).toBeDefined()
  wrapper.findComponent({ name: 'USelectMenu' }).vm.$emit('update:modelValue', 'i1')
  await flushPromises()
  expect(wrapper.text()).toContain('In stock: 2 Dosen')
  await wrapper.find('[data-add-material-form]').trigger('submit')
  await flushPromises()
  expect(send).toHaveBeenCalledWith('/materials', 'POST', { itemId: 'i1', quantity: 1 })
})

it ('Offers no spare parts of aircraft for other equipment', async () => {
  const { wrapper } = await mountUsage([], false, 'Winde', 'OTHER')
  const choices = (wrapper.findComponent({ name: 'USelectMenu' }).props('items') as { value: string }[]).map(item => item.value)
  // consumables without category fit everything, the spare parts (i3–i5) all belong to aircraft, the grease to the winch
  expect(choices).toEqual(['i1', 'i2', 'i6'])
})

it ('Sends no quantity for fill levels', async () => {
  const { wrapper, send } = await mountUsage([])
  wrapper.findComponent({ name: 'USelectMenu' }).vm.$emit('update:modelValue', 'i2')
  await flushPromises()
  expect(wrapper.find('[data-add-material-quantity]').exists()).toBe(false)
  await wrapper.find('[data-add-material-form]').trigger('submit')
  await flushPromises()
  expect(send).toHaveBeenCalledWith('/materials', 'POST', { itemId: 'i2', quantity: null })
})

it ('Shows no form on locked tasks and defects', async () => {
  const { wrapper } = await mountUsage([line({ editable: false })], true)
  expect(wrapper.find('[data-add-material-form]').exists()).toBe(false)
  expect(wrapper.find('[data-remove-material]').exists()).toBe(false)
})
