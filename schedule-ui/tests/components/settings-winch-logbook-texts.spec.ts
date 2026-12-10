import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { beforeEach, expect, it, vi } from 'vitest'
import Settings from '~/components/settings/winch.vue'

const calls = () => ((globalThis as any).__apiCalls ??= []) as { url: string, options: any }[]
const lastCall = (url: string) => calls().filter(call => call.url === url).at(-1)

const mountSettings = async () => {
  await useUserStore().login({ username: 'testmaintenanceadmin', password: 'howwouldiknow' })
  const page = await mountSuspended(Settings, { route: '/settings?tab=winch', global: { stubs: { ConfirmationDialog: true } } })
  await vi.waitFor(() => expect(page.find('[data-logbook-texts]').exists()).toBe(true))
  return page
}

const input = (page: any, key: string) => page.find(`input[data-logbook-text-input="${key}"]`)
const row = (page: any, key: string) => page.find(`[data-logbook-text="${key}"]`)

beforeEach(() => { calls().length = 0 })

it ('Lists every text with its required and optional placeholders and a preview', async () => {
  const page = await mountSettings()
  expect(page.findAll('[data-logbook-text]')).toHaveLength(19)
  expect((input(page, 'INCIDENT').element as HTMLInputElement).value).toBe('• {time} {type}[ ({driver})][: {comment}]')

  const incident = row(page, 'INCIDENT')
  expect(incident.findAll('[data-placeholder]').map((item: any) => item.attributes('data-placeholder'))).toEqual(['type', 'time', 'driver', 'comment'])
  expect(incident.find('[data-placeholder="type"] [data-placeholder-kind]').text()).toBe('required')
  expect(incident.find('[data-placeholder="driver"] [data-placeholder-kind]').text()).toBe('optional')
  expect(row(page, 'ROPE').find('[data-placeholder="launches"]').text()).toContain('number')
  expect(row(page, 'ANSWER_YES').find('[data-placeholders]').text()).toBe('No placeholders, text only.')

  // sample values; without the optional values the brackets are left out
  expect(incident.find('[data-logbook-preview]').text()).toContain('• 14:35 Rope break (Sample, Max): at the rope end')
  expect(incident.find('[data-logbook-preview-short]').text()).toBe('• 14:35 Rope break')
  // the summary is put together from its parts, the yes answer from its own text
  expect(row(page, 'SUMMARY').find('[data-logbook-preview]').text()).toContain('Windenbetrieb: 2 Starts, 1 Vorfall (Rope break)')
  expect(row(page, 'SUMMARY').find('[data-logbook-preview-short]').text()).toBe('Windenbetrieb')
  expect(row(page, 'ANSWER').find('[data-logbook-preview]').text()).toContain('Was the rope break fixed? Ja')
  expect(row(page, 'DAY_REMARK').find('[data-logbook-preview-short]').exists()).toBe(false)
  // the texts of a retired rope: dates and days as samples, an old rope without start and entries in the short form
  const use = row(page, 'ROPE_RETIRED_USE')
  expect(use.find('[data-logbook-preview]').text()).toContain('Im Einsatz vom 04/01/2025 bis 10/10/2026, an 4 Tagen, 2 Starts')
  expect(use.find('[data-logbook-preview-short]').text()).toBe('Im Einsatz bis 10/10/2026')
  expect(use.find('[data-placeholder="days"]').text()).toContain('number')
  expect(row(page, 'ROPE_RETIRED').find('[data-logbook-preview]').text()).toContain('Rope 1 ausgebucht nach 2 Starts')
})

it ('Shows what is wrong at the field and saves only valid texts', async () => {
  const page = await mountSettings()
  const save = page.find('[data-save-logbook-texts]')
  expect(save.attributes('disabled')).toBeDefined()

  await input(page, 'ROPE').setValue('{rope} {launches|Start}')
  expect(row(page, 'ROPE').text()).toContain('The plural form of {launches} needs exactly two words: one and many.')
  expect(save.attributes('disabled')).toBeDefined()
  await input(page, 'ANSWER').setValue('{question}')
  expect(row(page, 'ANSWER').text()).toContain('Required: {answer}')
  await input(page, 'ANSWER').setValue('{question}: {answer}')
  await input(page, 'ROPE').setValue('Rope {rope}[: {launches} {launches|launch|launches}]')
  expect(row(page, 'ROPE').find('[data-logbook-preview]').text()).toContain('Rope Rope 1: 2 launches')
  expect(save.attributes('disabled')).toBeUndefined()

  await save.trigger('click')
  await flushPromises()
  const body = lastCall('/maintenance/winch/settings/logbook-texts')!.options
  expect(body.method).toBe('PUT')
  expect(Object.keys(body.body.texts)).toHaveLength(19)
  expect(body.body.texts).toMatchObject({ ROPE: 'Rope {rope}[: {launches} {launches|launch|launches}]', ANSWER: '{question}: {answer}', ANSWER_YES: 'Ja' })
  // saved: nothing left to save
  await vi.waitFor(() => expect(page.find('[data-save-logbook-texts]').attributes('disabled')).toBeDefined())
})

it ('Inserts a placeholder where the cursor was and discards changes', async () => {
  const page = await mountSettings()
  const field = input(page, 'PHOTOS')
  await field.setValue('Fotos: ')
  await row(page, 'PHOTOS').find('[data-placeholder="photos"] button').trigger('click')
  expect((field.element as HTMLInputElement).value).toBe('Fotos: {photos}')

  const element = field.element as HTMLInputElement
  element.setSelectionRange(0, 0)
  await field.trigger('click')
  await row(page, 'PHOTOS').find('[data-placeholder="photos"] button').trigger('click')
  expect(element.value).toBe('{photos}Fotos: {photos}')

  await page.find('[data-discard-logbook-texts]').trigger('click')
  expect(element.value).toBe('• {photos} {photos|Foto|Fotos} im Windenbuch')
})

it ('Chooses the service of the winch drivers', async () => {
  const page = await mountSettings()
  const select = page.findAllComponents({ name: 'USelect' }).find((component: any) => component.props('items').some((item: any) => item.value === 's-winch'))!
  expect(select.props('modelValue')).toBe('s-winch')
  select.vm.$emit('update:modelValue', 's-fl')
  await flushPromises()
  expect(lastCall('/maintenance/winch/settings/winch-driver-service')!.options).toMatchObject({ method: 'PUT', body: { serviceId: 's-fl' } })
  expect(select.props('modelValue')).toBe('s-fl')
  select.vm.$emit('update:modelValue', 'none')
  await flushPromises()
  expect(lastCall('/maintenance/winch/settings/winch-driver-service')!.options.body).toEqual({ serviceId: null })
})
