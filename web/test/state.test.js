import test from 'node:test'
import assert from 'node:assert/strict'
import { acceptState, rank, mergePresentation } from '../src/state.js'
test('ignores out-of-order snapshots', () => {
  const state = { type: 'state', roomId: 'room', sequence: 3 }
  assert.equal(acceptState(state, { ...state, sequence: 2 }), false)
  assert.equal(acceptState(state, { ...state, sequence: 4 }), true)
})
test('scores share rank on ties', () => {
  assert.deepEqual(rank([{score: 100}, {score: 200}, {score: 200}]).map(p => p.rank), [1, 1, 3])
})

test('unchanged snapshots retain presentation references', () => {
  const current = { roomId: 'room', players: [{ id: 'one', score: 0 }] }
  const incoming = { roomId: 'room', players: [{ score: 0, id: 'one' }], sequence: 2, remaining: 100 }
  assert.equal(mergePresentation(current, incoming), current)
})

test('changed snapshots retain only unchanged nested references', () => {
  const current = { roomId: 'room', players: [{ id: 'one' }], locked: false }
  const next = mergePresentation(current, { roomId: 'room', players: [{ id: 'one' }], locked: true })
  assert.notEqual(next, current)
  assert.equal(next.players, current.players)
  assert.equal(next.locked, true)
})

test('removed nested properties invalidate presentation', () => {
  const current = { roomId: 'room', players: [{ id: 'one', score: 0 }] }
  const next = mergePresentation(current, { roomId: 'room', players: [{ id: 'one' }] })
  assert.notEqual(next.players, current.players)
})
