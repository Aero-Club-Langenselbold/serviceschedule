import { mountSuspended } from '@nuxt/test-utils/runtime'
import { expect, it, vi } from 'vitest'
import ServiceList from '~/pages/service/list.vue'

const stubs = { ConfirmationDialog: true }

const mountList = async () => {
    await useUserStore().login({ username: 'testscheduleadmin', password: 'howwouldiknow' })
    const page = await mountSuspended(ServiceList, { route: '/service/list', global: { stubs } })
    await vi.waitFor(() => expect(page.findAll('[data-service]')).toHaveLength(2))
    return page
}

it('shows every setting of every service at once, ordered by period', async () => {
    const page = await mountList()
    const season = page.findAll('[data-service]')[0]!
    expect(season.text()).toContain('Flugleiter')
    expect(season.text()).toContain('2 settings')
    expect(season.text()).toContain('Assigned at import')
    expect(season.find('[data-minimum-age]').text()).toBe('Alone from age 16')
    expect(page.findAll('[data-service]')[1]!.find('[data-minimum-age]').text()).toBe('Alone from age 18')

    const rows = season.findAll('[data-setting]')
    expect(rows).toHaveLength(2)
    expect(rows[0]!.text()).toContain('04/01 – 10/15')
    expect(rows[0]!.text()).toContain('09:00 – 17:00')
    expect(rows[0]!.text()).toContain('2 participants')
    expect(rows[0]!.text()).toContain('Public Holidays')
    expect(rows[0]!.text()).not.toContain('Sundays')
    expect(rows[1]!.text()).toContain('10/01 – 03/31')
    expect(rows[1]!.text()).toContain('over the turn of the year')
    expect(rows[1]!.text()).toContain('1 participant')
    expect(rows[1]!.find('[role="img"]').attributes('aria-label')).toBe('10/01 – 03/31')
})

it('warns about settings applying to the same days', async () => {
    const page = await mountList()
    const [season, empty] = page.findAll('[data-service]')
    expect(season!.text()).toContain('Settings overlap')
    expect(empty!.text()).not.toContain('Settings overlap')
    expect(empty!.text()).toContain('No settings')
})

it('filters the services by name', async () => {
    const page = await mountList()
    await page.find('input[aria-label="Search services"]').setValue('winden')
    expect(page.findAll('[data-service]')).toHaveLength(1)
    expect(page.text()).toContain('Windenfahrer')
    await page.find('input[aria-label="Search services"]').setValue('nothing')
    expect(page.text()).toContain('No service matches the search.')
})

it('links every service to its edit page', async () => {
    const page = await mountList()
    expect(page.find('a[href="/service/edit/svc1"]').exists()).toBe(true)
})
