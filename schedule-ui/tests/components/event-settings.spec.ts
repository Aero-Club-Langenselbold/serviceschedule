import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { afterEach, expect, it, vi } from 'vitest'
import EventTypes from '~/components/settings/event-types.vue'
import Settings from '~/pages/settings.vue'
import { activityCalls, forgetEvents } from '../support-events'

afterEach(forgetEvents)

it('adds, orders and removes the types of activities', async () => {
  const form = await mountSuspended(EventTypes)
  await flushPromises()
  const names = () => form.findAll<HTMLInputElement>('input[data-event-type-name]')
  const save = form.find('[data-save-event-types]')
  expect(names().map(input => input.element.value)).toEqual(['Camp', 'Party'])
  await form.findAll('[data-move-down]')[0]!.trigger('click')
  await form.find('[data-add-event-type]').trigger('click')
  expect(save.attributes('disabled')).toBeDefined()
  await names()[2]!.setValue(' camp ')
  expect(form.text()).toContain('Every name can only be there once')
  expect(save.attributes('disabled')).toBeDefined()
  await names()[2]!.setValue(' Fly-in ')
  await form.findAll('[data-remove-event-type]')[0]!.trigger('click')
  await form.find('form').trigger('submit')
  await flushPromises()
  expect(activityCalls()).toEqual([{ method: 'PUT', url: '/events/types', body: { types: [{ id: 'type-camp', name: 'Camp' }, { id: null, name: 'Fly-in' }] } }])
})

it('keeps activities unless the club wants them deleted, and says for how long', async () => {
  await useUserStore().login({ username: 'testadmin', password: 'x' })
  const page = await mountSuspended(Settings, { route: '/settings?tab=events&section=eventData', global: { stubs: { ConfirmationDialog: true } } })
  await vi.waitFor(() => expect(page.find('[data-activity-deletes]').exists()).toBe(true))
  await flushPromises()
  expect(page.findAll('[data-settings-section]').map(button => button.attributes('data-settings-section'))).toContain('eventTypes')
  expect(page.find('[data-activity-retention-days]').exists()).toBe(false)
  await page.find('[data-activity-deletes]').trigger('click')
  await vi.waitFor(() => expect(page.find('[data-activity-retention-days]').exists()).toBe(true))
  const days = page.find('input[data-activity-retention-days]')
  expect((days.element as HTMLInputElement).value).toBe('730')
  await days.setValue('0')
  expect(page.find('[data-save-event-settings]').attributes('disabled')).toBeDefined()
})
