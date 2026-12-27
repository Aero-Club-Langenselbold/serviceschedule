import { mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, expect, it, vi } from 'vitest'
import Import from '~/pages/members/import.vue'

const calls = () => (globalThis as any).__apiCalls as { url: string, options: any }[]

const mountImport = async (vfLogin: boolean) => {
  (globalThis as any).__vfLogin = vfLogin
  await useUserStore().login({ username: 'testadmin', password: 'howwouldiknow' })
  await useLoginOptionsStore().fetchLoginOptions()
  return mountSuspended(Import, { route: '/members/import' })
}

afterEach(() => {
  delete (globalThis as any).__vfLogin
  delete (globalThis as any).__vfSessionExpired
})

const useCredentials = async (page: Awaited<ReturnType<typeof mountImport>>) => {
  await page.find('[data-vf-import-mode]').trigger('click')
  await vi.waitFor(() => expect(page.find('input[data-vf-import-input="password"]').exists()).toBe(true))
}

it ('Fetches the member list with the session of the sign in, without credentials', async () => {
  const page = await mountImport(true)
  expect(page.find('input[data-vf-import-input="password"]').exists()).toBe(false)
  expect(page.find('[data-vf-import-submit]').text()).toContain('Fetch members with my sign in')

  await page.find('[data-vf-import]').trigger('submit')

  await vi.waitFor(() => expect(page.find('[data-vf-mappings]').exists()).toBe(true))
  const sent = calls().filter(call => call.url === '/participant/import/vereinsflieger').pop()!
  expect(sent.options.body).toEqual({})
})

it ('Asks for the credentials once the Vereinsflieger session has ended', async () => {
  (globalThis as any).__vfSessionExpired = true
  const page = await mountImport(true)
  await page.find('[data-vf-import]').trigger('submit')

  await vi.waitFor(() => expect(page.text()).toContain('Your Vereinsflieger session has expired'))
  expect(page.find('input[data-vf-import-input="password"]').exists()).toBe(true)
  await page.find('input[data-vf-import-input="password"]').setValue('secret')
  await page.find('[data-vf-import]').trigger('submit')
  await vi.waitFor(() => expect(page.find('[data-vf-mappings]').exists()).toBe(true))
  expect(calls().filter(call => call.url === '/participant/import/vereinsflieger').pop()!.options.body)
    .toEqual({ username: 'testadmin', password: 'secret', authSecret: null })
})

it ('Offers the Vereinsflieger import only with an API key', async () => {
  const page = await mountImport(false)
  expect(page.find('[data-csv-import]').exists()).toBe(true)
  expect(page.find('[data-vf-import]').exists()).toBe(false)
})

it ('Fetches the member list and shows it like a CSV import, with mapping and skipped members', async () => {
  const page = await mountImport(true)
  expect(page.find('[data-vf-import]').exists()).toBe(true)
  await useCredentials(page)
  // the signed in user is preset, nothing can be sent without password
  expect((page.find('input[data-vf-import-input="username"]').element as HTMLInputElement).value).toBe('testadmin')
  expect(page.find('[data-vf-import-submit]').attributes('disabled')).toBeDefined()

  await page.find('input[data-vf-import-input="password"]').setValue('secret')
  await page.find('input[data-vf-import-input="authSecret"]').setValue('123456')
  await page.find('[data-vf-import]').trigger('submit')

  await vi.waitFor(() => expect(page.find('[data-vf-mappings]').exists()).toBe(true))
  const sent = calls().filter(call => call.url === '/participant/import/vereinsflieger').pop()!
  expect(sent.options.body).toEqual({ username: 'testadmin', password: 'secret', authSecret: '123456' })
  expect(page.find('[data-vf-mappings]').text()).toContain('Windenfahrer')
  expect(page.find('[data-vf-mappings]').text()).toContain('no service')
  // the members not imported are hidden until asked for
  expect(page.find('[data-vf-skipped]').text()).toContain('Show members not imported (2)')
  expect(page.find('[data-vf-skipped]').text()).not.toContain('Muster, Erika')
  await page.find('[data-vf-skipped-toggle]').trigger('click')
  expect(page.find('[data-vf-skipped]').text()).toContain('Muster, Erika')
  expect(page.find('[data-vf-skipped]').text()).toContain('no e-mail address')
  expect(page.find('[data-vf-skipped]').text()).toContain('left the club · Fördernd')
  expect(page.text()).toContain('daisy@test.de')
  expect(page.text()).toContain('Member since')
  // the password is forgotten after use
  expect((page.find('input[data-vf-import-input="password"]').element as HTMLInputElement).value).toBe('')
})

