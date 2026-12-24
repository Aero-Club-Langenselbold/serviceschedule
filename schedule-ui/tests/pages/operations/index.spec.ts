import { mountSuspended } from '@nuxt/test-utils/runtime'
import { expect, it, vi } from 'vitest'
import Operations from '~/pages/operations/index.vue'

const stubs = { ConfirmationDialog: true }

const mountOverview = async (username = 'testuser') => {
  await useUserStore().login({ username, password: 'howwouldiknow' })
  const page = await mountSuspended(Operations, { route: '/operations', global: { stubs } })
  await vi.waitFor(() => expect(page.findAll('[data-aircraft]').length).toBe(3))
  return page
}

it ('Shows the start and end of operations checklists of every aircraft with the state of today', async () => {
  const page = await mountOverview()
  const ask21 = page.find('[data-aircraft="a1"]')
  expect(ask21.text()).toContain('D-1234')
  expect(ask21.find('[data-kind="START"]').text()).toContain('Start of operations')
  expect(ask21.find('[data-kind="START"]').text()).toContain('In progress')
  expect(ask21.find('[data-kind="START"]').text()).toContain('1 of 2 checked')
  expect(ask21.find('[data-kind="START"]').text()).toContain('Recorder: Albers, Anna')
  expect(ask21.find('[data-kind="END"]').text()).toContain('Not started today')
  expect(ask21.find('[data-kind="END"]').text()).toContain('1 item')
  expect(ask21.find('[data-kind="START"] [data-open]').attributes('href')).toBe('/operations/checklist/a1/start')

  const ls8 = page.find('[data-aircraft="a2"]')
  expect(ls8.text()).toContain('No checklist set up')
  expect(ls8.find('[data-open]').exists()).toBe(false)
})

it ('Lets members only fill in checklists, not maintain them', async () => {
  const page = await mountOverview()
  expect(page.find('[data-edit-template]').exists()).toBe(false)
  expect(page.find('[data-create-template]').exists()).toBe(false)
  expect(page.find('[data-print]').exists()).toBe(false)
  expect(page.text()).not.toContain('Checklist archive')
})

it.each(['testmaintenanceadmin', 'testoperationsadmin', 'testadmin'])('Lets %s maintain the checklists and print their QR codes', async (username) => {
  const page = await mountOverview(username)
  expect(page.find('[data-aircraft="a1"] [data-edit-template]').exists()).toBe(true)
  expect(page.find('[data-aircraft="a1"] [data-print]').attributes('href')).toBe('/operations/print/a1/start')
  // the print view opens in the same tab, it has its own way back
  expect(page.find('[data-aircraft="a1"] [data-print]').attributes('target')).toBeUndefined()
  expect(page.findAll('[data-aircraft="a2"] [data-create-template]')).toHaveLength(2)
})

it ('Links the archive for operations admins only', async () => {
  expect((await mountOverview('testoperationsadmin')).text()).toContain('Checklist archive')
  expect((await mountOverview('testmaintenanceadmin')).text()).not.toContain('Checklist archive')
})

it ('Creates a checklist with one item per line', async () => {
  const page = await mountOverview('testoperationsadmin')
  await page.find('[data-aircraft="a2"] [data-kind="END"] [data-create-template]').trigger('click')
  await vi.waitFor(() => expect(document.body.querySelector('[data-template-items]')).not.toBeNull())
  expect(document.body.textContent).toContain('Create End of operations checklist for D-5678')

  const textarea = document.body.querySelector<HTMLTextAreaElement>('[data-template-items]')!
  textarea.value = 'Abdeckung drauf\n\n  Batterie laden  '
  textarea.dispatchEvent(new Event('input'))
  await vi.waitFor(() => expect(document.body.querySelector<HTMLButtonElement>('button[form="checklist-template-form"]')!.disabled).toBe(false))
  document.body.querySelector<HTMLButtonElement>('button[form="checklist-template-form"]')!.click()

  const calls = (globalThis as any).__apiCalls as { url: string, options: any }[]
  await vi.waitFor(() => expect(calls.some(call => call.url === '/operations/aircraft/a2/templates/END')).toBe(true))
  const saved = calls.filter(call => call.url === '/operations/aircraft/a2/templates/END').at(-1)!
  expect(saved.options.method).toBe('PUT')
  expect(saved.options.body).toEqual({ items: ['Abdeckung drauf', 'Batterie laden'], approvalRequired: true })
})

it ('Switches off the approval of a checklist', async () => {
  const page = await mountOverview('testoperationsadmin')
  expect(page.find('[data-aircraft="a1"] [data-no-approval]').exists()).toBe(false)
  await page.find('[data-aircraft="a1"] [data-kind="START"] [data-edit-template]').trigger('click')
  await vi.waitFor(() => expect(document.body.querySelector('[data-approval-required]')).not.toBeNull())
  const toggle = document.body.querySelector<HTMLButtonElement>('[data-approval-required] button[role="switch"], button[data-approval-required][role="switch"]')!
  expect(toggle.getAttribute('aria-checked')).toBe('true')
  toggle.click()
  await vi.waitFor(() => expect(toggle.getAttribute('aria-checked')).toBe('false'))
  document.body.querySelector<HTMLButtonElement>('button[form="checklist-template-form"]')!.click()

  const calls = (globalThis as any).__apiCalls as { url: string, options: any }[]
  await vi.waitFor(() => expect(calls.some(call => call.url === '/operations/aircraft/a1/templates/START' && call.options.method === 'PUT')).toBe(true))
  expect(calls.filter(call => call.url === '/operations/aircraft/a1/templates/START').at(-1)!.options.body)
    .toEqual({ items: ['Haube reinigen', 'Reifendruck prüfen'], approvalRequired: false })
})

