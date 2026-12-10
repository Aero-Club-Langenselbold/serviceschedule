import { mountSuspended } from '@nuxt/test-utils/runtime'
import { beforeEach, expect, it, vi } from 'vitest'
import Statistics from '~/pages/statistics/index.vue'

const calls = () => ((globalThis as any).__apiCalls ??= []) as { url: string, options: any }[]
const statisticsCalls = () => calls().filter(call => call.url.startsWith('/statistics/'))
const endpoints = () => statisticsCalls().map(call => call.url.split('?')[0])
const params = (endpoint: string) => new URLSearchParams(statisticsCalls().filter(call => call.url.startsWith(`/statistics/${endpoint}?`)).at(-1)!.url.split('?')[1])
const year = new Date().getFullYear()

const mountAs = async (username: string, route = '/statistics') => {
  await useUserStore().login({ username, password: 'howwouldiknow' })
  const page = await mountSuspended(Statistics, { route })
  await vi.waitFor(() => expect(page.find('[data-statistics-section]').exists()).toBe(true))
  await vi.waitFor(() => expect(page.find('[data-statistics-tile]').exists()).toBe(true))
  return page
}

// the area tabs, not the scope switch of the service plans
const tabs = (page: Awaited<ReturnType<typeof mountAs>>) => page.findAll('[role="tab"]').filter(tab => !tab.element.closest('[data-schedule-scope]')).map(tab => tab.text())
const tile = (page: Awaited<ReturnType<typeof mountAs>>, id: string) => page.find(`[data-statistics-tile="${id}"]`).text()
const chartSeries = (page: Awaited<ReturnType<typeof mountAs>>, card: string) =>
  JSON.parse(page.find(`[data-statistics-card="${card}"] [data-chart]`).attributes('data-chart-data')!) as { labels: string[], datasets: { label: string, data: number[] }[] }

beforeEach(() => { calls().length = 0 })

it ('Shows every area to administrators and starts with the operations of the current year', async () => {
  const page = await mountAs('testadmin')

  expect(tabs(page)).toEqual(['Operations', 'Maintenance', 'Defects & inventory', 'Alarm system', 'Service plans'])
  await vi.waitFor(() => expect(page.find('[data-statistics-section="checklists"] [data-statistics-tile]').exists()).toBe(true))
  expect(endpoints().sort()).toEqual(['/statistics/checklists', '/statistics/winch'])
  expect(params('winch').get('from')).toBe(`${year}-01-01`)
  expect(params('winch').get('to')).toBe(`${year}-12-31`)

  // winch book
  expect(tile(page, 'winch-days')).toContain('3')
  expect(tile(page, 'winch-launches')).toContain('40')
  expect(tile(page, 'winch-incidents')).toContain('3')
  expect(tile(page, 'winch-rate')).toContain('7.5')
  const ropes = page.find('[data-statistics-card="winch-ropes"]').text()
  expect(ropes).toContain('Seil 1')
  expect(ropes).toContain('Seil 2 (inactive)')
  expect(ropes).toContain('Seil 1 (retired on 02/14/2026)')
  // the retired ropes with their totals as kept at the retirement
  const retired = page.find('[data-statistics-card="winch-retired-ropes"]').text()
  expect(retired).toContain('04/05/2025 – 02/14/2026')
  expect(retired).toContain('812')
  expect(retired).toContain('Seilriss 6 · Schlaufe 2 · Gelöschte Art 1')
  expect(retired).toContain('Test, Tina: Verschlissen')
  const drivers = page.find('[data-statistics-card="winch-drivers"]').text()
  expect(drivers).toContain('Test, Tina')
  expect(drivers).toContain('Unknown user')
  expect(chartSeries(page, 'winch-launch-months').datasets[0]!.data).toEqual([10, 20, 10])

  // checklists
  expect(tile(page, 'checklists-completed')).toContain('4')
  expect(tile(page, 'checklists-completed')).toContain('of 5 started')
  expect(tile(page, 'checklists-approval-time')).toContain('2.5 h')
  expect(page.find('[data-statistics-card="checklist-not-ok"]').text()).toContain('Reifendruck prüfen')
  expect(chartSeries(page, 'checklist-months').datasets.map(set => set.label)).toEqual(['Start of operations', 'End of operations'])
})

