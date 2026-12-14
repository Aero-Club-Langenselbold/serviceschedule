import { mountSuspended } from '@nuxt/test-utils/runtime'
import { beforeEach, describe, expect, it } from 'vitest'
import HelpButton from '~/components/help/button.vue'
import HelpOverview from '~/components/help/overview.vue'
import HelpPanelBody from '~/components/help/panel-body.vue'
import { forgetModules, useOnly } from '../support-modules'

const topicIds = (wrapper: Awaited<ReturnType<typeof mountSuspended>>) => wrapper.findAll('[data-help-topic]').map(item => item.attributes('data-help-topic')!)

describe('help components', () => {
    beforeEach(async () => {
        await useUserStore().logout()
        useHelpPanel().value = { open: false, topic: '', anchor: null }
    })

    it('opens the panel with the topic and section of the button', async () => {
        const wrapper = await mountSuspended(HelpButton, { props: { topic: 'maintenance/defects#report' } })
        await wrapper.find('[data-help]').trigger('click')
        expect(useHelpPanel().value).toEqual({ open: true, topic: 'maintenance/defects', anchor: 'report' })
    })

    it('shows the topic and leads on to linked ones and the overview within the panel', async () => {
        await useUserStore().login({ username: 'testuser', password: 'password' })
        useHelpPanel().value = { open: true, topic: 'maintenance/defects', anchor: null }
        const wrapper = await mountSuspended(HelpPanelBody)
        expect(wrapper.emitted('title')!.at(-1)).toEqual(['Defect book'])
        expect(wrapper.find('#help-panel-report').exists()).toBe(true)
        // names of buttons come from the texts of the user interface
        expect(wrapper.text()).not.toContain('{{')

        await wrapper.findAll('[data-help-content] button').find(button => button.text() === 'logbook')!.trigger('click')
        expect(useHelpPanel().value.topic).toBe('maintenance/logbook')
        await wrapper.find('[data-help-overview]').trigger('click')
        expect(topicIds(wrapper)).toContain('maintenance/defects')
    })

    it('lists only the topics about signing in without a session', async () => {
        const wrapper = await mountSuspended(HelpOverview)
        const ids = topicIds(wrapper)
        expect(ids.length).toBeGreaterThan(0)
        expect(ids.every(id => id.startsWith('login/'))).toBe(true)
    })

    it('lists what the member can use first, the rest below', async () => {
        await useUserStore().login({ username: 'testuser', password: 'password' })
        const ids = topicIds(await mountSuspended(HelpOverview))
        expect(ids.indexOf('schedules/availabilities')).toBeLessThan(ids.indexOf('settings/super-admin'))
        expect(new Set(ids).size).toBe(ids.length)
    })

    it('finds topics by every word and says when there is none', async () => {
        await useUserStore().login({ username: 'testuser', password: 'password' })
        const wrapper = await mountSuspended(HelpOverview)
        const search = wrapper.find('input')
        await search.setValue('Defect BOOK')
        expect(topicIds(wrapper)[0]).toBe('maintenance/defects')
        await search.setValue('defect xyzzy')
        expect(wrapper.find('[data-help-no-results]').exists()).toBe(true)
    })

    it('leaves out what the club does not use, but still opens it by its "?"', async () => {
        await useUserStore().login({ username: 'testuser', password: 'password' })
        useOnly('DEFECTS')
        const overview = await mountSuspended(HelpOverview)
        expect(topicIds(overview)).toEqual(expect.arrayContaining(['maintenance/defects', 'maintenance/overview', 'members/list']))
        expect(topicIds(overview)).not.toContain('maintenance/logbook')
        expect(topicIds(overview).some(id => id.startsWith('schedules/'))).toBe(false)
        await overview.find('input').setValue('logbook')
        expect(topicIds(overview)).not.toContain('maintenance/logbook')

        // links to it are plain text
        useHelpPanel().value = { open: true, topic: 'maintenance/defects', anchor: null }
        const defects = await mountSuspended(HelpPanelBody)
        expect(defects.text()).toContain('logbook')
        expect(defects.findAll('[data-help-content] button').map(button => button.text())).not.toContain('logbook')

        useHelpPanel().value = { open: true, topic: 'maintenance/logbook', anchor: null }
        expect((await mountSuspended(HelpPanelBody)).emitted('title')!.at(-1)).toEqual(['Logbook'])
        forgetModules()
    })
})
