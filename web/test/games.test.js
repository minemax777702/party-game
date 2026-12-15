import test from 'node:test'
import assert from 'node:assert/strict'
import { games, gameInfo, privateKey } from '../src/games.js'
test('ten games with defined participant limits',()=>{
  assert.equal(games.length,10)
  assert.equal(gameInfo('SPY').minimum,4)
  assert.equal(gameInfo('UNKNOWN').id,'QUIZ')
})
test('private data scoped to room, player, round and phase',()=>{
  const state={roomId:'room',gameId:'game',round:1,party:{stage:'DISCUSS'}}
  const key=privateKey(state,'a')
  assert.notEqual(privateKey(state,'b'),key)
  assert.notEqual(privateKey({...state,round:2},'a'),key)
  assert.notEqual(privateKey({...state,party:{stage:'VOTE'}},'a'),key)
  assert.equal(privateKey(state,null),'')
})
