import { mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, expect, it } from 'vitest'
import Index from '~/pages/index.vue'
import { forgetModules, useOnly } from '../support-modules'

const login = (credentials: { username: string, password: string }) => useUserStore().login(credentials)

it ('Shows the correct user information', async () => {
    await login({username: "testuser", password: "howwouldiknow"})

    const index = await mountSuspended(Index)
    expect(index.html()).toContain('Welcome to ACL Club Management Tool')
    expect(index.html()).toContain('You are logged in as a user and can therefore view service plans and enter your own availability.')
})

it ('Shows the correct admin information', async () => {
  await login({username: "testadmin", password: "howwouldiknow"})

  const index = await mountSuspended(Index)
  expect(index.html()).toContain('Welcome to ACL Club Management Tool')
  expect(index.html()).toContain('You are logged in as an administrator and can therefore use all functions.')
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

it ('Greets with the name of the club and only tells about what it uses', async () => {
  await login({username: "testuser", password: "howwouldiknow"})
  useOnly('MAINTENANCE')
  const index = await mountSuspended(Index)
  expect(index.find('h1').text()).toBe('Welcome to Testclub')
  expect(index.text()).not.toContain('service plans')
  forgetModules()
})
