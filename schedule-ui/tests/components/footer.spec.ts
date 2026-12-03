import { mountSuspended } from '@nuxt/test-utils/runtime'
import { expect, it } from 'vitest'
import Footer from '~/components/footer.vue'

it('Shows the year of the build and the build number "<ISO date>-<hash>"', async () => {
  const build = useRuntimeConfig().public
  const wrapper = await mountSuspended(Footer)

  expect(build.buildNumber).toMatch(/^\d{4}-\d{2}-\d{2}-[0-9a-f]{7}$/)
  expect(String(build.buildNumber).startsWith(String(build.buildYear))).toBe(true)
  expect(wrapper.text()).toContain(`© ${build.buildYear} Aero Club Langenselbold`)
  expect(wrapper.find('[data-testid="build-number"]').text()).toBe(`Build ${build.buildNumber}`)
})
