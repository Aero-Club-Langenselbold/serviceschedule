import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import Invitation from '~/components/admin-access/invitation.vue'
import OwnAccess from '~/components/admin-access/own-access.vue'
import Profile from '~/pages/profile.vue'

const calls = () => (globalThis as any).__apiCalls as { url: string, options: any }[]
const PASSWORD = 'correct horse battery'

beforeEach(() => {
  (globalThis as any).__apiCalls = []
})
afterEach(() => {
  delete (globalThis as any).__adminAccess
  document.body.innerHTML = ''
})

describe('own admin access', () => {
  const mount = async () => {
    const component = await mountSuspended(OwnAccess)
    await flushPromises()
    return component
  }
  const start = async (component: Awaited<ReturnType<typeof mount>>) => {
    await component.find('[data-admin-access-start]').trigger('click')
    await flushPromises()
  }
  const saved = () => calls().find(call => call.url === '/user/me/admin-access' && call.options.method === 'PUT')?.options.body

  it('sets up password and authenticator', async () => {
    const component = await mount()
    expect(component.find('[data-admin-access-state]').text()).toBe('Not set up')
    await start(component)
    expect(component.find('[data-current-password]').exists()).toBe(false)
    expect(component.find('[data-admin-access-save]').attributes('disabled')).toBeDefined()

    await component.find('input[data-password]').setValue(PASSWORD)
    await component.find('input[data-password-confirm]').setValue(PASSWORD)
    await component.find('input[data-authenticator-code]').setValue('123 456')
    await component.find('form').trigger('submit')
    await flushPromises()

    expect(saved()).toEqual({ password: PASSWORD, enrolment: 'v1:own', totp: '123456', currentPassword: null, currentTotp: null })
    expect(component.find('[data-admin-access-state]').text()).toBe('Set up')
    expect(component.find('form').exists()).toBe(false)
  })

  it('asks for the password of a local sign in', async () => {
    (globalThis as any).__adminAccess = { eligible: true, configured: false, passwordRequired: true, encryptionAvailable: true }
    const component = await mount()
    await start(component)
    expect(component.find('input[data-current-password]').exists()).toBe(true)
    expect(component.find('input[data-current-code]').exists()).toBe(false)
  })

  it('changes only the password with the current password and code', async () => {
    (globalThis as any).__adminAccess = { eligible: true, configured: true, passwordRequired: false, encryptionAvailable: true }
    const component = await mount()
    await start(component)
    expect(component.find('[data-authenticator-setup]').exists()).toBe(false)
    await component.find('input[data-password]').setValue(PASSWORD)
    await component.find('input[data-password-confirm]').setValue(PASSWORD)
    await component.find('input[data-current-code]').setValue('654321')
    await component.find('input[data-current-password]').setValue('wrong')
    await component.find('form').trigger('submit')
    await flushPromises()
    expect(component.text()).toContain('The current password or code is wrong')

    ;(globalThis as any).__apiCalls = []
    await component.find('input[data-current-password]').setValue('the old password')
    await component.find('form').trigger('submit')
    await flushPromises()
    expect(saved()).toEqual({ password: PASSWORD, enrolment: null, totp: null, currentPassword: 'the old password', currentTotp: '654321' })
  })

  it('tells that the server has no encryption key', async () => {
    (globalThis as any).__adminAccess = { eligible: true, configured: false, passwordRequired: false, encryptionAvailable: false }
    const component = await mount()
    expect(component.find('[data-admin-access-no-encryption]').exists()).toBe(true)
    expect(component.find('[data-admin-access-start]').exists()).toBe(false)
  })

  it('is part of the personal settings of administrators only', async () => {
    const profile = async (username: string) => {
      await useUserStore().login({ username, password: 'x' })
      const page = await mountSuspended(Profile, { route: '/profile', global: { stubs: { ConfirmationDialog: true } } })
      await flushPromises()
      return page.find('[data-admin-access]').exists()
    }
    expect(await profile('testadmin')).toBe(true)
    expect(await profile('testplatformadmin')).toBe(true)
    expect(await profile('testuser')).toBe(false)
  })
})

describe('link for another administrator', () => {
  const open = async (username: string) => {
    await useUserStore().login({ username, password: 'x' })
    const component = await mountSuspended(Invitation, { props: { userId: 'u9', userLabel: 'Admin, Ada' } })
    await component.find('[data-admin-invitation="u9"]').trigger('click')
    await vi.waitFor(() => expect(document.querySelector('[data-create-invitation]')).not.toBeNull())
    return component
  }

  it('is created on request and shown once', async () => {
    await open('testadmin')
    expect(document.body.textContent).toContain('It does not change an existing one')
    expect(calls().some(call => call.url.endsWith('/admin-invitation'))).toBe(false)

    ;(document.querySelector('[data-create-invitation]') as HTMLElement).click()
    await vi.waitFor(() => expect(document.querySelector('input[data-invitation-link]')).not.toBeNull())
    expect(calls().find(call => call.url === '/user/u9/admin-invitation')!.options.method).toBe('POST')
    // in the fragment, so it never reaches a web server
    expect((document.querySelector('input[data-invitation-link]') as HTMLInputElement).value).toMatch(/\/login\/setup#token=one-time-token$/)
  })

  it('tells super administrators that it resets an existing access', async () => {
    await open('testsuperadmin')
    expect(document.body.textContent).toContain('the link resets it')
  })
})
