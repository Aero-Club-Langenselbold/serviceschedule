import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { expect, it, vi } from 'vitest'
import ServiceEdit from '~/pages/service/edit/[id].vue'

const calls = () => (globalThis as any).__apiCalls as { url: string, options: any }[]

it('loads the service, sorts its settings and saves them with day accurate ranges', async () => {
    await useUserStore().login({ username: 'testscheduleadmin', password: 'howwouldiknow' })
    const page = await mountSuspended(ServiceEdit, { route: '/service/edit/svc1' })
    await vi.waitFor(() => expect(page.findAll('[data-setting]')).toHaveLength(2))

    expect(page.text()).toContain('Edit Flugleiter')
    expect(page.findAll('[data-setting]')[0]!.text()).toContain('Setting 1')
    expect((page.find('input[type="time"]').element as HTMLInputElement).value).toBe('09:00')
    expect(page.text()).toContain('Settings overlap')

    await page.find('form').trigger('submit')
    await flushPromises()

    const save = calls().filter(call => call.url === '/service/save').at(-1)!
    expect(save.options.body.id).toBe('svc1')
    expect(save.options.body.settings.map((s: any) => [s.id, s.rangeFrom, s.rangeTo, s.startTime])).toEqual([
        ['st1', '04-01', '10-15', '09:00'],
        ['st2', '10-01', '03-31', '09:00']
    ])
})

it('does not save a setting without period', async () => {
    await useUserStore().login({ username: 'testscheduleadmin', password: 'howwouldiknow' })
    const page = await mountSuspended(ServiceEdit, { route: '/service/edit/svc2' })
    await vi.waitFor(() => expect(page.text()).toContain('No settings'))

    const before = calls().filter(call => call.url === '/service/save').length
    await page.findAll('button').find(button => button.text() === 'Add setting')!.trigger('click')
    await page.find('form').trigger('submit')
    await flushPromises()

    expect(page.text()).toContain('Setting 1 is incomplete')
    expect(calls().filter(call => call.url === '/service/save')).toHaveLength(before)
})

it('loads and saves the minimum age of the service', async () => {
    await useUserStore().login({ username: 'testscheduleadmin', password: 'howwouldiknow' })
    const page = await mountSuspended(ServiceEdit, { route: '/service/edit/svc1' })
    await vi.waitFor(() => expect(page.findAll('[data-setting]')).toHaveLength(2))

    const input = page.find('[data-minimum-age] input, input[data-minimum-age]')
    expect((input.element as HTMLInputElement).value).toBe('16')
    expect(page.text()).toContain('Minimum age')

    await input.setValue('14')
    await input.trigger('blur')
    await page.find('form').trigger('submit')
    await flushPromises()

    expect(calls().filter(call => call.url === '/service/save').at(-1)!.options.body.minimumAge).toBe(14)
})

it('does not save without a minimum age', async () => {
    await useUserStore().login({ username: 'testscheduleadmin', password: 'howwouldiknow' })
    const page = await mountSuspended(ServiceEdit, { route: '/service/edit/svc2' })
    await vi.waitFor(() => expect(page.text()).toContain('No settings'))

    const before = calls().filter(call => call.url === '/service/save').length
    const input = page.find('[data-minimum-age] input, input[data-minimum-age]')
    await input.setValue('')
    await input.trigger('blur')
    await page.find('form').trigger('submit')
    await flushPromises()

    expect(page.text()).toContain('The minimum age must be between 0 and 99 years.')
    expect(calls().filter(call => call.url === '/service/save')).toHaveLength(before)
})
