import test from 'node:test'
import assert from 'node:assert/strict'
import {games, gameInfo, gameUi, privateKey} from '../src/games.js'
test('empty registry has no fallback game and safe default policy',()=>{
  assert.equal(games.length,0)
  assert.equal(gameInfo(''),null)
  assert.equal(gameInfo('UNKNOWN'),null)
  assert.equal(gameUi('').privatePolling({}),false)
  assert.equal(privateKey({phase:'LOBBY'},'host'),'')
})
