import { mountSuspended } from '@nuxt/test-utils/runtime'
import { expect, it, vi } from 'vitest'
import WinchDayPage from '~/pages/maintenance/winch/days/[date].vue'

const stubs = { ConfirmationDialog: true }

const mountDay = async (date: string, username = 'testuser') => {
  await useUserStore().login({ username, password: 'howwouldiknow' })
  return mountSuspended(WinchDayPage, { route: `/maintenance/winch/days/${date}`, global: { stubs } })
}

it ('Shows an earlier day read only', async () => {
  const page = await mountDay('2026-11-20')
  await vi.waitFor(() => expect(page.find('[data-winch-header]').exists()).toBe(true))
  expect(page.text()).toContain('Winch book of 11/20/2026')
  expect(page.find('[data-day-remark-text]').text()).toBe('Winde läuft rund')
  expect(page.find('[data-day-remark-input]').exists()).toBe(false)
  expect(page.find('[data-add-incident]').exists()).toBe(false)
  expect(page.find('[data-add-photo]').exists()).toBe(false)
  expect(page.findAll('[data-rope]')).toHaveLength(1)
  expect(page.find('[data-incident="wi1"]').text()).toContain('Seilriss')
  expect(page.find('confirmation-dialog-stub').exists()).toBe(false)
  // the students of that day, without changing them
  expect(page.find('[data-training-entry="wtr1"] [data-training-count]').text()).toBe('4 launches')
  expect(page.find('[data-add-training]').exists()).toBe(false)
  // the launches of that day without "+" or input
  const launches = page.find('[data-rope="r1"] [data-launches]')
  expect(launches.text()).toContain('Launches on this day')
  expect(launches.find('[data-launches-value]').text()).toBe('14')
  expect(launches.find('[data-launch-total]').text()).toBe('Total: 1514')
  expect(launches.find('[data-launches-input]').exists()).toBe(false)
  expect(launches.find('[data-count-launch]').exists()).toBe(false)
  // the rope was retired since: marked, and nobody retires it again
  expect(page.find('[data-rope="r1"] [data-retired]').text()).toBe('Retired on 12/01/2026')
  expect(page.find('[data-retire-rope]').exists()).toBe(false)
  // the day is an entry in the logbook of the winch, which lists the earlier days
  expect(page.find('[data-logbook-entry]').attributes('href')).toBe('/maintenance/logbook?aircraft=w1&entry=lb-winch')
})

it ('Lets maintenance administrators correct the remarks of an earlier day', async () => {
  const page = await mountDay('2026-11-21', 'testmaintenanceadmin')
  await vi.waitFor(() => expect(page.find('[data-day-remark-input]').exists()).toBe(true))
  expect(page.find('[data-add-incident]').exists()).toBe(false)
  expect(page.find('[data-rope="r1"] confirmation-dialog-stub').exists()).toBe(true)
})

it ('Lets maintenance administrators correct the launches of an earlier day, without "+"', async () => {
  ;((globalThis as any).__apiCalls ??= []).length = 0
  const page = await mountDay('2026-11-21', 'testmaintenanceadmin')
  await vi.waitFor(() => expect(page.find('[data-rope="r1"] [data-launches-input]').exists()).toBe(true))
  expect(page.find('[data-count-launch]').exists()).toBe(false)
  await page.find('[data-rope="r1"] [data-launches-input]').setValue('12')
  await page.find('[data-rope="r1"] [data-launches-form]').trigger('submit')
  await vi.waitFor(() => expect(page.find('[data-rope="r1"] [data-launch-total]').text()).toBe('Total: 1512'))
  const call = ((globalThis as any).__apiCalls as { url: string, options: any }[]).find(entry => entry.url === '/maintenance/winch/days/2026-11-21/ropes/r1/launches')
  expect(call!.options).toMatchObject({ method: 'PUT', body: { launches: 12 } })
})

it ('Tells when there is no entry for a day', async () => {
  const page = await mountDay('2026-01-01')
  await vi.waitFor(() => expect(page.text()).toContain('There is no winch book entry for this day.'))
  expect((await mountDay('gestern')).text()).toContain('There is no winch book entry for this day.')
})
