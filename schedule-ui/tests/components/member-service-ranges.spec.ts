import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import MemberServiceRanges from '~/components/member/service-ranges.vue'
import type { ParticipantService } from '~/types/participantService'

const flugleiter = { id: 'svc1', servicename: 'Flugleiter' } as any
const winde = { id: 'svc2', servicename: 'Windenfahrer' } as any

beforeEach(async () => {
  await useUserStore().login({ username: 'testmemberadmin', password: 'howwouldiknow' })
  delete (globalThis as any).__serviceRangeDefaults
})
afterEach(() => { delete (globalThis as any).__serviceRangeDefaults })

// a parent holding the v-model, like the member form
const mountEditor = async (modelValue: ParticipantService[] = []) => {
  const wrapper = await mountSuspended(MemberServiceRanges, {
    props: {
      services: [flugleiter, winde],
      modelValue,
      'onUpdate:modelValue': (value: ParticipantService[]) => wrapper.setProps({ modelValue: value })
    }
  })
  await flushPromises()
  return wrapper
}
type Editor = Awaited<ReturnType<typeof mountEditor>>

const model = (wrapper: Editor) => wrapper.props('modelValue') as ParticipantService[]
const row = (wrapper: Editor, id: string) => wrapper.find(`[data-service-range="${id}"]`)
const tick = async (wrapper: Editor, id: string) => {
  await row(wrapper, id).find('[data-service-toggle] button, button[data-service-toggle]').trigger('click')
  await flushPromises()
}
const onlyOnRequest = async (wrapper: Editor, id: string) => {
  const element = row(wrapper, id).find('[data-only-on-request]')
  await (element.element.tagName === 'BUTTON' ? element : element.find('button')).trigger('click')
  await flushPromises()
}

it ('Gives a newly ticked service the default range of the settings of the service plans', async () => {
  ;(globalThis as any).__serviceRangeDefaults = { minAssignments: 3, maxAssignments: null }
  const wrapper = await mountEditor()
  expect(row(wrapper, 'svc1').find('[data-range-min]').exists()).toBe(false)

  await tick(wrapper, 'svc1')
  expect(model(wrapper)).toEqual([{ participant: null, service: flugleiter, minAssignments: 3, maxAssignments: null }])
  expect((row(wrapper, 'svc1').find('[data-range-min] input, input[data-range-min]').element as HTMLInputElement).value).toBe('3')
  expect((row(wrapper, 'svc1').find('[data-range-max] input, input[data-range-max]').element as HTMLInputElement).value).toBe('')

  await tick(wrapper, 'svc1')
  expect(model(wrapper)).toEqual([])
})

it ('Takes the typed range per service and explains an invalid one', async () => {
  const wrapper = await mountEditor([
    { participant: null, service: flugleiter, minAssignments: 2, maxAssignments: 5 },
    { participant: null, service: winde, minAssignments: 1, maxAssignments: 1 }
  ])
  const input = (field: 'min' | 'max') => row(wrapper, 'svc1').find(`[data-range-${field}] input, input[data-range-${field}]`)

  await input('min').setValue('4')
  await input('max').setValue('')
  expect(model(wrapper)[0]).toMatchObject({ minAssignments: 4, maxAssignments: null })
  // the other service keeps its range
  expect(model(wrapper)[1]).toMatchObject({ minAssignments: 1, maxAssignments: 1 })
  expect(participantServicesValid(model(wrapper))).toBe(true)

  await input('max').setValue('3')
  expect(row(wrapper, 'svc1').find('[data-range-error]').text()).toContain('The minimum must not be above the maximum.')
  expect(participantServicesValid(model(wrapper))).toBe(false)

  await input('max').setValue('viele')
  expect(row(wrapper, 'svc1').find('[data-range-error]').text()).toContain('whole numbers')
  // what was typed stays in the field
  expect((input('max').element as HTMLInputElement).value).toBe('viele')

  await input('max').setValue('100')
  expect(row(wrapper, 'svc1').find('[data-range-error]').text()).toContain('At most 99 services')

  await input('max').setValue('6')
  expect(row(wrapper, 'svc1').find('[data-range-error]').exists()).toBe(false)
  expect(row(wrapper, 'svc2').find('[data-range-error]').exists()).toBe(false)
})

it ('Switches a service to only on request (0/0) and back to the range before', async () => {
  const wrapper = await mountEditor([{ participant: null, service: flugleiter, minAssignments: 1, maxAssignments: 4 }])

  await onlyOnRequest(wrapper, 'svc1')
  expect(model(wrapper)[0]).toMatchObject({ minAssignments: 0, maxAssignments: 0 })
  expect(row(wrapper, 'svc1').find('[data-range-min]').exists()).toBe(false)
  expect(row(wrapper, 'svc1').text()).toContain('only on dates the member asks for this service')

  await onlyOnRequest(wrapper, 'svc1')
  expect(model(wrapper)[0]).toMatchObject({ minAssignments: 1, maxAssignments: 4 })
})

it ('Switches a service loaded as only on request off to the default range', async () => {
  ;(globalThis as any).__serviceRangeDefaults = { minAssignments: 1, maxAssignments: 3 }
  const wrapper = await mountEditor([{ participant: null, service: winde, minAssignments: 0, maxAssignments: 0 }])
  await onlyOnRequest(wrapper, 'svc2')
  expect(model(wrapper)[0]).toMatchObject({ minAssignments: 1, maxAssignments: 3 })
})
