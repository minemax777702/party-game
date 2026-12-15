import test from 'node:test'
import assert from 'node:assert/strict'
import { games, gameInfo, privateKey } from '../src/games.js'
test('five games with defined participant limits',()=>{
  assert.equal(games.length,5)
  assert.deepEqual(games.map(game=>game.id),['QUIZ','REACTION','AUCTION','WORD_DUEL','BATTLESHIP'])
  assert.equal(gameInfo('UNKNOWN').id,'QUIZ')
})
test('private data scoped to room, player, round and phase',()=>{
  const state={roomId:'room',gameId:'game',round:1,party:{stage:'WORDS'}}
  const key=privateKey(state,'a')
  assert.notEqual(privateKey(state,'b'),key)
  assert.notEqual(privateKey({...state,round:2},'a'),key)
  assert.notEqual(privateKey({...state,party:{stage:'WORD_REVIEW'}},'a'),key)
  assert.equal(privateKey(state,null),'')
})
