import { mountSuspended } from '@nuxt/test-utils/runtime'
import { expect, it, vi } from 'vitest'
import DefectForm from '~/components/maintenance/defect-form.vue'
import type { DefectDetail } from '~/types/maintenance'

const calls = () => (globalThis as any).__apiCalls as { url: string, options: any }[]

it ('Uploads the photos chosen when reporting a defect right after saving it', async () => {
  await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
  const wrapper = await mountSuspended(DefectForm, { props: { aircraftId: 'a1', open: true } })
  await vi.waitFor(() => expect(document.body.querySelector('#defect-form [data-photo-queue]')).not.toBeNull())
  const files = document.body.querySelector('#defect-form [data-photo-input]') as HTMLInputElement
  Object.defineProperty(files, 'files', { value: [new File(['jpeg'], 'riss.jpg', { type: 'image/jpeg' })], configurable: true })
  files.dispatchEvent(new Event('change'))
  await vi.waitFor(() => expect(document.body.querySelector('[data-queued-photos]')?.textContent).toContain('riss.jpg'))

  const title = document.body.querySelector('#defect-form input') as HTMLInputElement
  title.value = 'Riss im Seitenruder'
  title.dispatchEvent(new Event('input'))
  await vi.waitFor(() => expect((document.body.querySelector('button[form="defect-form"]') as HTMLButtonElement).disabled).toBe(false))
  ;(document.body.querySelector('button[form="defect-form"]') as HTMLButtonElement).click()

  await vi.waitFor(() => expect(wrapper.emitted('saved')).toBeTruthy())
  const upload = calls().filter(call => call.url === '/maintenance/defects/d-new/photos').at(-1)!
  expect(upload.options.method).toBe('POST')
  // the dialog hands over the defect with its photos
  expect((wrapper.emitted('saved')![0]![0] as DefectDetail).photos.map(photo => photo.id)).toContain('dp-new')
  wrapper.unmount()
})

it ('Leaves the photos of a defect that exists to its detail', async () => {
  await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
  const { data } = await useAPI<DefectDetail>('/maintenance/defects/d1', { method: 'GET' })
  const wrapper = await mountSuspended(DefectForm, { props: { defect: (data.value as DefectDetail).defect, open: true } })
  await vi.waitFor(() => expect(document.body.querySelector('#defect-form')).not.toBeNull())
  expect(document.body.querySelector('#defect-form [data-photo-queue]')).toBeNull()
  wrapper.unmount()
})
