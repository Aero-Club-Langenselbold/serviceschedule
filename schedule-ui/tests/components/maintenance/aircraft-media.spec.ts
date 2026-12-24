import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { expect, it, vi } from 'vitest'
import AircraftMedia from '~/components/maintenance/aircraft-media.vue'
import type { Aircraft } from '~/types/maintenance'

const calls = () => (globalThis as any).__apiCalls as { url: string, options: any }[]
const lastCall = (url: string) => calls().filter(call => call.url === url).at(-1)

const aircraft: Aircraft = { id: 'a1', category: 'AIRCRAFT', type: 'ASK 21', registration: 'D-1234', workshop: null, unscheduledTaskCount: 0, openDefectCount: 0,
  photoId: null, manual: null }

const mountMedia = async (props: Partial<{ aircraft: Aircraft, category: Aircraft['category'] }> = {}) => {
  await useUserStore().login({ username: 'testmaintenanceadmin', password: 'howwouldiknow' })
  return mountSuspended(AircraftMedia, { props: { aircraft, category: 'AIRCRAFT', ...props } })
}
const pick = (wrapper: Awaited<ReturnType<typeof mountMedia>>, selector: string, file: File) => {
  const input = wrapper.find(selector).element as HTMLInputElement
  Object.defineProperty(input, 'files', { value: [file], configurable: true })
  input.dispatchEvent(new Event('change'))
}

it ('Uploads, replaces and removes the photo at once', async () => {
  const wrapper = await mountMedia()
  expect(wrapper.text()).toContain('Upload photo')
  pick(wrapper, '[data-upload-aircraft-photo] [data-photo-input]', new File(['jpeg'], 'ask21.jpg', { type: 'image/jpeg' }))
  await vi.waitFor(() => expect(wrapper.emitted('changed')).toBeTruthy())
  expect(lastCall('/maintenance/aircraft/a1/photo')!.options.method).toBe('PUT')
  await vi.waitFor(() => expect(wrapper.find('[data-aircraft-photo="ph-new"]').exists()).toBe(true))
  expect(wrapper.text()).toContain('Replace photo')

  await wrapper.find('[data-delete-aircraft-photo]').trigger('click')
  await flushPromises()
  await vi.waitFor(() => expect(wrapper.find('[data-aircraft-photo]').exists()).toBe(false))
  expect(lastCall('/maintenance/aircraft/a1/photo')!.options.method).toBe('DELETE')
})

it ('Takes the manual as PDF or as link', async () => {
  const wrapper = await mountMedia()
  expect(wrapper.text()).toContain('Flight manual')
  expect(wrapper.find('[data-manual-state]').text()).toContain('Not added yet')

  // only PDFs
  pick(wrapper, '[data-manual-input]', new File(['x'], 'bild.jpg', { type: 'image/jpeg' }))
  await flushPromises()
  expect(lastCall('/maintenance/aircraft/a1/manual')).toBeUndefined()

  pick(wrapper, '[data-manual-input]', new File(['%PDF'], 'afm.pdf', { type: 'application/pdf' }))
  await vi.waitFor(() => expect(wrapper.find('[data-manual-state]').text()).toContain('afm.pdf'))
  expect(lastCall('/maintenance/aircraft/a1/manual')!.options.method).toBe('PUT')

  // a web address only
  await wrapper.find('[data-manual-link-input]').setValue('kein link')
  await wrapper.find('[data-save-manual-link]').trigger('submit')
  await flushPromises()
  expect(wrapper.text()).toContain('Please enter a web address')
  expect(lastCall('/maintenance/aircraft/a1/manual/link')).toBeUndefined()

  await wrapper.find('[data-manual-link-input]').setValue('www.example.com/afm.pdf')
  await wrapper.find('form').trigger('submit')
  await vi.waitFor(() => expect(wrapper.find('[data-manual-state]').text()).toContain('https://www.example.com/afm.pdf'))
  expect(lastCall('/maintenance/aircraft/a1/manual/link')!.options.body).toEqual({ url: 'www.example.com/afm.pdf' })

  await wrapper.find('[data-delete-manual]').trigger('click')
  await vi.waitFor(() => expect(wrapper.find('[data-manual-state]').text()).toContain('Not added yet'))
})

it ('Calls the manual of other equipment operating instructions', async () => {
  const wrapper = await mountMedia({ category: 'OTHER' })
  expect(wrapper.text()).toContain('Operating instructions')
})
