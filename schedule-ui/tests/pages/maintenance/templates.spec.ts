import { mountSuspended } from '@nuxt/test-utils/runtime'
import { expect, it, vi } from 'vitest'
import Templates from '~/pages/maintenance/templates.vue'

it ('Lists the templates with the aircraft types they apply to', async () => {
  await useUserStore().login({ username: 'testmaintenanceadmin', password: 'howwouldiknow' })
  // The tooltip of the confirmation dialog needs the provider of UApp, which the test mount lacks.
  const page = await mountSuspended(Templates, { global: { stubs: { ConfirmationDialog: true } } })

  await vi.waitFor(() => expect(page.html()).toContain('Rumpf reinigen'))
  const applies = page.findAll('[data-testid="template-applies"]').map(item => item.text())
  expect(applies).toEqual(['Aircraft · all types', 'Aircraft · ASK 21'])
  expect(page.html()).toContain('2 steps')
  expect(page.html()).toContain('1 h')
  expect(page.html()).toContain('Haube polieren')
  expect(page.html()).toContain('ASK 21')
})

it ('Shows the category of the templates and lets maintenance administrators keep the categories', async () => {
  await useUserStore().login({ username: 'testmaintenanceadmin', password: 'howwouldiknow' })
  const calls = () => ((globalThis as any).__apiCalls ??= []) as { url: string, options: any }[]
  const page = await mountSuspended(Templates, { global: { stubs: { ConfirmationDialog: true } } })

  // above the templates a row of chips, the templates grouped by category (the ones without last)
  await vi.waitFor(() => expect(page.findAll('[data-category-chip]')).toHaveLength(2))
  expect(page.find('[data-category-chip="c1"]').text()).toMatch(/^Rumpf\s*· 1 template$/)
  expect(page.findAll('[data-template-group]').map(group => group.attributes('data-template-group'))).toEqual(['c1', 'none'])
  expect(page.find('[data-template-group="c1"]').text()).toContain('Rumpf reinigen')
  expect(page.find('[data-template-group="none"]').text()).toContain('Without task area')
  expect(page.findAll('[data-task-category]')).toHaveLength(0)

  await page.find('[data-edit-categories]').trigger('click')
  await vi.waitFor(() => expect(page.findAll('[data-task-category]')).toHaveLength(2))
  // a colour is chosen from the palette and sent with the name
  await page.find('[data-task-category="c2"] [data-category-color]').trigger('click')
  await vi.waitFor(() => expect(document.querySelector('[data-color-choice="VIOLET"]')).not.toBeNull())
  ;(document.querySelector('[data-color-choice="VIOLET"]') as HTMLElement).click()
  await vi.waitFor(() => expect(calls().some(call => call.url === '/maintenance/task-categories/c2' && call.options?.body?.color === 'VIOLET')).toBe(true))
  expect(calls().find(call => call.url === '/maintenance/task-categories/c2')!.options.body.name).toBe('Tragflächen')
  expect(page.find('[data-task-category="c1"] [data-category-usage]').text()).toBe('Tasks: 1 · Templates: 1')
  // the first one cannot move up, the last one not down
  expect(page.find('[data-task-category="c1"] [data-move-up]').attributes('disabled')).toBeDefined()
  expect(page.find('[data-task-category="c2"] [data-move-down]').attributes('disabled')).toBeDefined()

  await page.find('[data-new-category]').setValue('Anhänger')
  await page.find('[data-add-category]').trigger('submit')
  await vi.waitFor(() => expect(page.findAll('[data-task-category]')).toHaveLength(3))
  expect(calls().some(call => call.url === '/maintenance/task-categories' && call.options?.method === 'POST' && call.options.body.name === 'Anhänger')).toBe(true)

  await page.find('[data-task-category="c2"] [data-move-up]').trigger('click')
  await vi.waitFor(() => expect(calls().some(call => call.url === '/maintenance/task-categories/order')).toBe(true))
  expect(calls().find(call => call.url === '/maintenance/task-categories/order')!.options.body.ids).toEqual(['c2', 'c1', 'c-new'])
})

it ('Starts a new template in the category of the heading it was added from', async () => {
  await useUserStore().login({ username: 'testmaintenanceadmin', password: 'howwouldiknow' })
  const page = await mountSuspended(Templates, { global: { stubs: { ConfirmationDialog: true, MaintenanceTemplateForm: true } } })

  await vi.waitFor(() => expect(page.find('[data-template-group="c1"] [data-add-in-category]').exists()).toBe(true))
  // only categories get the button, "without category" has the one of the page
  expect(page.find('[data-template-group="none"] [data-add-in-category]').exists()).toBe(false)
  await page.find('[data-template-group="c1"] [data-add-in-category]').trigger('click')
  const form = page.findComponent({ name: 'MaintenanceTemplateForm' })
  expect(form.props('open')).toBe(true)
  expect(form.props('taskCategoryId')).toBe('c1')
  expect(form.props('template')).toBeNull()
})

it ('Shows the order of the templates and offers only the ones that may come first', async () => {
  await useUserStore().login({ username: 'testmaintenanceadmin', password: 'howwouldiknow' })
  const page = await mountSuspended(Templates, { global: { stubs: { ConfirmationDialog: true } } })
  await vi.waitFor(() => expect(page.findAll('[data-template-prerequisites]').map(line => line.text())).toEqual(['Only after: Rumpf reinigen']))

  const select = () => page.findAllComponents({ name: 'USelectMenu' }).find(menu => menu.props('icon') === 'i-lucide-list-ordered')
  const edit = page.findAll('button[aria-label="Edit template"]')
  // t2 waits for t1, so it cannot come before it: nothing to choose, no field
  await edit[0]!.trigger('click')
  await vi.waitFor(() => expect(document.body.querySelector('form#template-form')).not.toBeNull())
  expect(select()).toBeUndefined()
  page.findComponent({ name: 'MaintenanceTemplateForm' }).vm.$emit('update:open', false)
  await nextTick()

  await edit[1]!.trigger('click')
  await vi.waitFor(() => expect(select()?.props('items')).toEqual([{ label: 'Rumpf reinigen', value: 't1' }]))
  expect(select()!.props('modelValue')).toEqual(['t1'])
  document.body.querySelector<HTMLFormElement>('form#template-form')!.requestSubmit()
  const calls = (globalThis as any).__apiCalls as { url: string, options: any }[]
  await vi.waitFor(() => expect(calls.filter(call => call.url === '/maintenance/templates/t2').at(-1)?.options.body.prerequisiteIds).toEqual(['t1']))
  expect(calls.filter(call => call.url === '/maintenance/templates/t2').at(-1)!.options.body).not.toHaveProperty('prerequisites')
  page.unmount()
})