it ('Filters the winch incidents by type without loading again', async () => {
  const page = await mountAs('testoperationsadmin')
  const loads = statisticsCalls().length

  await page.find('[data-incident-type="wt1"]').trigger('click')

  expect(tile(page, 'winch-incidents')).toContain('1')
  // the retired ropes follow the filter, a type deleted meanwhile always counts
  expect(page.find('[data-statistics-card="winch-retired-ropes"]').text()).toContain('Schlaufe 2 · Gelöschte Art 1')
  expect(page.find('[data-statistics-card="winch-retired-ropes"]').text()).not.toContain('Seilriss 6')
  expect(chartSeries(page, 'winch-incident-months').datasets.map(set => set.label)).toEqual(['Schlaufe'])
  expect(page.find('[data-incident-type="wt1"]').attributes('aria-pressed')).toBe('false')
  expect(statisticsCalls()).toHaveLength(loads)

  await page.find('[data-incident-type="wt1"]').trigger('click')
  expect(tile(page, 'winch-incidents')).toContain('3')
  expect(chartSeries(page, 'winch-incident-months').datasets.map(set => set.label)).toEqual(['Seilriss', 'Schlaufe'])
})

it ('Shows operations administrators the operations and the defects and inventory only', async () => {
  const page = await mountAs('testoperationsadmin')

  expect(tabs(page)).toEqual(['Operations', 'Defects & inventory'])
  expect(endpoints()).not.toContain('/statistics/maintenance')
  expect(endpoints()).not.toContain('/statistics/alarm')
  expect(endpoints()).not.toContain('/statistics/schedule')
})

it ('Shows maintenance administrators the maintenance and the defects and inventory', async () => {
  const page = await mountAs('testmaintenanceadmin')

  expect(tabs(page)).toEqual(['Maintenance', 'Defects & inventory'])
  expect(endpoints()).toEqual(['/statistics/maintenance'])
  expect(tile(page, 'maintenance-workshop-days')).toContain('22')
  expect(tile(page, 'maintenance-workshop-days')).toContain('2 workshop visits')
  expect(tile(page, 'maintenance-planned')).toContain('13.5 d')
  expect(tile(page, 'maintenance-actual')).toContain('7 d')
  expect(tile(page, 'maintenance-lead-time')).toContain('33.3 h')
  const visits = page.find('[data-statistics-card="maintenance-visits"]').text()
  expect(visits).toContain('running since')
  expect(page.find('[data-statistics-card="maintenance-visits"] a[href="/maintenance/a1?visit=s1"]').exists()).toBe(true)
  expect(page.find('[data-people-table="logbook"]').text()).toContain('Becker, Ben')
  expect(chartSeries(page, 'maintenance-workshop-months').datasets[0]!.data).toEqual([0, 0, 10])
})

it ('Shows the defect book and the inventory', async () => {
  const page = await mountAs('testmaintenanceadmin', '/statistics?tab=defects')
  await vi.waitFor(() => expect(page.find('[data-statistics-section="inventory"] [data-statistics-tile]').exists()).toBe(true))

  expect(tile(page, 'defects-reported')).toContain('3')
  expect(tile(page, 'defects-resolved')).toContain('1 rejected')
  expect(tile(page, 'defects-resolution')).toContain('2.5 d')
  expect(tile(page, 'defects-sign-off')).toContain('3 d')
  expect(page.find('[data-statistics-card="defect-priorities"]').text()).toContain('High')
  expect(page.find('[data-statistics-card="defect-open"]').text()).toContain('Open defects now (2)')
  expect(page.find('[data-open-defect="d1"]').attributes('href')).toBe('/maintenance/defects?defect=d1')
  expect(chartSeries(page, 'defect-open').datasets[0]!.data).toEqual([1, 0, 0, 1])

  expect(tile(page, 'inventory-EMPTY')).toContain('1')
  const shortages = page.find('[data-statistics-card="inventory-shortages"]').text()
  expect(shortages.indexOf('Schrauben')).toBeLessThan(shortages.indexOf('Öl'))
  expect(page.find('[data-statistics-card="inventory-consumption"]').text()).toContain('12 l')
  expect(page.find('[data-people-table="counters"]').text()).toContain('Test, Tina')
})

it ('Shows alarm administrators the alarm system only', async () => {
  const page = await mountAs('testalarmadmin')

  expect(tabs(page)).toEqual(['Alarm system'])
  expect(endpoints()).toEqual(['/statistics/alarm'])
  expect(tile(page, 'alarm-armings')).toContain('4')
  expect(tile(page, 'alarm-disarmings')).toContain('5')
  expect(tile(page, 'alarm-alarms')).toContain('faults: 2')
  expect(tile(page, 'alarm-armed-time')).toContain('46 h')
  expect(page.find('[data-cell="3-8"]').text()).toBe('3')
  expect(page.find('[data-cell="0-0"]').text()).toBe('')
  expect(page.find('[data-statistics-card="alarm-keys"]').text()).toContain('XXXXXF1234')
  expect(page.find('[data-statistics-card="alarm-zones"]').text()).toContain('Zone 3')
  expect(chartSeries(page, 'alarm-months').datasets.map(set => set.label)).toEqual(['Armed', 'Disarmed', 'Alarms', 'Key events'])
})

