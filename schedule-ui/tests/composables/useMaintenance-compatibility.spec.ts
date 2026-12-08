import { expect, it } from 'vitest'
import { incompatibleItems } from '~/composables/useMaintenance'

// nut A works with bolt B, bolt B with washer C (set in B only); tape is no compound material
const nut = { id: 'A', compatibleItemIds: ['B'] }
const bolt = { id: 'B', compatibleItemIds: ['A', 'C'] }
const washer = { id: 'C', compatibleItemIds: ['B'] }
const tape = { id: 'T', compatibleItemIds: [] }

it ('Accepts material of one compound, in either order', () => {
  expect([...incompatibleItems([nut, bolt])]).toEqual([])
  expect([...incompatibleItems([bolt, washer])]).toEqual([])
})

it ('Does not carry a link over: A with B and B with C is no A with C', () => {
  expect([...incompatibleItems([nut, washer])].sort()).toEqual(['A', 'C'])
  expect([...incompatibleItems([nut, bolt, washer])].sort()).toEqual(['A', 'C'])
})

it ('Ignores material without links and the same item twice', () => {
  expect([...incompatibleItems([nut, bolt, tape])]).toEqual([])
  expect([...incompatibleItems([nut, nut])]).toEqual([])
  expect([...incompatibleItems([tape, nut, washer])].sort()).toEqual(['A', 'C'])
})

it ('Counts a link set in only one of the two items', () => {
  expect([...incompatibleItems([{ id: 'A', compatibleItemIds: ['B'] }, { id: 'B', compatibleItemIds: ['X'] }])]).toEqual([])
})
