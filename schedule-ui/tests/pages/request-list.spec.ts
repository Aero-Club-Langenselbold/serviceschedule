import { mountSuspended } from '@nuxt/test-utils/runtime'
import { expect, it, vi } from 'vitest'
import RequestList from '~/pages/request/list.vue'

// the delete button is a ConfirmationDialog, whose tooltip needs the UApp provider
const stubs = { RequestComments: true, ConfirmationDialog: true }

it ('Opens the entry a notification links to', async () => {
  await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
  const page = await mountSuspended(RequestList, { route: '/request/list?request=rq1', global: { stubs } })
  await vi.waitFor(() => expect(page.text()).toContain('Login hängt'))
  // the second row is expanded with its description, the first is not
  await vi.waitFor(() => expect(page.text()).toContain('Die Anmeldung hängt'))
  expect(page.text()).not.toContain('Bitte ein dunkles Design')
})

it ('Offers edit and delete only for entries the backend marks editable', async () => {
  await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
  const page = await mountSuspended(RequestList, { route: '/request/list', global: { stubs } })
  await vi.waitFor(() => expect(page.text()).toContain('Login hängt'))
  // one row editable (rq2), the other not (rq1)
  expect(page.findAll('button').filter(b => b.text() === 'Edit')).toHaveLength(1)
  expect(page.findAll('confirmation-dialog-stub')).toHaveLength(1)
})

it ('Shows author and club only to super administrators', async () => {
  for (const [username, visible] of [['testuser', false], ['testsuperadmin', true]] as const) {
    await useUserStore().login({ username, password: 'howwouldiknow' })
    const page = await mountSuspended(RequestList, { route: '/request/list', global: { stubs } })
    await vi.waitFor(() => expect(page.text()).toContain('Dunkles Design'))
    expect(page.text().includes('Author'), username).toBe(visible)
    expect(page.findAll('[data-request-club]').map(club => club.text()), username).toEqual(visible ? ['Testclub'] : [])
    page.unmount()
  }
})

it ('Shows the status field only to super administrators', async () => {
  for (const [username, visible] of [['testadmin', false], ['testsuperadmin', true]] as const) {
    await useUserStore().login({ username, password: 'howwouldiknow' })
    const page = await mountSuspended(RequestList, { route: '/request/list', global: { stubs } })
    await vi.waitFor(() => expect(page.text()).toContain('Dunkles Design'))
    await page.findAll('button').find(b => b.text() === 'Edit')!.trigger('click')
    await vi.waitFor(() => expect(Array.from(document.body.querySelectorAll('textarea')).map(a => a.value)).toContain('Bitte ein dunkles Design'))
    const labels = Array.from(document.body.querySelectorAll('label')).map(l => l.textContent)
    expect(labels.some(l => l?.includes('Status')), username).toBe(visible)
    page.unmount()
  }
})