it ('Explains a failed sign in and a missing right', async () => {
  const page = await mountImport(true)
  await useCredentials(page)
  await page.find('input[data-vf-import-input="password"]').setValue('wrong')
  await page.find('[data-vf-import]').trigger('submit')
  await vi.waitFor(() => expect(page.text()).toContain('The sign in at Vereinsflieger failed'))

  await page.find('input[data-vf-import-input="username"]').setValue('noright@test.de')
  await page.find('input[data-vf-import-input="password"]').setValue('secret')
  await page.find('[data-vf-import]').trigger('submit')
  await vi.waitFor(() => expect(page.text()).toContain('may not read the member list'))
})

it ('Takes over all new and changed participants with one click', async () => {
  const page = await mountImport(true)
  await page.find('[data-vf-import]').trigger('submit')
  await vi.waitFor(() => expect(page.find('[data-accept-all]').exists()).toBe(true))
  expect(page.find('[data-accept-all]').text()).toContain('Accept all (2)')

  await page.find('[data-accept-all]').trigger('click')
  await vi.waitFor(() => expect(document.querySelector('[data-accept-all-confirm]')).not.toBeNull())
  ;(document.querySelector('[data-accept-all-confirm]') as HTMLButtonElement).click()

  await vi.waitFor(() => expect(page.find('[data-accept-all-box]').exists()).toBe(false))
  const sent = calls().filter(call => call.url === '/participant/import/accept').pop()!
  expect(sent.options.body.participants).toEqual([
    { firstname: 'Daisy', lastname: 'Duck', email: 'daisy@test.de', dateOfBirth: '1940-01-01', mobileNumber: '0173 1234567', phoneNumber: null, memberSince: '2015-03-01', memberStatus: 'Aktiv', serviceIds: ['svc1'] },
    { firstname: 'Donald', lastname: 'Duck', email: 'donald@test.de', dateOfBirth: '1940-01-01', mobileNumber: null, phoneNumber: null, memberSince: '1950-01-01', memberStatus: 'Aktiv', serviceIds: ['svc1'] }
  ])
  expect(sent.options.body.userEmails).toEqual([])
  // taken over: no longer listed as changes, only the member missing in the import is left
  expect(page.findAll('[data-row-kind]').map(badge => badge.attributes('data-row-kind'))).toEqual(['missing'])
  expect(page.find('[data-unchanged-toggle]').text()).toContain('Show unchanged members (3)')
})

it ('Takes over selected members that were not imported', async () => {
  const page = await mountImport(true)
  await page.find('[data-vf-import]').trigger('submit')
  await vi.waitFor(() => expect(page.find('[data-vf-skipped-toggle]').exists()).toBe(true))
  await page.find('[data-vf-skipped-toggle]').trigger('click')

  // without e-mail nothing can be taken over
  expect(page.find('[data-vf-skipped-select="0"]').attributes('disabled')).toBeDefined()
  expect(page.find('[data-vf-skipped-accept]').attributes('disabled')).toBeDefined()
  await page.find('[data-vf-skipped-select="1"]').trigger('click')
  await vi.waitFor(() => expect(page.find('[data-vf-skipped-accept]').attributes('disabled')).toBeUndefined())
  expect(page.find('[data-vf-skipped-accept]').text()).toContain('Take over selected (1)')

  await page.find('[data-vf-skipped-accept]').trigger('click')
  await vi.waitFor(() => expect(page.find('[data-vf-skipped]').text()).not.toContain('Gönner, Gerd'))
  const sent = calls().filter(call => call.url === '/participant/import/accept').pop()!
  expect(sent.options.body.participants).toEqual([{
    firstname: 'Gerd', lastname: 'Gönner', email: 'gerd@test.de', dateOfBirth: '1940-01-01', mobileNumber: null, phoneNumber: null, memberSince: null, memberStatus: 'Fördernd', serviceIds: []
  }])
})

