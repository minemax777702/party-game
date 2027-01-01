import test from 'node:test'
import assert from 'node:assert/strict'
import {roundPlace,playerStatus,feedback} from '../src/games/who-am-i/presentation.js'

test('solved players keep their place even when voting or disconnected',()=>{
  const party={places:['first','second'],step:'vote',current:'third',votes:['first']}
  assert.equal(roundPlace(party,'first'),1)
  assert.equal(roundPlace(party,'third'),null)
  assert.deepEqual(playerStatus(party,{id:'first',connected:false}),{label:'Первое место',kind:'solved'})
  assert.equal(playerStatus(party,{id:'second',connected:true}).kind,'solved')
  assert.equal(playerStatus(party,{id:'third',connected:true}).kind,'active')
  assert.equal(playerStatus(party,{id:'fourth',connected:false}).kind,'offline')
})
test('progress reflects submitted answers and manual assignment',()=>{
  assert.equal(playerStatus({step:'vote',votes:['p']},{id:'p',connected:true}).kind,'ready')
  assert.equal(playerStatus({step:'vote',votes:[]},{id:'p',connected:true}).kind,'waiting')
  assert.equal(playerStatus({step:'assign',assigned:['p']},{id:'p',connected:true}).kind,'ready')
})
test('redundant positive answer and incorrect guess feedback are hidden',()=>{
  assert.equal(feedback('Да'),null)
  assert.equal(feedback('Неверная догадка'),null)
  assert.deepEqual(feedback('Нет'),{text:'Ответ: нет',kind:'neutral'})
  assert.equal(feedback(''),null)
})
