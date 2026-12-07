import { mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import VfApiKey from '~/components/settings/vf-api-key.vue'

const calls = () => ((globalThis as any).__apiCalls ??= []) as { url: string, options: any }[]
const lastCall = (url: string) => calls().filter(call => call.url === url).at(-1)
const stubs = { ConfirmationDialog: true }

beforeEach(async () => {
  calls().length = 0
  await useUserStore().login({ username: 'testadmin', password: 'howwouldiknow' })
})

afterEach(() => {
  delete (globalThis as any).__vfApiKey
})

const mountComponent = async () => {
  const component = await mountSuspended(VfApiKey, { global: { stubs } })
  await vi.waitFor(() => expect(component.find('[data-vf-source]').exists()).toBe(true))
  return component
}

const fill = async (component: Awaited<ReturnType<typeof mountComponent>>, values: Record<string, string>) => {
  for (const [field, value] of Object.entries(values)) {
    await component.find(`[data-vf-input="${field}"]`).setValue(value)
  }
}

it ('Shows whether a key is set, never the key', async () => {
  (globalThis as any).__vfApiKey = { source: 'DATABASE', encryptionAvailable: true, unreadable: false, securityQuestion: 'Lieblingsfarbe?', securityAnswer: 'Blau' }
  const component = await mountComponent()
  expect(component.find('[data-vf-source]').text()).toBe('API key set')
  expect((component.find('[data-vf-input="apiKey"]').element as HTMLInputElement).value).toBe('')
  expect(component.find('[data-vf-input="apiKey"]').attributes('type')).toBe('password')
  expect(component.find('confirmation-dialog-stub').exists()).toBe(true)
})

it ('Offers nothing to remove without a key', async () => {
  (globalThis as any).__vfApiKey = { source: 'NONE', encryptionAvailable: true, unreadable: false, securityQuestion: 'Lieblingsfarbe?', securityAnswer: 'Blau' }
  const component = await mountComponent()
  expect(component.find('[data-vf-source]').text()).toBe('No API key: local sign in')
  expect(component.find('confirmation-dialog-stub').exists()).toBe(false)
})

it ('Presets the e-mail address of the administrator for the test sign in', async () => {
  const component = await mountComponent()
  expect(component.find('[data-vf-source]').text()).toBe('No API key: local sign in')
  expect((component.find('[data-vf-input="username"]').element as HTMLInputElement).value).toBe('testadmin')
})

it ('Checks and saves the key, then forgets the input', async () => {
  const component = await mountComponent()
  await fill(component, { apiKey: ' new-key ', password: 'secret', authSecret: '123456' })
  await component.find('[data-vf-form]').trigger('submit')

  await vi.waitFor(() => expect(component.text()).toContain('The API key was checked and saved.'))
  expect(lastCall('/settings/vf-api-key')!.options).toMatchObject({
    method: 'PUT',
    body: { apiKey: 'new-key', username: 'testadmin', password: 'secret', authSecret: '123456' }
  })
  expect(component.find('[data-vf-source]').text()).toBe('API key set')
  expect((component.find('[data-vf-input="apiKey"]').element as HTMLInputElement).value).toBe('')
  expect((component.find('[data-vf-input="password"]').element as HTMLInputElement).value).toBe('')
  expect(component.find('confirmation-dialog-stub').exists()).toBe(true)
  // the sign in method is asked again
  expect(lastCall('/auth/login-options')).toBeDefined()
})

it ('Explains a failed test sign in and an unreachable Vereinsflieger', async () => {
  const component = await mountComponent()
  await fill(component, { apiKey: 'new-key', password: 'wrong' })
  await component.find('[data-vf-form]').trigger('submit')
  await vi.waitFor(() => expect(component.text()).toContain('The test sign in at Vereinsflieger failed'))
  expect(component.find('[data-vf-source]').text()).toBe('No API key: local sign in')

  await fill(component, { password: 'offline' })
  await component.find('[data-vf-form]').trigger('submit')
  await vi.waitFor(() => expect(component.text()).toContain('Vereinsflieger cannot be reached'))
})

it ('Needs key, e-mail address and password', async () => {
  const component = await mountComponent()
  const button = () => component.find('[data-vf-form] button[type="submit"]')
  expect(button().attributes('disabled')).toBeDefined()
  await fill(component, { apiKey: 'new-key', password: 'secret' })
  expect(button().attributes('disabled')).toBeUndefined()
  await fill(component, { username: ' ' })
  expect(button().attributes('disabled')).toBeDefined()
})

it ('Maintains the security question', async () => {
  const component = await mountComponent()
  expect((component.find('[data-vf-question-input="question"]').element as HTMLInputElement).value).toBe('Lieblingsfarbe?')
  expect((component.find('[data-vf-question-input="answer"]').element as HTMLInputElement).value).toBe('Blau')

  await component.find('[data-vf-question-input="question"]').setValue(' Wie heißt die Winde? ')
  await component.find('[data-vf-question-input="answer"]').setValue('Herkules')
  await component.find('[data-vf-question-form]').trigger('submit')

  await vi.waitFor(() => expect(component.text()).toContain('The security question was saved.'))
  expect(lastCall('/settings/vf-api-key/security-question')!.options).toMatchObject({
    method: 'PUT',
    body: { question: 'Wie heißt die Winde?', answer: 'Herkules' }
  })
  expect(lastCall('/auth/login-options')).toBeDefined()

  // both are required
  await component.find('[data-vf-question-input="answer"]').setValue(' ')
  expect(component.find('[data-vf-question-form] button[type="submit"]').attributes('disabled')).toBeDefined()
})

it ('Asks for the security question before a key can be stored', async () => {
  (globalThis as any).__vfApiKey = { source: 'NONE', encryptionAvailable: true, unreadable: false, securityQuestion: null, securityAnswer: null }
  const component = await mountComponent()
  expect(component.find('[data-vf-form]').exists()).toBe(false)
  expect(component.find('[data-vf-question-missing]').text()).toContain('Set the security question first')
  expect(component.find('[data-vf-question-missing-active]').exists()).toBe(false)

  await component.find('[data-vf-question-input="question"]').setValue('Lieblingsfarbe?')
  await component.find('[data-vf-question-input="answer"]').setValue('Blau')
  await component.find('[data-vf-question-form]').trigger('submit')
  await vi.waitFor(() => expect(component.find('[data-vf-form]').exists()).toBe(true))
})

it ('Warns when Vereinsflieger is active without security question', async () => {
  (globalThis as any).__vfApiKey = { source: 'DATABASE', encryptionAvailable: true, unreadable: false, securityQuestion: 'Frage?', securityAnswer: null }
  const component = await mountComponent()
  expect(component.find('[data-vf-question-missing-active]').text()).toContain('Nobody can sign in')
})

it ('Hides the form without encryption key on the server', async () => {
  (globalThis as any).__vfApiKey = { source: 'NONE', encryptionAvailable: false, unreadable: false, securityQuestion: 'Lieblingsfarbe?', securityAnswer: 'Blau' }
  const component = await mountComponent()
  expect(component.find('[data-vf-no-encryption]').exists()).toBe(true)
  expect(component.find('[data-vf-form]').exists()).toBe(false)
})

it ('Warns about a stored key that cannot be decrypted', async () => {
  (globalThis as any).__vfApiKey = { source: 'DATABASE', encryptionAvailable: true, unreadable: true, securityQuestion: 'Lieblingsfarbe?', securityAnswer: 'Blau' }
  const component = await mountComponent()
  expect(component.find('[data-vf-unreadable]').text()).toContain('cannot be decrypted')
  expect(component.find('[data-vf-form]').exists()).toBe(true)
})