it ('Shows schedule administrators the services per participant and includes drafts on request', async () => {
  const page = await mountAs('testscheduleadmin')

  expect(tabs(page)).toEqual(['Service plans'])
  expect(params('schedule').get('publishedOnly')).toBe('true')
  expect(tile(page, 'schedule-entries')).toContain('5')
  expect(tile(page, 'schedule-missing')).toContain('1')
  const participants = page.find('[data-statistics-card="schedule-participants"]').text()
  expect(participants).toContain('Muster, Max')
  expect(participants).toContain('removed')
  expect(participants).toContain('+1')
  expect(participants).toContain('-1')
  // only participants with services are charted, one series per service
  const chart = chartSeries(page, 'schedule-participants-chart')
  expect(chart.labels).toEqual(['Test, Tina', 'Muster, Max'])
  expect(chart.datasets.map(set => set.label)).toEqual(['Flugleiter', 'Windenfahrer'])
  // every service column counts the services of that kind of the participant
  expect(chart.datasets.map(set => set.data)).toEqual([[2, 0], [0, 1]])
  const tina = page.findAll('[data-statistics-card="schedule-participants"] tbody tr')[0]!.findAll('td').map(cell => cell.text())
  expect(tina.slice(0, 4)).toEqual(['Test, Tina', '2', '0', '2'])
  expect(page.find('[data-statistics-card="schedule-months"]').exists()).toBe(false)
  expect(page.find('[data-statistics-card="schedule-weekdays"]').exists()).toBe(false)

  await page.find('button[role="switch"]').trigger('click')
  await vi.waitFor(() => expect(params('schedule').get('publishedOnly')).toBe('false'))
  await vi.waitFor(() => expect(page.find('[data-statistics-card="schedule-plans"]').text()).toContain('not published'))
})

it ('Evaluates a single plan over its whole range', async () => {
  const page = await mountAs('testscheduleadmin', '/statistics?tab=schedule&plan=pl1')

  expect(params('schedule').get('planId')).toBe('pl1')
  expect(page.find('[data-published-only]').exists()).toBe(false)
  await vi.waitFor(() => expect(page.find('[data-plan-range]').text()).toContain('2026'))
  const tina = page.findAll('[data-statistics-card="schedule-participants"] tbody tr')[0]!.findAll('td').map(cell => cell.text())
  expect(tina.slice(0, 4)).toEqual(['Test, Tina', '3', '1', '4'])
})

it ('Switches to a single plan and takes the newest one', async () => {
  const page = await mountAs('testscheduleadmin', '/statistics?tab=schedule')
  expect(params('schedule').get('planId')).toBeNull()

  const planTab = page.findAll('[data-schedule-scope] [role="tab"]').find(tab => tab.text() === 'Per service plan')!
  await planTab.trigger('mousedown', { button: 0 })
  await planTab.trigger('focus')
  await planTab.trigger('click')
  await vi.waitFor(() => expect(params('schedule').get('planId')).toBe('pl2'))
  await vi.waitFor(() => expect(useRouter().currentRoute.value.query.plan).toBe('pl2'))
})

it ('Takes tab and period from the URL and offers the custom period', async () => {
  const page = await mountAs('testadmin', '/statistics?tab=alarm&from=2025-03-01&to=2025-06-30')

  expect(endpoints()).toEqual(['/statistics/alarm'])
  expect(params('alarm').get('from')).toBe('2025-03-01')
  expect(params('alarm').get('to')).toBe('2025-06-30')
  expect(page.find('[data-period-from]').exists()).toBe(true)
  expect(page.find('[data-period-label]').text()).toContain('2025')

  await page.findAll('input[type="date"]')[0]!.setValue('2025-04-01')
  await page.find('[data-period-apply]').trigger('click')
  await vi.waitFor(() => expect(params('alarm').get('from')).toBe('2025-04-01'))
  expect(params('alarm').get('to')).toBe('2025-06-30')
})

it ('Ignores an invalid period in the URL', async () => {
  await mountAs('testalarmadmin', '/statistics?from=2025-06-30&to=2025-01-01')
  expect(params('alarm').get('from')).toBe(`${year}-01-01`)
})

it ('Reports statistics that could not be loaded', async () => {
  await useUserStore().login({ username: 'testalarmadmin', password: 'howwouldiknow' })
  const page = await mountSuspended(Statistics, { route: '/statistics?from=1999-01-01&to=1999-12-31' })
  await vi.waitFor(() => expect(page.text()).toContain('The statistics could not be loaded.'))
})
