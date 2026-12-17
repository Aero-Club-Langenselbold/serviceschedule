import { expect, it } from 'vitest'
import { poll, resultOf } from '../support-events'

it.each([
  [1, 3, [2, 0, 1], true],
  [1, 3, [2, 0, 0], false], // a ballot without any answer
  [1, 2, [2, 0, 1], false],
  [2, 2, [2, 2, 0], true],
  [2, 2, [2, 1, 0], true],
  [2, 2, [3, 0, 0], false], // twice the same answer on a ballot
  [1, 0, [0, 0, 0], true]
])('%i answers, %i ballots, votes %j: possible %s', (maxChoices, ballots, votes, possible) => {
  expect(isPossibleCount(poll('p', 'CLOSED', { maxChoices }), ballots, votes)).toBe(possible)
})

it('knows which polls still need the votes from the room', () => {
  expect(needsExternalVotes(poll('p', 'OPEN', { management: { external: 1 } }))).toBe(true)
  expect(needsExternalVotes(poll('p', 'OPEN'))).toBe(false)
  expect(needsExternalVotes(poll('p', 'CLOSED'))).toBe(true)
  expect(needsExternalVotes(poll('p', 'CLOSED', { result: resultOf(1, 0, 0) }))).toBe(false)
  expect(needsExternalVotes(poll('p', 'DRAFT'))).toBe(false)
})

it('puts open polls first, then the ones closed last', () => {
  const closed = (id: string, closedAt: string) => poll(id, 'CLOSED', { closedAt })
  expect(pollsForParticipants([closed('a', '2027-03-05T18:00:00Z'), closed('b', '2027-03-05T19:00:00Z'), poll('c', 'OPEN'), poll('d', 'DRAFT')]).map(({ id }) => id)).toEqual(['c', 'b', 'a'])
})