it ('Lists only members with changes and shows the unchanged ones on demand', async () => {
  const page = await mountImport(true)
  await page.find('[data-vf-import]').trigger('submit')
  await vi.waitFor(() => expect(page.find('[data-row-kind]').exists()).toBe(true))

  expect(page.findAll('[data-row-kind]').map(badge => badge.attributes('data-row-kind'))).toEqual(['new', 'updated', 'missing'])
  expect(page.text()).not.toContain('mickey@test.de')

  await page.find('[data-unchanged-toggle]').trigger('click')
  await vi.waitFor(() => expect(page.text()).toContain('mickey@test.de'))
  expect(page.findAll('[data-row-kind]').map(badge => badge.attributes('data-row-kind'))).toEqual(['new', 'updated', 'missing', 'unchanged'])
  expect(page.find('[data-unchanged-toggle]').text()).toContain('Hide unchanged members (1)')
})

it ('Shows what the import changes, also changes made in the member list', async () => {
  const page = await mountImport(true)
  await page.find('[data-vf-import]').trigger('submit')
  await vi.waitFor(() => expect(page.find('[data-changed-field]').exists()).toBe(true))

  // Donald was set to "Passiv" without service by hand, Vereinsflieger says "Aktiv" with the function Flugleiter
  const changed = page.findAll('[data-changed-field]')
  expect(changed.map(cell => cell.attributes('data-changed-field'))).toEqual(['memberStatus', 'services'])
  expect(changed[0]!.find('.line-through').text()).toBe('Passiv')
  expect(changed[0]!.find('.font-semibold').text()).toBe('Aktiv')
  expect(changed[1]!.find('.line-through').text()).toBe('–')
  expect(changed[1]!.find('.font-semibold').text()).toBe('Flugleiter')
})

it ('Takes over one changed member, which leaves the changes', async () => {
  const page = await mountImport(true)
  await page.find('[data-vf-import]').trigger('submit')
  await vi.waitFor(() => expect(page.find('[data-accept-row="donald@test.de"]').exists()).toBe(true))

  await page.find('[data-accept-row="donald@test.de"]').trigger('click')

  await vi.waitFor(() => expect(page.find('[data-accept-row="donald@test.de"]').exists()).toBe(false))
  const sent = calls().filter(call => call.url === '/participant/import/accept').pop()!
  expect(sent.options.body.participants.map((participant: any) => participant.email)).toEqual(['donald@test.de'])
  expect(page.find('[data-accept-all]').text()).toContain('Accept all (1)')
})

it ('Says so when the import contains no changes', async () => {
  const page = await mountImport(true)
  await page.find('[data-vf-import]').trigger('submit')
  await vi.waitFor(() => expect(page.find('[data-remove-row="goofy@test.de"]').exists()).toBe(true))
  await page.find('[data-accept-row="daisy@test.de"]').trigger('click')
  await vi.waitFor(() => expect(page.find('[data-accept-row="daisy@test.de"]').exists()).toBe(false))
  await page.find('[data-accept-row="donald@test.de"]').trigger('click')
  await vi.waitFor(() => expect(page.find('[data-accept-row="donald@test.de"]').exists()).toBe(false))
  await page.find('[data-remove-row="goofy@test.de"]').trigger('click')

  await vi.waitFor(() => expect(page.find('[data-no-changes]').exists()).toBe(true))
  expect(calls().some(call => call.url === '/participant/delete/p3' && call.options.method === 'DELETE')).toBe(true)
})

it ('Gives members without changes their user, too', async () => {
  (globalThis as any).__usersMissing = ['dagobert@test.de']
  try {
    const page = await mountImport(true)
    await page.find('[data-vf-import]').trigger('submit')
    await vi.waitFor(() => expect(page.find('[data-users-missing]').exists()).toBe(true))
    expect(page.find('[data-users-missing]').text()).toBe('1 member without changes has no user yet.')
    expect(page.find('[data-accept-all]').text()).toContain('Accept all (3)')
    await page.find('[data-accept-all]').trigger('click')
    await vi.waitFor(() => expect(document.querySelector('[data-accept-all-confirm]')).not.toBeNull())
    ;(document.querySelector('[data-accept-all-confirm]') as HTMLButtonElement).click()
    await vi.waitFor(() => expect(page.find('[data-accept-all-box]').exists()).toBe(false))
    expect(calls().filter(call => call.url === '/participant/import/accept').pop()!.options.body.userEmails).toEqual(['dagobert@test.de'])
  } finally {
    delete (globalThis as any).__usersMissing
  }
})
