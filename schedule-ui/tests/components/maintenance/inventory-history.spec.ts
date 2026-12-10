import { mountSuspended } from '@nuxt/test-utils/runtime'
import { expect, it, vi } from 'vitest'
import InventoryHistory from '~/components/maintenance/inventory-history.vue'

const item = {
  id: 'i1', name: 'Politur', kind: 'CONSUMABLE', counting: 'COUNT', quantity: 2, minQuantity: 2, unit: 'Dosen', stocks: [{ location: 'Regal A', quantity: 2 }],
  comment: null, category: null, aircraftTypes: [], status: 'LOW'
}

it ('Shows only how much was taken out, and for counts the stock found with the difference', async () => {
  await useUserStore().login({ username: 'testuser', password: 'howwouldiknow' })
  await mountSuspended(InventoryHistory, { props: { item, open: true } })
  await vi.waitFor(() => expect(document.querySelectorAll('[data-history-amount]')).toHaveLength(3))
  const amounts = [...document.querySelectorAll('[data-history-amount]')].map(element => element.textContent)
  expect(amounts).toEqual(['−3 Dosen', '5 Dosen (+1)', '4 Dosen'])
})
