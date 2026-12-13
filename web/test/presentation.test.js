import test from 'node:test'
import assert from 'node:assert/strict'
import { mergePresentation, remainingAt, acceptState } from '../src/state.js'

const snapshot = {
  type: 'state', roomId: 'room', gameId: 'game', sequence: 1, remaining: 20000,
  phase: 'QUESTION', round: 1, paused: false, players: [{id:'a',answered:false}],
  settings: {seconds:20}, options:['А','Б','В','Г'], history:[]
}

test('heartbeats do not replace the presentation or its lists', () => {
  const view = mergePresentation(null, snapshot)
  for (let sequence=2;sequence<20;sequence++) {
    const incoming = JSON.parse(JSON.stringify({...snapshot,sequence,remaining:20000-sequence*100}))
    assert.equal(mergePresentation(view,incoming),view)
  }
  assert.equal(view.remaining,undefined)
  assert.equal(view.sequence,undefined)
})

test('changing one participant preserves unrelated presentation data', () => {
  const view=mergePresentation(null,snapshot)
  const next=mergePresentation(view,{...snapshot,sequence:2,players:[{id:'a',answered:true}]})
  assert.notEqual(next,view)
  assert.notEqual(next.players,view.players)
  assert.equal(next.options,view.options)
  assert.equal(next.settings,view.settings)
})

test('local clock is monotonic, stops at zero, and respects pause', () => {
  const anchor={remaining:20000,at:500,running:true}
  assert.equal(remainingAt(anchor,1000),19500)
  assert.equal(remainingAt(anchor,30000),0)
  assert.equal(remainingAt({...anchor,running:false},1000),20000)
  assert.equal(remainingAt(anchor,100),20000)
})

test('older snapshots are ignored', () => {
  assert.equal(acceptState(snapshot,{...snapshot,sequence:0}),false)
  assert.equal(acceptState(snapshot,{...snapshot,sequence:2}),true)
})
