import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import Index from '~/pages/index.vue'
import Profile from '~/pages/profile.vue'
import Settings from '~/pages/settings.vue'
import Kiosk from '~/pages/kiosk.vue'
import Maintenance from '~/pages/maintenance/index.vue'
import MemberList from '~/pages/members/list.vue'
import Winch from '~/pages/maintenance/winch/index.vue'
import NavMenu from '~/components/nav-menu.vue'
import { forgetModules, useOnly } from '../support-modules'

/** What a club does not use is hidden everywhere. */
const stubs = { ConfirmationDialog: true }
const calls = () => ((globalThis as any).__apiCalls as { url: string }[]).map(call => call.url)
const login = async (username: string, ...modules: Parameters<typeof useOnly>) => {
  ;(globalThis as any).__modules = modules
  await useUserStore().login({ username, password: 'x' })
  useOnly(...modules)
  ;(globalThis as any).__apiCalls = []
}
const links = (page: Awaited<ReturnType<typeof mountSuspended>>) => page.findAll('a').map(link => link.attributes('href'))

afterEach(() => {
  delete (globalThis as any).__modules
  storeKioskOperation(null)
  useKioskOperation().value = null
  forgetModules()
})

describe('a club with few modules', () => {
  it('has only the menus it needs', async () => {
    await login('testadmin', 'WINCH')
    const html = (await mountSuspended(NavMenu)).html()
    expect(html).toContain('Members')
    expect(html).toContain('Operations')
    for (const missing of ['Service Plans', 'Alarm system', 'Statistics']) expect(html).not.toContain(missing)
  })

  it('links only its areas on the home page', async () => {
    await login('testadmin', 'WINCH')
    expect(links(await mountSuspended(Index))).toEqual(['/maintenance/winch', '/members/list', '/service/list', '/maintenance', '/maintenance/logbook', '/request/list', '/users/list'])
    await login('testuser', 'INVENTORY', 'DEFECTS')
    expect(links(await mountSuspended(Index))).toEqual(['/maintenance/defects', '/maintenance/logbook', '/maintenance/inventory', '/request/list'])
  })

  it('keeps the member statuses in the tab of the club without service plans', async () => {
    await login('testadmin', 'WINCH')
    const page = await mountSuspended(Settings, { route: '/settings', global: { stubs } })
    expect(page.findAll('[role="tab"]').map(tab => tab.text())).toEqual(['Club', 'Winch book', 'Operations'])
    expect(page.find('[data-member-statuses]').exists()).toBe(true)
  })

  it('lists its members without service plans', async () => {
    await login('testadmin', 'DEFECTS')
    const page = await mountSuspended(MemberList)
    await flushPromises()
    expect(page.find('[data-open-service-range-bulk]').exists()).toBe(false)
    expect(page.find('[data-service-badges]').exists()).toBe(false)
    expect(page.find('[data-schedule-state]').exists()).toBe(false)
    expect(calls()).not.toContain('/service/list')
  })

  it('keeps its equipment without boards', async () => {
    await login('testoperationsadmin', 'CHECKLISTS')
    const page = await mountSuspended(Maintenance, { global: { stubs } })
    await flushPromises()
    expect(page.find('h1').text()).toBe('Aircraft & equipment')
    expect(page.find('[data-add-aircraft]').exists()).toBe(true)
    expect(page.find('[data-edit-aircraft]').exists()).toBe(true)
    expect(links(page).filter(href => href?.startsWith('/maintenance/'))).toEqual([])
    expect(calls()).not.toContain('/maintenance/workshop')
  })

  it('has no kiosk areas of other modules and no PIN without any', async () => {
    useKioskOperation().value = 'workshop'
    await useUserStore().loginKiosk({ username: 'testuser', pin: '123456' })
    useOnly('CHECKLISTS', 'DEFECTS')
    const kiosk = await mountSuspended(Kiosk, { route: '/kiosk' })
    // the operation of the device is not used any more: another one is offered
    expect(kiosk.find('[data-kiosk-no-operation]').exists()).toBe(true)
    expect(kiosk.findAll('[data-kiosk-operation]').map(item => item.attributes('data-kiosk-operation'))).toEqual(['flight'])

    await login('testuser', 'SCHEDULE')
    expect((await mountSuspended(Profile)).find('[data-kiosk-section]').exists()).toBe(false)
  })

  it('writes the winch book without the modules next to it', async () => {
    await login('testadmin', 'WINCH')
    const page = await mountSuspended(Winch, { global: { stubs } })
    await flushPromises()
    for (const part of ['[data-winch-defects]', '[data-winch-inventory]', '[data-winch-checklists]']) expect(page.find(part).exists()).toBe(false)
    await vi.waitFor(() => expect(page.find('[data-settings-link]').exists()).toBe(true))
    expect(calls().some(url => url.startsWith('/maintenance/defects') || url.startsWith('/operations'))).toBe(false)
  })
})
