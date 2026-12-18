import { mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, expect, it } from 'vitest'
import Events from '~/pages/events/index.vue'
import Index from '~/pages/index.vue'
import NavMenu from '~/components/nav-menu.vue'
import { event, forgetEvents, useEventsOf } from '../support-events'
import { forgetModules, useOnly } from '../support-modules'

afterEach(() => {
  forgetModules()
  forgetEvents()
})

it('tells that there are no events yet', async () => {
  await useUserStore().login({ username: 'testuser', password: 'x' })
  const page = await mountSuspended(Events)
  expect(page.find('h1').text()).toBe('Events')
  expect(page.find('[data-no-events]').text()).toContain('No events yet')
  expect(page.find('[data-add-event]').exists()).toBe(false)
})

it('groups the events, the latest past one first, without management for members', async () => {
  useEventsOf(event('old', 'ENDED'), event('older', 'ENDED'), event('next', 'PLANNED', { endsAt: '2027-03-05T22:00:00', location: 'Clubhouse' }), event('now', 'RUNNING'))
  await useUserStore().login({ username: 'testuser', password: 'x' })
  const page = await mountSuspended(Events)
  expect(page.findAll('[data-event-group]').map(group => group.attributes('data-event-group'))).toEqual(['RUNNING', 'PLANNED', 'ENDED'])
  expect(page.findAll('[data-event-group="ENDED"] [data-event]').map(card => card.attributes('data-event'))).toEqual(['older', 'old'])
  const next = page.find('[data-event="next"]').text()
  for (const part of ['Event next', '03/05/2027', '07:00', '10:00', 'Clubhouse']) expect(next).toContain(part)
  expect(page.find('[data-manage-event]').exists()).toBe(false)
})

it('lets event administrators create and manage events', async () => {
  useEventsOf(event('planned', 'PLANNED'))
  await useUserStore().login({ username: 'testeventadmin', password: 'x' })
  const page = await mountSuspended(Events)
  expect(page.find('[data-add-event]').exists()).toBe(true)
  expect(page.find('[data-event="planned"] [data-manage-event]').attributes('href')).toBe('/events/planned/manage')
})

it('leads every member to the events from menu and home page, only with the module', async () => {
  await useUserStore().login({ username: 'testuser', password: 'x' })
  for (const [modules, there] of [[['EVENTS'], true], [['DEFECTS'], false]] as const) {
    useOnly(...modules)
    for (const component of [NavMenu, Index]) {
      const links = (await mountSuspended(component)).findAll('a').map(link => link.attributes('href'))
      expect(links.includes('/events')).toBe(there)
    }
  }
})
