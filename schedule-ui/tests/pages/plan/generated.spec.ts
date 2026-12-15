import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { afterEach, expect, it } from 'vitest'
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

afterEach(() => {
    delete (globalThis as any).__dayComments
    delete (globalThis as any).__planClosed
})

it('shows the comments on days and highlights their rows', async () => {
    await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
    const page = await mountSuspended(GeneratedPlan, { route: '/plan/generated/p-paged' })
    await flushPromises()

    const rows = page.findAll('tbody tr')
    const commented = rows.find(tr => tr.text().includes('Member, P2'))!
    expect(commented.text()).toContain('Vereinsfest am Platz')
    expect(commented.classes()).toContain('bg-warning/10')
    expect(rows.find(tr => tr.text().includes('Member, P1'))!.classes()).not.toContain('bg-warning/10')
    // members only read them
    expect(page.find('button[aria-label="Add a comment on the day"]').exists()).toBe(false)
})

it('lets schedule administrators add, change and remove comments on days', async () => {
    await useUserStore().login({ username: 'testadmin', password: 'howwouldiknow' })
    const page = await mountSuspended(GeneratedPlan, { route: '/plan/generated/p-paged' })
    await flushPromises()

    // add one to the first day
    const first = () => page.findAll('tbody tr').find(tr => tr.text().includes('Member, P1'))!
    await first().find('button[aria-label="Add a comment on the day"]').trigger('click')
    await flushPromises()
    await first().find('textarea').setValue('  Flugbetrieb erst ab 14 Uhr ')
    await first().find('button[aria-label="Save comment"]').trigger('click')
    await flushPromises()

    expect(first().find('textarea').exists()).toBe(false)
    expect(first().find('[data-day-comment="2030-05-01"]').text()).toBe('Flugbetrieb erst ab 14 Uhr')
    expect(first().classes()).toContain('bg-warning/10')
    expect(page.text()).toContain('Comment saved.')

    // saving it empty removes it
    await first().find('button[aria-label="Edit the comment on the day"]').trigger('click')
    await flushPromises()
    expect((first().find('textarea').element as HTMLTextAreaElement).value).toBe('Flugbetrieb erst ab 14 Uhr')
    await first().find('textarea').setValue('')
    await first().find('button[aria-label="Save comment"]').trigger('click')
    await flushPromises()

    expect(first().find('[data-day-comment]').exists()).toBe(false)
    expect(first().classes()).not.toContain('bg-warning/10')
    expect(page.text()).toContain('Comment removed.')
})

it('only shows a closed plan, also to schedule administrators', async () => {
    ;(globalThis as any).__planClosed = true
    await useUserStore().login({ username: 'testadmin', password: 'howwouldiknow' })
    const page = await mountSuspended(GeneratedPlan, { route: '/plan/generated/p-paged' })
    await flushPromises()

    expect(page.text()).toContain('Member, P1')
    expect(page.find('[data-plan-closed]').exists()).toBe(true)
    expect(page.find('button[aria-label="Edit"]').exists()).toBe(false)
    expect(page.find('button[aria-label="Add a comment on the day"]').exists()).toBe(false)
})
