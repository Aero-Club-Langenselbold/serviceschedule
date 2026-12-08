import { mountSuspended } from '@nuxt/test-utils/runtime'
import { expect, it, vi } from 'vitest'
import RequestList from '~/pages/request/list.vue'

it ('Opens the entry a notification links to', async () => {
  await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
  const page = await mountSuspended(RequestList, { route: '/request/list?request=rq1', global: { stubs: { RequestComments: true } } })
  await vi.waitFor(() => expect(page.text()).toContain('Login hängt'))
  // the second row is expanded with its description, the first is not
  await vi.waitFor(() => expect(page.text()).toContain('Die Anmeldung hängt'))
  expect(page.text()).not.toContain('Bitte ein dunkles Design')
})
