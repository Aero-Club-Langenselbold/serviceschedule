import { mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import Availabilities from '~/pages/plan/availabilities/[id].vue'

const calls = () => ((globalThis as any).__apiCalls ??= []) as { url: string, options: any }[]

beforeEach(() => { calls().length = 0 })
afterEach(() => { delete (globalThis as any).__matrixEmpty; delete (globalThis as any).__planClosed })

const mountMatrix = async () => {
  await useUserStore().login({ username: 'testscheduleadmin', password: 'howwouldiknow' })
  const page = await mountSuspended(Availabilities, { route: '/plan/availabilities/plan1' })
  await vi.waitFor(() => expect(page.find('[data-cell]').exists()).toBe(true))
  return page
}

// the attribute lands on the checkbox button or on its wrapper
const checkbox = (page: Awaited<ReturnType<typeof mountMatrix>>, selector: string) => {
  const element = page.find(selector)
  return element.element.tagName === 'BUTTON' ? element : element.find('button')
}

const cells = (page: Awaited<ReturnType<typeof mountMatrix>>, memberId: string) =>
  page.findAll(`[data-cell^="${memberId}:"]`).map(cell => cell.attributes('data-cell')!.split(':')[1])

it ('Loads the plan in one compact request and shows the members on the plans', async () => {
  const page = await mountMatrix()

  expect(calls().filter(call => call.url.startsWith('/plan/availabilities/')).map(call => call.url)).toEqual(['/plan/availabilities/plan1'])
  expect(calls().some(call => call.url === '/participant/list' || call.url.startsWith('/plan/participantAvailability/fetch'))).toBe(false)
  expect(page.findAll('[data-member-column]').map(column => column.attributes('data-member-column'))).toEqual(['pa', 'pb', 'pc'])
  // Anna answered: available on the first date, a wish on the second; the others show their default answer
  expect(cells(page, 'pa')).toEqual(['yes', 'please'])
  expect(cells(page, 'pb')).toEqual(['yes', 'yes'])
  expect(cells(page, 'pc')).toEqual(['no', 'no'])
})

it ('Shows only the members of the chosen services', async () => {
  const page = await mountMatrix()
  await checkbox(page, '[data-service-filter="svc2"]').trigger('click')

  await vi.waitFor(() => expect(page.findAll('[data-member-column]').map(column => column.attributes('data-member-column'))).toEqual(['pa', 'pb']))
  expect(checkbox(page, '[data-select-all]').attributes('aria-checked')).toBe('false')
})

it ('Saves the answers of the members changed and of those who answered', async () => {
  const page = await mountMatrix()
  // Clara: no → please → yes on the first date
  await page.find('[data-cell="pc:no"]').trigger('click')
  await page.find('[data-cell="pc:please"]').trigger('click')

  const save = page.findAll('button').find(button => button.text().includes('Save'))!
  await save.trigger('click')

  await vi.waitFor(() => expect(calls().some(call => call.url === '/plan/participantAvailability/save/plan1')).toBe(true))
  const body = calls().find(call => call.url === '/plan/participantAvailability/save/plan1')!.options.body
  expect(body.map((entry: any) => [entry.participant.id, entry.requestedService?.id ?? null])).toEqual([
    ['pa', null], ['pa', 'svc1'], ['pc', null]
  ])
  // Ben neither answered nor was changed: nothing is saved for him
  expect(body.some((entry: any) => entry.participant.id === 'pb')).toBe(false)
})

it ('Explains an empty matrix', async () => {
  (globalThis as any).__matrixEmpty = true
  await useUserStore().login({ username: 'testscheduleadmin', password: 'howwouldiknow' })
  const page = await mountSuspended(Availabilities, { route: '/plan/availabilities/plan1' })
  await vi.waitFor(() => expect(page.find('[data-matrix-empty]').exists()).toBe(true))
  expect(page.text()).toContain('members need at least one service')
})

it ('Only shows the answers of a closed plan', async () => {
  (globalThis as any).__planClosed = true
  const page = await mountMatrix()

  expect(page.find('[data-plan-closed]').exists()).toBe(true)
  expect(page.findAll('button').some(button => button.text().includes('Save'))).toBe(false)
  await page.find('[data-cell="pc:no"]').trigger('click')
  expect(cells(page, 'pc')).toEqual(['no', 'no'])
})
