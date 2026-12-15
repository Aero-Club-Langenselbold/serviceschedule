import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import List from '~/pages/plan/list.vue'

const calls = () => ((globalThis as any).__apiCalls ??= []) as { url: string, options: any }[]
const generated = () => calls().filter(call => call.url.startsWith('/plan/generate/'))

beforeEach(() => {
  calls().length = 0
})
afterEach(() => { delete (globalThis as any).__planClosed })

const mountList = async () => {
  await useUserStore().login({ username: 'testadmin', password: 'howwouldiknow' })
  const page = await mountSuspended(List, { route: '/plan/list', global: { stubs: { UTooltip: { template: '<slot />' } } } })
  await vi.waitFor(() => expect(page.text()).toContain('Winterplan'))
  return page
}

const generateButton = (page: Awaited<ReturnType<typeof mountList>>, name: string) =>
  page.findAll('article').find(card => card.text().includes(name))!.findAll('button').find(button => button.text() === 'Generate')!

// the modal is rendered into the body
const dialog = () => (document.body.querySelector('[data-generate-confirm]') ? document.body : null)
const dialogButton = (label: string) => label === 'Generate now'
  ? document.body.querySelector('button[data-generate-confirm-button]') as HTMLButtonElement
  : [...document.body.querySelectorAll('button')].find(button => button.textContent?.trim() === label) as HTMLButtonElement

it('asks before a plan is generated and generates nothing when cancelled', async () => {
  const page = await mountList()

  await generateButton(page, 'Winterplan').trigger('click')
  await vi.waitFor(() => expect(dialog()).not.toBeNull())
  expect(dialog()!.textContent).toContain('Generate the service plan?')
  expect(dialog()!.textContent).toContain('Service plan "Winterplan"')
  expect(dialog()!.textContent).toContain('Entries added or changed by hand are lost.')
  // not published yet: no warning about a new assignment
  expect(dialog()!.textContent).not.toContain('already published')
  expect(generated()).toHaveLength(0)

  dialogButton('Cancel').click()
  await vi.waitFor(() => expect(dialog()).toBeNull())
  await flushPromises()
  expect(generated()).toHaveLength(0)
})

it('generates the plan once it is confirmed', async () => {
  const page = await mountList()

  await generateButton(page, 'Winterplan').trigger('click')
  await vi.waitFor(() => expect(dialog()).not.toBeNull())
  dialogButton('Generate now').click()

  await vi.waitFor(() => expect(generated().map(call => call.url)).toEqual(['/plan/generate/p-open']))
  expect(generated()[0]!.options).toMatchObject({ method: 'POST' })
  await vi.waitFor(() => expect(page.text()).toContain('Service plan generated.'))
  await vi.waitFor(() => expect(dialog()).toBeNull())
})

it('warns that a published plan gets a new assignment', async () => {
  const page = await mountList()

  await generateButton(page, 'Herbstplan').trigger('click')
  await vi.waitFor(() => expect(dialog()).not.toBeNull())
  expect(dialog()!.textContent).toContain('Service plan "Herbstplan"')
  expect(dialog()!.textContent).toContain('This plan is already published. The members will then see a new assignment.')
  dialogButton('Cancel').click()
  await vi.waitFor(() => expect(dialog()).toBeNull())
})

it('closes a published plan after asking, then nothing changes it any more', async () => {
  const page = await mountList()
  const card = (name: string) => page.findAll('article').find(article => article.text().includes(name))!
  const labels = (name: string) => card(name).findAll('button').map(button => button.text())
  // only a generated plan can be closed
  expect(labels('Winterplan')).not.toContain('Close')

  await card('Herbstplan').findAll('button').find(button => button.text() === 'Close')!.trigger('click')
  await vi.waitFor(() => expect(document.body.querySelector('[data-close-confirm]')).not.toBeNull())
  expect(document.body.textContent).toContain('This cannot be undone.')
  expect(calls().some(call => call.url.startsWith('/plan/close/'))).toBe(false)
  ;(document.body.querySelector('button[data-close-confirm-button]') as HTMLButtonElement).click()

  await vi.waitFor(() => expect(card('Herbstplan').text()).toContain('Closed'))
  expect(calls().filter(call => call.url.startsWith('/plan/close/')).map(call => [call.url, call.options.method])).toEqual([['/plan/close/p-published', 'POST']])
  expect(page.text()).toContain('Service plan closed.')
  expect(labels('Herbstplan')).not.toContain('Generate')
  expect(labels('Herbstplan')).not.toContain('Delete')
  expect(labels('Herbstplan')).not.toContain('Close')
  expect(labels('Herbstplan')).toContain('PDF')
})
