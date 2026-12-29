import { afterEach, expect, it } from 'vitest'
import { forgetModules, useOnly } from '../support-modules'

const RIGHTS = ['canManageSchedule', 'canManageServices', 'canManageMembers', 'canManageAlarm', 'canManageMaintenance', 'canManageOperations', 'canManageAircraft',
  'canManageWinch', 'canManageWinchTraining', 'canManageEvents', 'canManageFlightPreparation', 'canUseWinch', 'canSeeStatistics', 'canSeeSettings'] as const

afterEach(forgetModules)

const held = () => RIGHTS.filter(right => useUserStore()[right])

it('counts the rights of an administrator only with the modules of the club', async () => {
  await useUserStore().login({ username: 'testadmin', password: 'x' })
  expect(held()).toEqual([...RIGHTS])
  useOnly()
  expect(held()).toEqual(['canManageMembers', 'canSeeSettings'])
  // the services tell who drives the winch
  useOnly('WINCH')
  expect(held()).toEqual(['canManageServices', 'canManageMembers', 'canManageMaintenance', 'canManageOperations', 'canManageAircraft', 'canManageWinch', 'canManageWinchTraining', 'canUseWinch', 'canSeeSettings'])
  useOnly('INVENTORY')
  expect(held()).toEqual(['canManageMembers', 'canManageMaintenance', 'canSeeSettings'])
  useOnly('FLIGHT_PREPARATION')
  expect(held()).toEqual(['canManageMembers', 'canManageFlightPreparation', 'canSeeSettings'])
  useOnly('EVENTS')
  expect(held()).toEqual(['canManageMembers', 'canManageEvents', 'canSeeSettings'])
})

it('offers the evaluations of the used modules, none without statistics', async () => {
  await useUserStore().login({ username: 'testadmin', password: 'x' })
  useOnly('STATISTICS', 'INVENTORY', 'SCHEDULE')
  expect(useUserStore().statisticsAreas).toEqual(['defects', 'schedule'])
  useOnly('INVENTORY', 'SCHEDULE')
  expect(useUserStore().statisticsAreas).toEqual([])
  useOnly('STATISTICS')
  expect(useUserStore().canSeeStatistics).toBe(false)
})

it('never opens the winch book without its module', async () => {
  useOnly('SCHEDULE')
  ;(globalThis as any).__apiCalls = []
  await useUserStore().login({ username: 'testuser', password: 'x' })
  expect(useUserStore().winchAccess).toBe(false)
  expect((globalThis as any).__apiCalls.some((call: { url: string }) => call.url === '/maintenance/winch/access')).toBe(false)
})
