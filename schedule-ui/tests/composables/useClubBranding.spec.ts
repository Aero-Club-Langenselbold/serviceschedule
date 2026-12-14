import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { expect, it, vi } from 'vitest'
import AppPage from '~/components/app-page.vue'
import { forgetModules, useOnly } from '../support-modules'

it('names page, club and application in the title of the window', async () => {
  await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
  await mountSuspended({ setup: () => { useClubBranding() }, render: () => null })
  // it asks for the profile at once, without an answer here
  await flushPromises()
  useOnly('DEFECTS')
  const page = await mountSuspended(AppPage, { props: { title: 'Defect book' } })
  await vi.waitFor(() => expect(document.title).toBe('Defect book · TC · ACL CMT'))
  // the home page
  await page.setProps({ title: 'Welcome to Testclub', documentTitle: '' })
  await vi.waitFor(() => expect(document.title).toBe('TC · ACL CMT'))
  forgetModules()
  await vi.waitFor(() => expect(document.title).toBe('ACL CMT'))
})
