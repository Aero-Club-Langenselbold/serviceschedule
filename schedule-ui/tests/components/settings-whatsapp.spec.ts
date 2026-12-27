import { mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import WhatsApp from '~/components/settings/whatsapp.vue'

const calls = () => ((globalThis as any).__apiCalls ??= []) as { url: string, options: any }[]
const stubs = { ConfirmationDialog: true }
const GATEWAY = 'http://gateway:8085/client/sendMessage/ABCD'

beforeEach(async () => {
  calls().length = 0
  await useUserStore().login({ username: 'testadmin', password: 'howwouldiknow' })
})
afterEach(() => { delete (globalThis as any).__whatsapp })

const mountComponent = async () => {
  const component = await mountSuspended(WhatsApp, { global: { stubs } })
  await vi.waitFor(() => expect(component.find('[data-whatsapp-state]').exists()).toBe(true))
  return component
}
const value = (component: Awaited<ReturnType<typeof mountComponent>>, field: string) => (component.find(`[data-whatsapp-input="${field}"]`).element as HTMLInputElement).value

it ('Saves address and key and forgets the key', async () => {
  const component = await mountComponent()
  expect(component.find('[data-whatsapp-state]').text()).toBe('No gateway: no messages by WhatsApp')
  expect(component.find('confirmation-dialog-stub').exists()).toBe(false)
  // the address of the tests has no domain, nobody could tap the links
  expect(value(component, 'appUrl')).toBe('')

  await component.find('[data-whatsapp-input="url"]').setValue(` ${GATEWAY} `)
  await component.find('[data-whatsapp-input="appUrl"]').setValue('https://club.example.org')
  expect(component.find('button[type="submit"]').attributes('disabled')).toBeDefined()
  await component.find('[data-whatsapp-input="apiKey"]').setValue('secret')
  await component.find('[data-whatsapp-form]').trigger('submit')

  await vi.waitFor(() => expect(component.text()).toContain('The gateway was saved.'))
  expect(calls().filter(call => call.url === '/settings/whatsapp').at(-1)!.options).toMatchObject({ method: 'PUT', body: { url: GATEWAY, apiKey: 'secret', appUrl: 'https://club.example.org' } })
  expect(component.find('[data-whatsapp-state]').text()).toBe('Notifications are also sent by WhatsApp')
  expect(value(component, 'url')).toBe(GATEWAY)
  expect(value(component, 'apiKey')).toBe('')
  expect(component.find('confirmation-dialog-stub').exists()).toBe(true)
})

it ('Warns when the links could not be tapped', async () => {
  const component = await mountComponent()
  const warning = () => component.find('[data-whatsapp-not-linkable]').exists()
  expect(warning()).toBe(false)
  for (const address of ['http://localhost:8081', 'http://192.168.1.5:8081', 'http://server', 'club']) {
    await component.find('[data-whatsapp-input="appUrl"]').setValue(address)
    expect(warning(), address).toBe(true)
  }
  await component.find('[data-whatsapp-input="appUrl"]').setValue('https://club.example.org/app')
  expect(warning()).toBe(false)
})

it ('Explains an invalid address', async () => {
  const component = await mountComponent()
  await component.find('[data-whatsapp-input="appUrl"]').setValue('https://club.example.org')
  await component.find('[data-whatsapp-input="url"]').setValue('gateway')
  await component.find('[data-whatsapp-input="apiKey"]').setValue('secret')
  await component.find('[data-whatsapp-form]').trigger('submit')
  await vi.waitFor(() => expect(component.text()).toContain('Check the addresses'))
})

it ('Says when the key cannot be stored or read', async () => {
  (globalThis as any).__whatsapp = { url: GATEWAY, appUrl: 'https://club.example.org', keySet: true, encryptionAvailable: false, unreadable: true }
  const component = await mountComponent()
  expect(component.find('[data-whatsapp-unreadable]').exists()).toBe(true)
  expect(component.find('[data-whatsapp-no-encryption]').exists()).toBe(true)
  expect(component.find('[data-whatsapp-form]').exists()).toBe(false)
})
