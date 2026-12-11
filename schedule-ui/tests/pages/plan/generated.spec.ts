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

it('stays on the page of the table after an entry was saved', async () => {
    await useUserStore().login({ username: 'testadmin', password: 'howwouldiknow' })
    const page = await mountSuspended(GeneratedPlan, { route: '/plan/generated/p-paged' })
    await flushPromises()
    expect(page.text()).toContain('Member, P1')
    expect(page.text()).not.toContain('Member, P6')

    // second page
    page.findComponent({ name: 'UPagination' }).vm.$emit('update:page', 2)
    await flushPromises()
    expect(page.text()).toContain('Member, P6')
    expect(page.text()).not.toContain('Member, P1')

    // edit and save the entry of P6
    const row = page.findAll('tbody tr').find(tr => tr.text().includes('Member, P6'))!
    await row.find('button[aria-label="Edit"]').trigger('click')
    await flushPromises()
    await page.find('tbody button[aria-label="Save"]').trigger('click')
    await flushPromises()

    expect(page.text()).toContain('Member, P6')
    expect(page.text()).not.toContain('Member, P1')
    expect(page.findComponent({ name: 'UPagination' }).props('page')).toBe(2)
})
