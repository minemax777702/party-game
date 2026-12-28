import test from 'node:test'
import assert from 'node:assert/strict'
import { games, gameInfo, gameTitle, privateKey } from '../src/games.js'
test('four games with defined participant limits',()=>{
  assert.equal(games.length,4)
  assert.deepEqual(games.map(game=>game.id),['QUIZ','REACTION','WORD_DUEL','BATTLESHIP'])
  assert.equal(gameInfo('UNKNOWN').id,'QUIZ')
  assert.equal(gameTitle('UNKNOWN'),'Неизвестная игра')
})
test('private data scoped to room, player, round and phase',()=>{
  const state={roomId:'room',gameId:'game',round:1,party:{stage:'WORDS'}}
  const key=privateKey(state,'a')
  assert.notEqual(privateKey(state,'b'),key)
  assert.notEqual(privateKey({...state,round:2},'a'),key)
  assert.notEqual(privateKey({...state,party:{stage:'WORD_REVIEW'}},'a'),key)
  assert.equal(privateKey(state,null),'')
})


test('game policies scope controls and private polling', async () => {
  const { gameUi } = await import('../src/games.js')
  const words = {party:{stage:'WORDS'}}
  const review = {party:{stage:'WORD_REVIEW'}}
  const reveal = {party:{stage:'REVEAL'}}
  const setup = {party:{stage:'FLEET_SETUP'}}
  assert.equal(gameUi('WORD_DUEL').pause(words), true)
  assert.equal(gameUi('WORD_DUEL').skip(review), false)
  assert.equal(gameUi('WORD_DUEL').privateOnce(reveal), true)
  assert.equal(gameUi('WORD_DUEL').refreshAfterCommand('word'), true)
  assert.equal(gameUi('BATTLESHIP').pause(setup), true)
  assert.equal(gameUi('BATTLESHIP').skip(setup), false)
  assert.equal(gameUi('BATTLESHIP').privatePolling(setup), true)
  assert.equal(gameUi('BATTLESHIP').questionStatus(setup,1,2), '1 / 2 готовы')
  assert.equal(gameUi('REACTION').pause({party:{stage:'WAIT'}}), false)
  assert.equal(gameUi('QUIZ').pause({party:null}), true)
  assert.equal(gameUi('QUIZ').privatePolling({party:null}), false)
})
