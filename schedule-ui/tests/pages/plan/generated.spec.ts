import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { expect, it } from 'vitest'
import GeneratedPlan from '~/pages/plan/generated/[id].vue'

it('keeps the entries of removed participants with their name, or as unknown user', async () => {
    await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
    const page = await mountSuspended(GeneratedPlan, { route: '/plan/generated/p-removed' })
    await flushPromises()

    const text = page.text()
    expect(text).toContain('Muster, Max')
    expect(text).toContain('Albers, Anna')
    expect(text).toContain('Unknown user')
    expect(text).not.toContain('null')
})