it ('Offers duplicating a checklist only to those who maintain them', async () => {
  expect((await mountOverview()).find('[data-duplicate-template]').exists()).toBe(false)
  expect((await mountOverview('testoperationsadmin')).findAll('[data-aircraft="a1"] [data-duplicate-template]')).toHaveLength(2)
})

it ('Duplicates a checklist onto an aircraft without one and opens the copy for editing', async () => {
  const page = await mountOverview('testoperationsadmin')
  try {
    await page.find('[data-aircraft="a1"] [data-kind="START"] [data-duplicate-template]').trigger('click')
    await vi.waitFor(() => expect(document.body.textContent).toContain('Duplicate the Start of operations checklist of D-1234'))

    // only targets without a checklist: a1 has both, the winch has only a start of operations checklist
    const target = page.findComponent({ name: 'OperationsChecklistDuplicateForm' })
    const options = (target.vm as unknown as { targets: { label: string, value: string }[] }).targets
    expect(options.map(option => option.value)).toEqual(['a2|START', 'a2|END', 'w1|END'])
    expect(options[0]!.label).toBe('D-5678 · Start of operations')

    document.body.querySelector<HTMLButtonElement>('button[form="checklist-duplicate-form"]')!.click()
    const calls = (globalThis as any).__apiCalls as { url: string, options: any }[]
    await vi.waitFor(() => expect(calls.some(call => call.url === '/operations/aircraft/a1/templates/START/duplicate')).toBe(true))
    const duplicated = calls.filter(call => call.url === '/operations/aircraft/a1/templates/START/duplicate').at(-1)!
    expect(duplicated.options).toMatchObject({ method: 'POST', body: { aircraftId: 'a2', kind: 'START' } })

    // the form edits the copy with the items of the original
    await vi.waitFor(() => expect(document.body.textContent).toContain('Edit Start of operations checklist for D-5678'))
    expect(document.body.querySelector<HTMLTextAreaElement>('[data-template-items]')!.value).toBe('Haube reinigen\nReifendruck prüfen')
    await vi.waitFor(() => expect(page.find('[data-aircraft="a2"] [data-kind="START"] [data-edit-template]').exists()).toBe(true))
  } finally {
    delete (globalThis as any).__operationsCopy
    page.unmount()
  }
})

it ('Says so when every aircraft has both checklists', async () => {
  const DuplicateForm = (await import('~/components/operations/checklist-duplicate-form.vue')).default
  const template = (aircraftId: string, kind: 'START' | 'END') => ({ id: `${aircraftId}${kind}`, aircraftId, kind, items: ['x'], approvalRequired: true, updatedAt: '' })
  const aircraft = { aircraftId: 'a1', registration: 'D-1234', aircraftType: 'ASK 21', startTemplate: template('a1', 'START'), endTemplate: template('a1', 'END'), todayStart: null, todayEnd: null }
  const wrapper = await mountSuspended(DuplicateForm, { props: { aircraft: [aircraft], source: aircraft, kind: 'START', open: true } })
  await vi.waitFor(() => expect(document.body.querySelector('[data-no-target]')).not.toBeNull())
  expect(document.body.querySelector<HTMLButtonElement>('button[form="checklist-duplicate-form"]')!.disabled).toBe(true)
  wrapper.unmount()
})

it ('Colours every card by the start of operations checklist of today, the end of operations changes nothing', async () => {
  const page = await mountOverview()
  // in progress: orange
  expect(page.find('[data-aircraft="a1"]').attributes('data-start-state')).toBe('IN_PROGRESS')
  expect(page.find('[data-aircraft="a1"]').classes()).toContain('bg-orange-50')
  // not started: red
  expect(page.find('[data-aircraft="w1"]').attributes('data-start-state')).toBe('NOT_STARTED')
  expect(page.find('[data-aircraft="w1"]').classes()).toContain('bg-error/10')
  // no checklist of the start of operations: nothing to show
  expect(page.find('[data-aircraft="a2"]').attributes('data-start-state')).toBeUndefined()
  expect(page.find('[data-aircraft="a2"]').classes()).toContain('bg-default')
})

it ('Shows the photo above the registration and opens the manual', async () => {
  const page = await mountOverview()
  const ask21 = page.find('[data-aircraft="a1"]')
  expect(ask21.find('[data-aircraft-photo="ph-a1"]').exists()).toBe(true)
  const photoCalls = ((globalThis as any).__apiCalls as { url: string }[]).filter(call => call.url.startsWith('/maintenance/aircraft/a1/photo'))
  await vi.waitFor(() => expect(photoCalls.length || ((globalThis as any).__apiCalls as { url: string }[]).filter(call => call.url === '/maintenance/aircraft/a1/photo?v=ph-a1').length).toBeGreaterThan(0))
  // the photo comes before the registration
  expect(ask21.html().indexOf('data-aircraft-photo')).toBeLessThan(ask21.html().indexOf('D-1234'))
  expect(ask21.find('[data-manual-link]').attributes('href')).toBe('https://example.com/ask21.pdf')
  expect(ask21.find('[data-manual-link]').text()).toBe('Flight manual')
  expect(page.find('[data-aircraft="a2"] [data-aircraft-photo]').exists()).toBe(false)
  expect(page.find('[data-aircraft="a2"] [data-manual-link], [data-aircraft="a2"] [data-manual-file]').exists()).toBe(false)
  // equipment that is no aircraft has operating instructions, uploaded as PDF
  expect(page.find('[data-aircraft="w1"] [data-manual-file]').text()).toBe('Operating instructions')
})
