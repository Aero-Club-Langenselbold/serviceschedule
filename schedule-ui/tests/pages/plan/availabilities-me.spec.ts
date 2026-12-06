import { mountSuspended } from '@nuxt/test-utils/runtime'
import { expect, it, vi } from 'vitest'
import Mine from '~/pages/plan/availabilities/me/[id].vue'

it ('Tells members without service that they are not on the plans', async () => {
  (globalThis as any).__participantWithoutServices = true
  try {
    await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
    const page = await mountSuspended(Mine, { route: '/plan/availabilities/me/plan1' })
    await vi.waitFor(() => expect(page.find('[data-not-on-schedule]').exists()).toBe(true))
    expect(page.text()).toContain('you are not on the service plans')
    expect(page.find('[data-testid="availability"]').exists()).toBe(false)
  } finally {
    delete (globalThis as any).__participantWithoutServices
  }
})
