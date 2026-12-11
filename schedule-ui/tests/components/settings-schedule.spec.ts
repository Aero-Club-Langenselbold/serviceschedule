import { mountSuspended } from '@nuxt/test-utils/runtime'
import { beforeEach, expect, it, vi } from 'vitest'
import ScheduleSettings from '~/components/settings/schedule.vue'
import AdminSettings from '~/components/settings/admin.vue'

const calls = () => ((globalThis as any).__apiCalls ??= []) as { url: string, options: any }[]
const lastCall = (url: string) => calls().filter(call => call.url === url).at(-1)

beforeEach(() => { calls().length = 0 })

const mountSchedule = async () => {
  await useUserStore().login({ username: 'testscheduleadmin', password: 'howwouldiknow' })
  const component = await mountSuspended(ScheduleSettings)
  await vi.waitFor(() => expect(component.find('[data-setting="min_participation_count"]').exists()).toBe(true))
  return component
}

it ('Shows country, state and the minimum number of available days', async () => {
  const component = await mountSchedule()
  expect(component.text()).toContain('Country')
  await vi.waitFor(() => expect(component.text()).toContain('State'))
  expect(component.text()).toContain('Minimum number of available days')
  expect((component.find('[data-setting="min_participation_count"]').element as HTMLInputElement).value).toBe('4')
  expect(component.text()).not.toContain('Security question')
})

it ('Saves the minimum number of days and the state', async () => {
  const component = await mountSchedule()
  await component.find('[data-setting="min_participation_count"]').setValue('6')
  await component.find('form').trigger('submit')
  await vi.waitFor(() => expect(component.text()).toContain('Settings saved successfully'))
  expect(lastCall('/settings/schedule')!.options).toMatchObject({ method: 'PUT', body: [{ settingKey: 'min_participation_count', settingValue: '6' },
    { settingKey: 'default_min_assignments', settingValue: '2' }, { settingKey: 'default_max_assignments', settingValue: '5' }] })
  expect(lastCall('/settings/selected-state')!.options).toMatchObject({ method: 'POST', body: { country: { id: 'de' }, state: { id: 'he' } } })
})

it ('Explains an invalid minimum number of days', async () => {
  const component = await mountSchedule()
  await component.find('[data-setting="min_participation_count"]').setValue('viele')
  await component.find('form').trigger('submit')
  await vi.waitFor(() => expect(component.text()).toContain('a number from 0 to 999'))
  expect(calls().some(call => call.url === '/settings/selected-state' && call.options.method === 'POST')).toBe(false)
})

it ('Shows and saves the default range of services per plan, an empty maximum is no limit', async () => {
  const component = await mountSchedule()
  expect(component.text()).toContain('Default: at least services per service plan')
  expect(component.text()).toContain('Default: at most services per service plan')
  expect(component.text()).toContain('Empty = no limit')
  expect((component.find('[data-setting="default_min_assignments"]').element as HTMLInputElement).value).toBe('2')
  expect((component.find('[data-setting="default_max_assignments"]').element as HTMLInputElement).value).toBe('5')

  await component.find('[data-setting="default_min_assignments"]').setValue('3')
  await component.find('[data-setting="default_max_assignments"]').setValue('')
  await component.find('form').trigger('submit')
  await vi.waitFor(() => expect(component.text()).toContain('Settings saved successfully'))
  expect(lastCall('/settings/schedule')!.options.body).toEqual([{ settingKey: 'min_participation_count', settingValue: '4' },
    { settingKey: 'default_min_assignments', settingValue: '3' }, { settingKey: 'default_max_assignments', settingValue: '' }])
})

it ('Refuses a default minimum above the maximum without asking the server', async () => {
  const component = await mountSchedule()
  await component.find('[data-setting="default_min_assignments"]').setValue('6')
  await component.find('form').trigger('submit')
  await vi.waitFor(() => expect(component.text()).toContain('the minimum not above the maximum'))
  expect(calls().some(call => call.url === '/settings/schedule' && call.options.method === 'PUT')).toBe(false)

  await component.find('[data-setting="default_min_assignments"]').setValue('100')
  await component.find('[data-setting="default_max_assignments"]').setValue('')
  await component.find('form').trigger('submit')
  expect(calls().some(call => call.url === '/settings/schedule' && call.options.method === 'PUT')).toBe(false)
})

it ('Leaves the administration with the other common settings', async () => {
  await useUserStore().login({ username: 'testadmin', password: 'howwouldiknow' })
  const component = await mountSuspended(AdminSettings)
  await vi.waitFor(() => expect(component.find('[data-setting="alarm_password"]').exists()).toBe(true))
  expect(component.find('[data-setting="min_participation_count"]').exists()).toBe(false)
  expect(component.text()).not.toContain('Country')

  await component.find('[data-setting="alarm_password"]').setValue('neu')
  await component.find('form').trigger('submit')
  await vi.waitFor(() => expect(component.text()).toContain('Settings saved successfully'))
  expect(lastCall('/settings/common-settings')!.options.body).toMatchObject([{ settingKey: 'alarm_password', settingValue: 'neu' }])
})
