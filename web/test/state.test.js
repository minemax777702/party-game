import test from 'node:test'
import assert from 'node:assert/strict'
import { acceptState, rank } from '../src/state.js'
test('ignores out-of-order snapshots', () => {
  const state = { type: 'state', roomId: 'room', sequence: 3 }
  assert.equal(acceptState(state, { ...state, sequence: 2 }), false)
  assert.equal(acceptState(state, { ...state, sequence: 4 }), true)
})
test('scores share rank on ties', () => {
  assert.deepEqual(rank([{score: 100}, {score: 200}, {score: 200}]).map(p => p.rank), [1, 1, 3])
})
