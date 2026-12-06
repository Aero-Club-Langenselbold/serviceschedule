import { mountSuspended } from '@nuxt/test-utils/runtime'
import { beforeEach, expect, it, vi } from 'vitest'
import List from '~/pages/members/list.vue'

const calls = () => ((globalThis as any).__apiCalls ??= []) as { url: string, options: any }[]

beforeEach(() => {
  calls().length = 0
  localStorage.removeItem('members.hiddenStatuses')
})

const mountList = async (username = 'testmemberadmin') => {
  await useUserStore().login({ username, password: 'howwouldiknow' })
  const page = await mountSuspended(List, { route: '/members/list' })
  await vi.waitFor(() => expect(page.text()).toContain('donald@test.de'))
  return page
}

const rowOf = (page: Awaited<ReturnType<typeof mountList>>, email: string) => page.findAll('tbody tr').find(row => row.text().includes(email))!

it ('Is the member list with the member status and the part in the service plans', async () => {
  const page = await mountList()

  expect(page.text()).toContain('Member list')
  expect(page.text()).toContain('Member status')
  expect(rowOf(page, 'donald@test.de').text()).toContain('Aktiv')
  // the default of the status, overridden for Daisy, Gerd without service is not on the plans
  expect(rowOf(page, 'donald@test.de').find('[data-schedule-state]').attributes('data-schedule-state')).toBe('AVAILABLE')
  expect(rowOf(page, 'donald@test.de').text()).not.toContain('overridden')
  expect(rowOf(page, 'daisy@test.de').text()).toContain('I can')
  expect(rowOf(page, 'daisy@test.de').text()).toContain('overridden')
  expect(rowOf(page, 'gerd@test.de').find('[data-schedule-state]').attributes('data-schedule-state')).toBe('none')
  expect(rowOf(page, 'gerd@test.de').text()).toContain('not on the plans')
  // the known statuses are suggested while editing
  expect(page.findAll('datalist option').map(option => option.attributes('value'))).toEqual(['Aktiv', 'Passiv', 'Fördernd', 'Ehrenmitglied'])
})

it ('Edits the member status and the override of the default answer', async () => {
  const page = await mountList()
  await rowOf(page, 'donald@test.de').find('button[aria-label="Edit"]').trigger('click')
  await vi.waitFor(() => expect(page.find('[data-member-status-input]').exists()).toBe(true))

  // the select offers the default of the edited status
  expect(page.find('[data-availability-override]').text()).toContain('Default of the status (I can)')
  await page.find('[data-member-status-input]').setValue('Passiv')
  await vi.waitFor(() => expect(page.find('[data-availability-override]').text()).toContain('Default of the status (I cannot)'))

  // the row shows inputs now: the only save button of the table
  await page.find('tbody button[aria-label="Save"]').trigger('click')

  await vi.waitFor(() => expect(calls().some(call => call.url === '/participant/save')).toBe(true))
  const saved = calls().find(call => call.url === '/participant/save')!.options.body
  expect(saved).toMatchObject({ id: 'p1', memberStatus: 'Passiv', availabilityOverride: null })
})

it ('Links adding and importing members', async () => {
  const page = await mountList()
  expect(page.find('a[href="/members/add"]').exists()).toBe(true)
  expect(page.find('a[href="/members/import"]').exists()).toBe(true)
})

it ('Hides the members of the chosen statuses and keeps the choice on the device', async () => {
  const page = await mountList()
  const select = page.findComponent({ name: 'USelectMenu' })
  expect(select.exists()).toBe(true)
  // every known status and "no status" can be hidden
  expect((select.props('items') as { value: string }[]).map(item => item.value)).toEqual(['Aktiv', 'Passiv', 'Fördernd', 'Ehrenmitglied', '__none__'])

  select.vm.$emit('update:modelValue', ['Fördernd', '__none__'])
  await vi.waitFor(() => expect(page.text()).not.toContain('gerd@test.de'))
  expect(page.text()).toContain('donald@test.de')
  const request = calls().filter(call => call.url.startsWith('/participant/page')).at(-1)!.url
  expect(request).toContain('hideStatus=F%C3%B6rdernd')
  expect(request).toContain('hideNoStatus=true')
  expect(request).toContain('page=0')
  expect(JSON.parse(localStorage.getItem('members.hiddenStatuses')!)).toEqual(['Fördernd', '__none__'])

  // the next visit starts with the stored choice
  calls().length = 0
  const again = await mountSuspended(List, { route: '/members/list' })
  await vi.waitFor(() => expect(again.text()).toContain('donald@test.de'))
  expect(again.text()).not.toContain('gerd@test.de')
  expect(calls().find(call => call.url.startsWith('/participant/page'))!.url).toContain('hideStatus=F%C3%B6rdernd')
})

it ('Ignores a broken stored choice', async () => {
  localStorage.setItem('members.hiddenStatuses', '{kaputt')
  const page = await mountList()
  expect(page.text()).toContain('gerd@test.de')
  expect(calls().find(call => call.url.startsWith('/participant/page'))!.url).not.toContain('hideStatus')
})

it ('Links the winch training for member administrators, not for schedule administrators', async () => {
  const page = await mountList()
  expect(page.find('[data-winch-training-link]').attributes('href')).toBe('/winch-training')
  const scheduleAdmin = await mountList('testscheduleadmin')
  expect(scheduleAdmin.find('[data-winch-training-link]').exists()).toBe(false)
})
