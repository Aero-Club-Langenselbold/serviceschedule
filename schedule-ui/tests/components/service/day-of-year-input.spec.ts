import { mountSuspended } from '@nuxt/test-utils/runtime'
import { expect, it } from 'vitest'
import DayOfYearInput from '~/components/service/day-of-year-input.vue'

it('shows day and month of the value and limits the days to the month', async () => {
    const input = await mountSuspended(DayOfYearInput, { props: { modelValue: '02-29', label: 'From' } })
    const selects = input.findAll('button[role="combobox"]')
    expect(selects).toHaveLength(2)
    expect(selects[0]!.attributes('aria-label')).toBe('From: Day')
    expect(selects[0]!.text()).toBe('29')
    expect(selects[1]!.attributes('aria-label')).toBe('From: Month')
    expect(selects[1]!.text()).toBe('February')
})

it('sets the value once day and month are chosen', async () => {
    const input = await mountSuspended(DayOfYearInput, { props: { modelValue: '', label: 'To' } })
    const vm = input.vm as any
    vm.$.setupState.day = '31'
    vm.$.setupState.month = '10'
    await input.vm.$nextTick()
    expect(input.emitted('update:modelValue')!.at(-1)).toEqual(['10-31'])

    // 31 does not exist in April: the last day of April
    vm.$.setupState.month = '04'
    await input.vm.$nextTick()
    await input.vm.$nextTick()
    expect(input.emitted('update:modelValue')!.at(-1)).toEqual(['04-30'])
})
