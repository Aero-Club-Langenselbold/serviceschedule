import { mountSuspended } from '@nuxt/test-utils/runtime'
import { expect, it, vi } from 'vitest'
import Footer from '~/components/footer.vue'
import { forgetModules, useOnly } from '../support-modules'

it('Shows the year of the build and the build number "<ISO date>-<hash>"', async () => {
  const build = useRuntimeConfig().public
  const wrapper = await mountSuspended(Footer)

  expect(build.buildNumber).toMatch(/^\d{4}-\d{2}-\d{2}-[0-9a-f]{7}$/)
  expect(String(build.buildNumber).startsWith(String(build.buildYear))).toBe(true)
  expect(wrapper.text()).toContain(`© ${build.buildYear} ACL Club Management Tool`)
  expect(wrapper.find('[data-testid="build-number"]').text()).toBe(`Build ${build.buildNumber}`)
})

it('Names the club of the session', async () => {
  await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
  useOnly('SCHEDULE')
  expect((await mountSuspended(Footer)).text()).toContain(`${useRuntimeConfig().public.buildYear} Testclub`)
  forgetModules()
})

it('Links legal notice, privacy policy and contact, also without signing in', async () => {
  useUserStore().logout()
  const links = (await mountSuspended(Footer)).findAll('[data-legal-links] a')

  expect(links.map(link => [link.text(), link.attributes('href')])).toEqual([
    ['Legal notice', 'https://ac-langenselbold.de/verein/impressum/'],
    ['Privacy policy', 'https://ac-langenselbold.de/verein/datenschutz/'],
    ['Contact', 'https://ac-langenselbold.de/kontakt/']
  ])
  expect(links.every(link => link.attributes('target') === '_blank')).toBe(true)
})

it('Opens no second tab on a kiosk tablet', async () => {
  const userStore = useUserStore()
  await userStore.loginKiosk({ username: 'testuser', pin: '123456' })
  expect(userStore.isKiosk).toBe(true)

  const links = (await mountSuspended(Footer)).findAll('[data-legal-links] a')
  expect(links).toHaveLength(3)
  expect(links.every(link => link.attributes('target') === undefined)).toBe(true)
  userStore.logout()
})

const reported = () => ((globalThis as any).__apiCalls as { url: string, options: any }[]).filter(call => call.url === '/achievements/privacy-policy')
const click = async (index: number) => {
  const link = (await mountSuspended(Footer)).findAll('[data-legal-links] a')[index]!
  link.element.addEventListener('click', event => event.preventDefault())
  await link.trigger('click')
}

it('Reports opening the privacy policy for the trophy, only while signed in', async () => {
  ;(globalThis as any).__apiCalls = []
  useUserStore().logout()
  await click(1)
  expect(reported()).toHaveLength(0)

  await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
  const before = useAchievementCheck().value
  await click(0)
  await click(2)
  expect(reported()).toHaveLength(0)
  await click(1)
  expect(reported().map(call => call.options)).toEqual([{ method: 'POST', keepalive: true }])
  await vi.waitFor(() => expect(useAchievementCheck().value).toBe(before + 1))
})

it('Reports nothing in a club without trophies', async () => {
  ;(globalThis as any).__apiCalls = []
  await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
  useOnly('SCHEDULE')
  await click(1)
  expect(reported()).toHaveLength(0)
  forgetModules()
})
