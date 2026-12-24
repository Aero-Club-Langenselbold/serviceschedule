import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { expect, it, vi } from 'vitest'
import DefectDetail from '~/components/maintenance/defect-detail.vue'

const stubs = { ConfirmationDialog: true }

const mountDetail = async (defectId: string, username = 'testuser') => {
  await useUserStore().login({ username, password: 'howwouldiknow' })
  const wrapper = await mountSuspended(DefectDetail, { props: { defectId, open: true }, global: { stubs } })
  await vi.waitFor(() => expect(document.body.querySelector('[data-defect-status]')).not.toBeNull())
  return wrapper
}
const body = () => document.body
const button = (label: string) => [...body().querySelectorAll('button')].find(candidate => candidate.textContent?.trim() === label) as HTMLButtonElement | undefined
const status = () => body().querySelector('[data-defect-status]')?.textContent?.trim()
const closed = (wrapper: { emitted: (event: string) => unknown[][] | undefined }) => (wrapper.emitted('update:open') ?? []).some(args => args[0] === false)

it ('Lets every member work on an open defect, but not reject or sign it off', async () => {
  const wrapper = await mountDetail('d1')
  expect(button('Start working')).toBeDefined()
  expect(button('Report as done')).toBeDefined()
  expect(button('Reject')).toBeUndefined()
  expect(button('Sign off')).toBeUndefined()
  // assignment and comments in the activity
  expect(body().querySelector('[data-activity]')?.textContent).toContain('assigned testuser')

  // closing the defect ends the work on it, the dialog closes
  button('Report as done')!.click()
  await flushPromises()
  await vi.waitFor(() => expect(closed(wrapper)).toBe(true))
  expect(wrapper.emitted('changed')).toBeTruthy()
  wrapper.unmount()
})

it ('Stays open when work on a defect starts', async () => {
  const wrapper = await mountDetail('d1')
  button('Start working')!.click()
  await flushPromises()
  await vi.waitFor(() => expect(status()).toBe('In progress'))
  expect(closed(wrapper)).toBe(false)
  wrapper.unmount()
})

it ('Lets maintenance administrators reject a defect with a reason', async () => {
  const wrapper = await mountDetail('d1', 'testmaintenanceadmin')
  button('Reject')!.click()
  await vi.waitFor(() => expect(body().querySelector('[data-reject-form]')).not.toBeNull())
  const form = body().querySelector('[data-reject-form]')!
  const submit = form.querySelector('button[type="submit"]') as HTMLButtonElement
  expect(submit.disabled).toBe(true)

  const reason = form.querySelector('textarea')!
  reason.value = 'Nur ein Schmutzfleck'
  reason.dispatchEvent(new Event('input'))
  await vi.waitFor(() => expect(submit.disabled).toBe(false))
  submit.click()

  await vi.waitFor(() => expect(closed(wrapper)).toBe(true))
  expect(wrapper.emitted('changed')).toBeTruthy()
  const calls = (globalThis as any).__apiCalls as { url: string, options: any }[]
  expect(calls.some(call => call.url === '/maintenance/defects/d1/status' && call.options.body.status === 'REJECTED' && call.options.body.comment === 'Nur ein Schmutzfleck')).toBe(true)
  wrapper.unmount()
})

it ('Lets only maintenance administrators sign off a done defect', async () => {
  const user = await mountDetail('d3')
  expect(button('Reopen')).toBeDefined()
  expect(button('Sign off')).toBeUndefined()
  user.unmount()

  const admin = await mountDetail('d3', 'testmaintenanceadmin')
  button('Sign off')!.click()
  await vi.waitFor(() => expect(closed(admin)).toBe(true))
  expect(admin.emitted('changed')).toBeTruthy()
  admin.unmount()
})

it ('Locks signed off defects for comments and work', async () => {
  const wrapper = await mountDetail('d4')
  expect(body().querySelector('textarea')).toBeNull()
  expect(button('Reopen')).toBeUndefined()
  expect(button('Withdraw sign-off')).toBeUndefined()
  wrapper.unmount()
})

it ('Adds a comment to the activity', async () => {
  const wrapper = await mountDetail('d2')
  const textarea = body().querySelector('textarea[aria-label="Comment"]') as HTMLTextAreaElement
  textarea.value = 'Neues Seil ist bestellt'
  textarea.dispatchEvent(new Event('input'))
  await flushPromises()
  button('Comment')!.click()

  await vi.waitFor(() => expect(body().querySelector('[data-activity]')?.textContent).toContain('Neues Seil ist bestellt'))
  wrapper.unmount()
})

it ('Closes when the defect does not exist anymore', async () => {
  await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
  const wrapper = await mountSuspended(DefectDetail, { props: { defectId: 'missing', open: true }, global: { stubs } })
  await vi.waitFor(() => expect(wrapper.emitted('update:open')?.at(-1)).toEqual([false]))
  wrapper.unmount()
})

it ('Shows deleted users whose name is unknown as unknown user', async () => {
  const wrapper = await mountDetail('d-deleted', 'testmaintenanceadmin')
  const text = body().textContent ?? ''
  expect(text).toContain('Unknown user')
  expect(text).not.toContain('null')
  wrapper.unmount()
})


it ('Lists the logbook entries of the defect and documents it in the logbook', async () => {
  const wrapper = await mountDetail('d1')
  await vi.waitFor(() => expect(body().querySelector('[data-logbook-entry="lb1"]')).not.toBeNull())
  expect(body().querySelector('[data-logbook-entry="lb1"]')?.getAttribute('href')).toBe('/maintenance/logbook?aircraft=a1&entry=lb1')
  expect(body().querySelector('[data-document-defect]')?.getAttribute('href')).toBe('/maintenance/logbook?new=1&aircraft=a1&defect=d1')
  wrapper.unmount()

  const without = await mountDetail('d3')
  await vi.waitFor(() => expect(body().querySelector('[data-defect-logbook]')?.textContent).toContain('Not documented in the logbook yet.'))
  without.unmount()
})

it ('Shows the photos of a defect and adds new ones from the camera or the gallery', async () => {
  const wrapper = await mountDetail('d1')
  await vi.waitFor(() => expect(body().querySelectorAll('[data-defect-photos] [data-photo]')).toHaveLength(1))
  const files = body().querySelector('[data-defect-photos] [data-photo-input]') as HTMLInputElement
  Object.defineProperty(files, 'files', { value: [new File(['jpeg'], 'riss.jpg', { type: 'image/jpeg' })], configurable: true })
  files.dispatchEvent(new Event('change'))
  await vi.waitFor(() => expect(body().querySelectorAll('[data-defect-photos] [data-photo]')).toHaveLength(2))
  const upload = ((globalThis as any).__apiCalls as { url: string, options: any }[]).filter(call => call.url === '/maintenance/defects/d1/photos').at(-1)!
  expect(upload.options.method).toBe('POST')
  expect((upload.options.body.get('file') as File).name).toBe('riss.jpg')
  expect(wrapper.emitted('changed')).toBeTruthy()
  wrapper.unmount()
})

it ('Offers no new photos on a signed off defect', async () => {
  const wrapper = await mountDetail('d4')
  await vi.waitFor(() => expect(body().querySelector('[data-defect-photos]')).not.toBeNull())
  expect(body().querySelector('[data-add-defect-photo]')).toBeNull()
  wrapper.unmount()
})
