import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import WinchTraining from '~/pages/winch-training.vue'

// The tooltip of the confirmation dialog needs the provider of UApp, which the test mount lacks: the stub renders the
// props, the test calls onConfirm itself.
const stubs = {
  UTooltip: { template: '<slot />' },
  ConfirmationDialog: {
    props: ['onConfirm', 'modalTitle', 'tooltip'],
    template: '<button type="button" data-confirm :data-title="modalTitle" :aria-label="tooltip" @click="onConfirm()" />'
  }
}

const calls = () => ((globalThis as any).__apiCalls ??= []) as { url: string, options: any }[]
const lastCall = (url: string) => calls().filter(call => call.url === url).at(-1)

const mountPage = async (username = 'testoperationsadmin') => {
  await useUserStore().login({ username, password: 'howwouldiknow' })
  const page = await mountSuspended(WinchTraining, { route: '/winch-training', global: { stubs } })
  await vi.waitFor(() => expect(page.find('[data-students]').exists()).toBe(true))
  return page
}

/** Picks a member in the search of "Grant role" (the select menu itself renders into a portal). */
const choose = async (page: any, id: string) => {
  page.findComponent({ name: 'USelectMenu' }).vm.$emit('update:modelValue', id)
  await flushPromises()
}

beforeEach(() => { calls().length = 0 })

it ('Lists the students with launches and days, the entries on demand', async () => {
  const page = await mountPage()
  expect(page.findAll('[data-student]').map(student => student.attributes('data-student'))).toEqual(['p-sara', 'p-sven'])
  const sven = page.find('[data-student="p-sven"]')
  expect(sven.find('[data-student-totals]').text()).toBe('39 launches on 10 days')
  expect(sven.find('[data-totals-set]').text()).toContain('Totals set on')
  expect(sven.find('[data-totals-set]').text()).toContain('by Betrieb, Bea')
  expect(page.find('[data-student="p-sara"] [data-totals-set]').exists()).toBe(false)
  expect(sven.text()).toContain('Last on')
  expect(page.find('[data-student="p-sara"] [data-student-totals]').text()).toBe('no launches on no day')
  // Sara has no entries to show
  expect(page.find('[data-student="p-sara"] [data-toggle-entries]').exists()).toBe(false)

  expect(sven.find('[data-entries]').exists()).toBe(false)
  await sven.find('[data-toggle-entries]').trigger('click')
  const entries = page.findAll('[data-student="p-sven"] [data-entry]')
  expect(entries).toHaveLength(2)
  expect(entries[1]!.text()).toContain('with Instruktor, Ivo')
  expect(entries[1]!.text()).toContain('5 launches')
  expect(entries[1]!.find('a').attributes('href')).toBe('/maintenance/winch/days/2026-11-20')
})

afterEach(() => {
  delete (globalThis as any).__winchNoAccess
})

it ('Links the days of the winch book only for those who may open it', async () => {
  // a member administrator who is no winch driver
  (globalThis as any).__winchNoAccess = true
  const page = await mountPage('testmemberadmin')
  const sven = page.find('[data-student="p-sven"]')
  await sven.find('[data-toggle-entries]').trigger('click')
  const entries = page.findAll('[data-student="p-sven"] [data-entry]')
  expect(entries).toHaveLength(2)
  expect(entries[1]!.find('a').exists()).toBe(false)
  expect(entries[1]!.find('[data-entry-day]').text()).not.toBe('')
})

it ('Lists the instructors and warns about a missing winch driver service', async () => {
  const page = await mountPage('testmemberadmin')
  expect(page.findAll('[data-instructor]').map(instructor => instructor.attributes('data-instructor'))).toEqual(['p-ivo', 'p-tina'])
  expect(page.find('[data-instructor="p-tina"]').text()).toContain('Supervised: 4 launches on 1 day')
  expect(page.find('[data-instructor="p-tina"] [data-no-winch-driver]').exists()).toBe(false)
  expect(page.find('[data-instructor="p-ivo"] [data-no-winch-driver]').text()).toContain('Without the service “Windenfahrer”')
})

it ('Grants the instructor role only to winch drivers and the student role once', async () => {
  const page = await mountPage()
  expect(page.find('[data-grant-instructor]').attributes('disabled')).toBeDefined()

  // Otto has no winch driver service
  await choose(page, 'p-otto')
  expect(page.find('[data-grant-instructor]').attributes('disabled')).toBeDefined()
  expect(page.find('[data-grant-student]').attributes('disabled')).toBeUndefined()
  expect(page.find('[data-grant-hint]').text()).toBe('Winch instructors need the service “Windenfahrer”.')

  // Sara is a student already
  await choose(page, 'p-sara')
  expect(page.find('[data-grant-student]').attributes('disabled')).toBeDefined()
  expect(page.find('[data-grant-hint]').text()).toContain('Already a winch student.')

  // Wim drives the winch: instructor
  await choose(page, 'p-wim')
  expect(page.find('[data-grant-hint]').exists()).toBe(false)
  await page.find('[data-grant-instructor]').trigger('click')
  await flushPromises()
  expect(lastCall('/winch-training/members/p-wim/roles')!.options).toMatchObject({ method: 'PUT', body: { instructor: true, student: false } })
  await vi.waitFor(() => expect(page.find('[data-instructor="p-wim"]').exists()).toBe(true))
  expect(page.find('[data-grant-instructor]').attributes('disabled')).toBeDefined()
  expect(page.find('[data-grant-hint]').text()).toBe('Already a winch instructor.')

  // and student as well: the instructor role is sent as it is
  await page.find('[data-grant-student]').trigger('click')
  await flushPromises()
  expect(lastCall('/winch-training/members/p-wim/roles')!.options.body).toEqual({ instructor: true, student: true })
})

