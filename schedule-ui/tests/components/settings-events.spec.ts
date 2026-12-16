import { mountSuspended } from '@nuxt/test-utils/runtime'
import { beforeEach, expect, it, vi } from 'vitest'
import EventSettings from '~/components/settings/events.vue'

beforeEach(async () => { await useUserStore().login({ username: 'testeventadmin', password: 'x' }) })

const open = async (section?: string) => {
  const settings = await mountSuspended(EventSettings, { props: { section } })
  await vi.waitFor(() => expect(settings.find('[data-voting-statuses]').exists()).toBe(true))
  return settings
}

it('names the members who cannot vote, the link to the list only for member administrators', async () => {
  const settings = await open()
  expect(settings.find('[data-without-entry-date]').text()).toContain('Becker, Ben')
  expect(settings.find('[data-without-entry-date] a').exists()).toBe(false)
  expect(settings.find('[data-votes]').text()).toContain('11 votes')
})

it('saves both sections together', async () => {
  const settings = await open('voting')
  await settings.find('button[data-voting-status="Passiv"], [data-voting-status="Passiv"] button').trigger('click')
  await settings.find('[data-waiting-months]').setValue('6')
  await settings.find('button[data-event-deletes], [data-event-deletes] button').trigger('click')
  await settings.find('[data-privacy-url]').setValue('www.example.org/privacy')
  await settings.find('form').trigger('submit')
  await vi.waitFor(() => expect(settings.text()).toContain('The settings of the events are saved.'))
  expect(settings.find('[data-without-entry-date]').exists()).toBe(false)
  expect((settings.find('[data-waiting-months]').element as HTMLInputElement).value).toBe('6')
  expect(settings.find('[data-retention-days]').exists()).toBe(false)
})

it('refuses values out of range', async () => {
  const settings = await open()
  const save = () => settings.find('[data-save-event-settings]').attributes('disabled')
  expect(save()).toBeUndefined()
  await settings.find('[data-waiting-months]').setValue('121')
  expect(save()).toBeDefined()
  await settings.find('[data-waiting-months]').setValue('0')
  await settings.find('[data-privacy-url]').setValue('not an address')
  expect(save()).toBeDefined()
})
