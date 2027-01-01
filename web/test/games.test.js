import test from 'node:test'
import assert from 'node:assert/strict'
import {games, availableGames, gameInfo, gameUi, privateKey} from '../src/games.js'
test('server catalog controls availability without fallback',()=>{
  assert.equal(games.length,2)
  assert.equal(availableGames({games:[{id:'own-quiz'}]})[0].id,'own-quiz')
  assert.deepEqual(availableGames({games:[]}),[])
  assert.deepEqual(availableGames({games:[{id:'unknown'}]}),[])
  assert.equal(availableGames({games:[{id:'who-am-i'}]})[0].id,'who-am-i')
  assert.equal(gameInfo(''),null)
  assert.equal(gameUi('').privatePolling({}),false)
  assert.equal(privateKey({phase:'LOBBY'},'host'),'')
})
test('who am i private cards are fetched only in active stages',()=>{
  const ui=gameUi('who-am-i')
  assert.equal(ui.privatePolling({phase:'QUESTION',party:{stage:'WHO_PLAY'}}),true)
  assert.equal(ui.privatePolling({phase:'RESULTS',party:{stage:'RESULTS'}}),false)
  assert.equal(ui.privateOnce(),true)
})
