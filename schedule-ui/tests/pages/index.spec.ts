import { mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, expect, it } from 'vitest'
import Index from '~/pages/index.vue'

const login = (credentials: { username: string, password: string }) => useUserStore().login(credentials)

it ('Shows the correct user information', async () => {
    await login({username: "testuser", password: "howwouldiknow"})

    const index = await mountSuspended(Index)
    expect(index.html()).toContain('Welcome to the Member Area of the ACL')
    expect(index.html()).toContain('You are logged in as a user and can therefore view service plans and enter your own availability.')
})

it ('Shows the correct admin information', async () => {
  await login({username: "testadmin", password: "howwouldiknow"})

  const index = await mountSuspended(Index)
  expect(index.html()).toContain('Welcome to the Member Area of the ACL')
  expect(index.html()).toContain('You are logged in as an administrator and can therefore use all functions of the Member Area.')
})

it ('Links the winch book first', async () => {
  await login({username: "testuser", password: "howwouldiknow"})

  const index = await mountSuspended(Index)
  expect(index.findAll('a').map(link => link.attributes('href'))[0]).toBe('/maintenance/winch')
})

it ('Leaves the winch book out for members who are no winch drivers', async () => {
  (globalThis as any).__winchNoAccess = true
  await login({username: "testuser", password: "howwouldiknow"})

  const index = await mountSuspended(Index)
  expect(index.findAll('a').map(link => link.attributes('href'))).not.toContain('/maintenance/winch')
})

afterEach(() => {
  delete (globalThis as any).__winchNoAccess
})
