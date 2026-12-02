import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { beforeEach, expect, it, vi } from 'vitest'
import AchievementAdminDialog from '~/components/achievement-admin-dialog.vue'

const calls = () => ((globalThis as any).__apiCalls as { url: string, options: any }[])

beforeEach(async () => {
  ;(globalThis as any).__apiCalls = []
  useFeatureStore().features = [{ id: ACHIEVEMENTS_FEATURE, description: '', active: true }]
  await useUserStore().login({ username: 'testadmin', password: 'password' })
})

const openDialog = async (userId = 'u1') => {
  const wrapper = await mountSuspended(AchievementAdminDialog, { props: { userId, userLabel: 'Albers, Anna' } })
  await wrapper.find(`[data-achievements-user="${userId}"]`).trigger('click')
  await vi.waitFor(() => expect(document.body.querySelector('[data-admin-achievements]')).not.toBeNull())
  await flushPromises()
  return wrapper
}

const row = (key: string) => document.body.querySelector(`[data-admin-achievement="${key}"]`)!

it ('Loads every achievement of the user with its condition when opened', async () => {
  const wrapper = await openDialog()
  expect(calls().map(call => call.url)).toContain('/achievements/users/u1')
  expect(document.body.textContent).toContain('Trophies of Albers, Anna')
  // administrators also see the locked ones with their condition
  expect(document.body.querySelectorAll('[data-admin-achievement]')).toHaveLength(4)
  expect(row('SECRET_1').textContent).toContain('Secret 1')
  expect(row('SECRET_1').textContent).toContain('Condition')
  expect(row('FIRST_FLIGHT').querySelector('[data-admin-achievement-state]')!.textContent).toContain('earned on Nov 20, 2026')
  expect(row('DEFECT_HUNTER').querySelector('[data-admin-achievement-state]')!.textContent).toContain('granted on Nov 25, 2026 by testadmin')
  expect(row('SECRET_1').querySelector('[data-admin-achievement-state]')).toBeNull()
  wrapper.unmount()
})

it ('Grants a locked achievement', async () => {
  const wrapper = await openDialog()
  ;(row('SECRET_3').querySelector('[data-admin-achievement-switch]') as HTMLButtonElement).click()
  await flushPromises()

  const call = calls().find(candidate => candidate.url === '/achievements/users/u1/SECRET_3')!
  expect(call.options.method).toBe('PUT')
  await vi.waitFor(() => expect(row('SECRET_3').querySelector('[data-admin-achievement-state]')?.textContent).toContain('granted on'))
  wrapper.unmount()
})

it ('Takes an achievement back', async () => {
  const wrapper = await openDialog('u2')
  ;(row('DEFECT_HUNTER').querySelector('[data-admin-achievement-switch]') as HTMLButtonElement).click()
  await flushPromises()

  const call = calls().find(candidate => candidate.url === '/achievements/users/u2/DEFECT_HUNTER')!
  expect(call.options.method).toBe('DELETE')
  await vi.waitFor(() => expect(row('DEFECT_HUNTER').querySelector('[data-admin-achievement-state]')).toBeNull())
  wrapper.unmount()
})

it ('Keeps the state when the change fails', async () => {
  const wrapper = await openDialog()
  ;(row('FIRST_FLIGHT').querySelector('[data-admin-achievement-switch]') as HTMLButtonElement).click()
  await flushPromises()

  expect(row('FIRST_FLIGHT').querySelector('[data-admin-achievement-state]')).not.toBeNull()
  wrapper.unmount()
})

it ('Shows an error when the achievements cannot be loaded', async () => {
  const wrapper = await openDialog('failing')
  await vi.waitFor(() => expect(document.body.textContent).toContain('The trophies of this user could not be loaded.'))
  wrapper.unmount()
})
