import { mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, expect, it } from 'vitest'
import Events from '~/pages/events/index.vue'
import Index from '~/pages/index.vue'
import NavMenu from '~/components/nav-menu.vue'
import { forgetModules, useOnly } from '../support-modules'

afterEach(forgetModules)

it('tells that there are no events yet', async () => {
  await useUserStore().login({ username: 'testuser', password: 'x' })
  const page = await mountSuspended(Events)
  expect(page.find('h1').text()).toBe('Events')
  expect(page.find('[data-no-events]').text()).toContain('No events yet')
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
