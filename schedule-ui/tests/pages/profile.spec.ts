import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { expect, it, onTestFinished, vi } from 'vitest'
import Profile from '~/pages/profile.vue'

const calls = () => (globalThis as any).__apiCalls as { url: string, options: any }[]
const stubs = { ConfirmationDialog: true }

const typePin = async (page: Awaited<ReturnType<typeof mountSuspended>>, selector: string, pin: string) => {
  const inputs = page.findAll(`${selector} input[data-slot="base"]`)
  expect(inputs).toHaveLength(6)
  for (const [index, digit] of [...pin].entries()) {
    await inputs[index]!.setValue(digit)
  }
}

const mountProfile = async () => {
  await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
  const page = await mountSuspended(Profile, { route: '/profile', global: { stubs } })
  await vi.waitFor(() => expect(page.find('[data-kiosk-state]').exists()).toBe(true))
  return page
}

it ('Shows whether a kiosk code is set, never the code itself', async () => {
  const page = await mountProfile()
  expect(page.text()).toContain('My settings')
  expect(page.text()).toContain('testuser')
  expect(page.find('[data-kiosk-state]').text()).toBe('Not set')
  expect(page.text()).toContain('cannot be shown again')
  // masked like a password
  page.findAll('[data-pin] input[data-slot="base"]').forEach(input => expect(input.attributes('type')).toBe('password'))
})

it ('Saves a 6-digit PIN entered twice and forgets it right away', async () => {
  const page = await mountProfile()
  expect(page.find('[data-save-pin]').attributes('disabled')).toBeDefined()

  await typePin(page, '[data-pin]', '012345')
  await typePin(page, '[data-pin-confirm]', '012345')
  await vi.waitFor(() => expect(page.find('[data-save-pin]').attributes('disabled')).toBeUndefined())
  await page.find('form').trigger('submit')
  await flushPromises()

  const call = calls().filter(entry => entry.url === '/user/me/kiosk-pin').at(-1)!
  // leading zeros stay, the PIN is a string of digits
  expect(call.options).toEqual({ method: 'PUT', body: { pin: '012345' } })
  expect(page.find('[data-kiosk-state]').text()).toBe('Set')
  page.findAll('[data-pin] input[data-slot="base"]').forEach(input => expect((input.element as HTMLInputElement).value).toBe(''))
})

it ('Does not save PINs that do not match', async () => {
  const page = await mountProfile()
  await typePin(page, '[data-pin]', '123456')
  await typePin(page, '[data-pin-confirm]', '123457')
  await vi.waitFor(() => expect(page.text()).toContain('The PINs do not match'))
  expect(page.find('[data-save-pin]').attributes('disabled')).toBeDefined()
})

it ('Lets members switch off WhatsApp and says that the bell stays', async () => {
  const page = await mountProfile()
  const toggle = () => page.find('[data-whatsapp-section] button[role="switch"]')
  expect(toggle().attributes('aria-checked')).toBe('true')
  expect(page.find('[data-whatsapp-section]').text()).toContain('The bell still shows them')
  await toggle().trigger('click')
  await flushPromises()
  expect(calls().filter(entry => entry.url === '/user/me/whatsapp-notifications').at(-1)!.options).toEqual({ method: 'PUT', body: { enabled: false } })
  expect(toggle().attributes('aria-checked')).toBe('false')
})

it ('Keeps the switch as it was when saving fails', async () => {
  (globalThis as any).__whatsAppFails = true
  onTestFinished(() => { (globalThis as any).__whatsAppFails = undefined })
  const page = await mountProfile()
  await page.find('[data-whatsapp-section] button[role="switch"]').trigger('click')
  await flushPromises()
  expect(page.find('[data-whatsapp-section] button[role="switch"]').attributes('aria-checked')).toBe('true')
})

it ('Hides WhatsApp in clubs without it, except for who switched it off', async () => {
  onTestFinished(() => { (globalThis as any).__ownSettings = undefined });
  (globalThis as any).__ownSettings = { whatsAppAvailable: false }
  expect((await mountProfile()).find('[data-whatsapp-section]').exists()).toBe(false);
  (globalThis as any).__ownSettings = { whatsAppAvailable: false, whatsAppNotifications: false }
  expect((await mountProfile()).find('[data-whatsapp-section]').exists()).toBe(true)
})

it ('Lets administrators set WhatsApp for the member they work as, not while working as the club', async () => {
  const store = useUserStore()
  await store.login({ username: 'testadmin', password: 'howwouldiknow' })
  await store.impersonate('u1')
  onTestFinished(async () => { await store.logout() })
  const page = await mountSuspended(Profile, { route: '/profile', global: { stubs } })
  await vi.waitFor(() => expect(page.find('[data-whatsapp-section]').exists()).toBe(true))
  await page.find('[data-whatsapp-section] button[role="switch"]').trigger('click')
  await flushPromises()
  expect(page.find('[data-whatsapp-section] button[role="switch"]').attributes('aria-checked')).toBe('false')

  store.user = { ...store.user!, asClub: true }
  await flushPromises()
  expect(page.find('[data-whatsapp-section]').exists()).toBe(true)
  store.user = { ...store.user!, impersonator: null }
  await flushPromises()
  expect(page.find('[data-whatsapp-section]').exists()).toBe(false)
})

it ('Keeps browsers from translating the label "PIN"', async () => {
  const label = (await mountProfile()).find('[data-pin-label]')
  expect(label.text()).toBe('PIN')
  expect(label.attributes('translate')).toBe('no')
})
