import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { expect, it } from 'vitest'
import InventoryThumbnail from '~/components/maintenance/inventory-thumbnail.vue'

const calls = () => (globalThis as any).__apiCalls as { url: string, options: any }[]

it ('Shows a package without photo and loads nothing', async () => {
  const before = calls()?.length ?? 0
  const wrapper = await mountSuspended(InventoryThumbnail, { props: { itemId: 'i2' } })
  await flushPromises()
  expect(wrapper.find('img').exists()).toBe(false)
  expect(wrapper.html()).toContain('package')
  expect((calls() ?? []).slice(before).some(call => call.url.includes('/photo'))).toBe(false)
})

it ('Loads the small version of a photo once for every list that shows it', async () => {
  await mountSuspended(InventoryThumbnail, { props: { itemId: 'i1', photoId: 'iph-once' } })
  await mountSuspended(InventoryThumbnail, { props: { itemId: 'i1', photoId: 'iph-once' } })
  await flushPromises()
  const loads = calls().filter(call => call.url === '/maintenance/inventory/i1/photo/thumbnail?v=iph-once')
  expect(loads).toHaveLength(1)
})
