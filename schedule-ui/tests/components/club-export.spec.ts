import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import ClubExport from '~/components/settings/club-export.vue'

describe('Data export of the club', () => {
  const createObjectURL = vi.fn(() => 'blob:export')
  let names: string[]

  beforeEach(() => {
    names = []
    createObjectURL.mockClear()
    window.URL.createObjectURL = createObjectURL
    window.URL.revokeObjectURL = vi.fn()
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) { names.push(this.download) })
  })
  afterEach(() => {
    vi.restoreAllMocks()
    delete (globalThis as any).__exportFails
  })

  it('downloads a file with a name that tells the day', async () => {
    const card = await mountSuspended(ClubExport)
    await card.find('[data-export-button]').trigger('click')
    await vi.waitFor(() => expect(names).toHaveLength(1))
    expect(names[0]).toMatch(/^[a-z0-9-]+-\d{4}-\d{2}-\d{2}\.zip$/)
    expect(createObjectURL).toHaveBeenCalledWith(expect.any(Blob))
    expect(card.find('[data-export-running]').exists()).toBe(false)
  })

  it.each([[500, 'could not be exported'], [409, 'already being exported']])('tells when it fails with %i', async (status, text) => {
    (globalThis as any).__exportFails = status
    const card = await mountSuspended(ClubExport)
    await card.find('[data-export-button]').trigger('click')
    await flushPromises()
    expect(card.text()).toContain(text)
    expect(names).toEqual([])
  })
})
