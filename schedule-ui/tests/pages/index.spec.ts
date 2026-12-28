import { mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, expect, it } from 'vitest'
import Index from '~/pages/index.vue'
import { forgetModules, useOnly } from '../support-modules'

const login = (credentials: { username: string, password: string }) => useUserStore().login(credentials)

const rolesOf = (index: { findAll: (selector: string) => { text: () => string }[] }) => index.findAll('[data-own-role]').map(role => role.text())

it ('Shows the roles of a member without explaining them', async () => {
  (globalThis as any).__operationsAccess = { flightOperations: true, checklistApproval: true, settings: false, flightDirector: true, flightInstructor: true }
  await login({username: "testuser", password: "howwouldiknow"})

  const index = await mountSuspended(Index)
  expect(index.html()).toContain('Welcome to ACL Club Management Tool')
  expect(rolesOf(index)).toEqual(['Flight director', 'Flight instructor', 'Winch driver'])
  expect(index.text()).not.toContain('logged in as')
})

it ('Calls who has no other role a member', async () => {
  (globalThis as any).__winchNoAccess = true
  await login({username: "testuser", password: "howwouldiknow"})

  expect(rolesOf(await mountSuspended(Index))).toEqual(['Member'])
})

it ('Shows administrators as such, not what they may do anyway', async () => {
  (globalThis as any).__winchNoAccess = true
  // the rights of an administrator open the operations, but they are no flight director
  ;(globalThis as any).__operationsAccess = { flightOperations: true, checklistApproval: true, settings: true, flightDirector: false, flightInstructor: false }
  await login({username: "testadmin", password: "howwouldiknow"})

  const index = await mountSuspended(Index)
  expect(rolesOf(index)).toEqual(['Administrator'])
  expect(index.find('[data-not-linked]').exists()).toBe(false)
})

it ('Shows the rights granted to a member as roles', async () => {
  (globalThis as any).__winchNoAccess = true
  await login({username: "testoperationsadmin", password: "howwouldiknow"})

  expect(rolesOf(await mountSuspended(Index))).toEqual(['Operations admin'])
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
  delete (globalThis as any).__operationsAccess
})

it ('Greets with the name of the club and only tells about what it uses', async () => {
  await login({username: "testuser", password: "howwouldiknow"})
  useOnly('MAINTENANCE')
  const index = await mountSuspended(Index)
  expect(index.find('h1').text()).toBe('Welcome to Testclub')
  expect(rolesOf(index)).toEqual(['Member'])
  forgetModules()
})