it ('Revokes the student role after warning that the launches are deleted', async () => {
  const page = await mountPage()
  const revoke = page.find('[data-student="p-sven"] [data-confirm]')
  expect(revoke.attributes('data-title')).toBe('Revoke the student role of Schüler, Sven? All recorded launches (9) will be deleted.')
  await revoke.trigger('click')
  await flushPromises()
  expect(lastCall('/winch-training/members/p-sven/roles')!.options.body).toEqual({ instructor: false, student: false })
  await vi.waitFor(() => expect(page.find('[data-student="p-sven"]').exists()).toBe(false))

  // the instructor role keeps the launches
  const instructor = page.find('[data-instructor="p-tina"] [data-confirm]')
  expect(instructor.attributes('data-title')).toContain('The launches recorded for the students are kept.')
  await instructor.trigger('click')
  await flushPromises()
  expect(lastCall('/winch-training/members/p-tina/roles')!.options.body).toEqual({ instructor: false, student: false })
})

it ('Warns when no service of the winch drivers is chosen and links the settings for winch book administrators', async () => {
  (globalThis as any).__winchNoService = true
  try {
    let page = await mountPage('testoperationsadmin')
    expect(page.find('[data-no-service]').text()).toContain('No service of the winch drivers is chosen, so nobody can be a winch instructor.')
    expect(page.find('[data-no-service] a').attributes('href')).toBe('/settings?tab=winch')
    expect(page.find('[data-instructor="p-ivo"] [data-no-winch-driver]').text()).toContain('No service of the winch drivers is chosen')
    await choose(page, 'p-otto')
    expect(page.find('[data-grant-hint]').text()).toBe('First the service of the winch drivers must be chosen in the settings of the winch book.')

    // member administrators do not set up the winch book
    page = await mountPage('testmemberadmin')
    expect(page.find('[data-no-service]').exists()).toBe(true)
    expect(page.find('[data-no-service] a').exists()).toBe(false)
  } finally {
    delete (globalThis as any).__winchNoService
  }
})

it ('Sets the totals of a student taken over from an earlier system and resets them', async () => {
  const page = await mountPage()
  await page.find('[data-student="p-sven"] [data-edit-totals]').trigger('click')
  await flushPromises()
  const dialog = page.findComponent({ name: 'MaintenanceWinchTrainingTotals' })
  await vi.waitFor(() => expect(document.body.querySelector('[data-recorded]')).not.toBeNull())
  const body = () => document.body
  // preset with the totals, the winch book's part below
  expect(body().querySelector('[data-recorded]')!.textContent).toContain('Recorded in the winch book: 9 launches on 2 days')
  const launches = dialog.findAllComponents({ name: 'UInputNumber' })[0]!
  const days = dialog.findAllComponents({ name: 'UInputNumber' })[1]!
  expect(launches.props('modelValue')).toBe(39)
  expect(days.props('modelValue')).toBe(10)

  // more days than launches is refused before saving
  launches.vm.$emit('update:modelValue', 3)
  await flushPromises()
  expect(body().textContent).toContain('Every day needs at least one launch.')
  expect((body().querySelector('[data-save]') as HTMLButtonElement).disabled).toBe(true)

  launches.vm.$emit('update:modelValue', 50)
  days.vm.$emit('update:modelValue', 12)
  await flushPromises()
  ;(body().querySelector('[data-save]') as HTMLButtonElement).click()
  await flushPromises()
  expect(lastCall('/winch-training/students/p-sven/totals')!.options).toMatchObject({ method: 'PUT', body: { launches: 50, days: 12 } })
  await vi.waitFor(() => expect(page.find('[data-student="p-sven"] [data-student-totals]').text()).toBe('50 launches on 12 days'))

  // reset after a long break: both 0
  await page.find('[data-student="p-sven"] [data-edit-totals]').trigger('click')
  await vi.waitFor(() => expect(body().querySelector('[data-reset]')).not.toBeNull())
  ;(body().querySelector('[data-reset]') as HTMLButtonElement).click()
  await flushPromises()
  ;(body().querySelector('[data-save]') as HTMLButtonElement).click()
  await flushPromises()
  expect(lastCall('/winch-training/students/p-sven/totals')!.options.body).toEqual({ launches: 0, days: 0 })
  await vi.waitFor(() => expect(page.find('[data-student="p-sven"] [data-student-totals]').text()).toBe('no launches on no day'))
})
