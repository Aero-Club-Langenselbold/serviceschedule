import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { afterEach, expect, it } from 'vitest'
import PlanDetails from '~/pages/plan/details/[id].vue'

afterEach(() => {
    delete (globalThis as any).__dayComments
    delete (globalThis as any).__savedServiceDates
})

const mountDetails = async () => {
    await useUserStore().login({ username: 'testadmin', password: 'howwouldiknow' })
    const page = await mountSuspended(PlanDetails, { route: '/plan/details/p-details' })
    await flushPromises()
    return page
}

it('shows the comment of a day in its card and highlights it', async () => {
    ;(globalThis as any).__dayComments = { '2030-05-04': 'Vereinsfest am Platz' }
    const page = await mountDetails()

    const cards = page.findAll('li')
    expect(cards).toHaveLength(2)
    expect((page.find('[data-day-comment-input="2030-05-04"]').element as HTMLTextAreaElement).value).toBe('Vereinsfest am Platz')
    expect(cards[0]!.classes()).toContain('bg-warning/10')
    expect((page.find('[data-day-comment-input="2030-05-11"]').element as HTMLTextAreaElement).value).toBe('')
    expect(cards[1]!.classes()).not.toContain('bg-warning/10')
})

it('saves the comments together with the dates', async () => {
    ;(globalThis as any).__dayComments = { '2030-05-04': 'Vereinsfest am Platz' }
    const page = await mountDetails()

    await page.find('[data-day-comment-input="2030-05-11"]').setValue('  Flugbetrieb erst ab 14 Uhr ')
    await page.findAll('button').find(button => button.text() === 'Save')!.trigger('click')
    await flushPromises()

    expect((globalThis as any).__dayComments).toEqual({ '2030-05-04': 'Vereinsfest am Platz', '2030-05-11': 'Flugbetrieb erst ab 14 Uhr' })
})

it('removes the comment of a removed date and of an emptied field', async () => {
    ;(globalThis as any).__dayComments = { '2030-05-04': 'Vereinsfest am Platz', '2030-05-11': 'Kein Flugbetrieb' }
    const page = await mountDetails()

    await page.find('[data-day-comment-input="2030-05-11"]').setValue('   ')
    await page.findAll('li')[0]!.find('button[aria-label="Delete"]').trigger('click')
    await page.findAll('button').find(button => button.text() === 'Save')!.trigger('click')
    await flushPromises()

    expect((globalThis as any).__dayComments).toEqual({})
})

it('keeps the way back to the plan list next to the floating save button', async () => {
    const page = await mountDetails()

    const back = page.find('a[href="/plan/list"]')
    expect(back.exists()).toBe(true)
    expect(back.classes()).toContain('fixed')
    expect(back.attributes('aria-label')).toBe('Back to list')
})

it('sends the dates as plain days', async () => {
    const page = await mountDetails()
    await page.findAll('button').find(button => button.text() === 'Save')!.trigger('click')
    await flushPromises()

    const sent = JSON.parse((globalThis as any).__savedServiceDates)
    expect(sent.map((entry: { date: string }) => entry.date)).toEqual(['2030-05-04', '2030-05-11'])
})
