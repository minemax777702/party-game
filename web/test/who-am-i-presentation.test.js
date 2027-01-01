import test from 'node:test'
import assert from 'node:assert/strict'
import {roundPlace,playerStatus,hasOtherGuessers,voteStatus,pluralRu,turnLabel,solvedLabel} from '../src/games/who-am-i/presentation.js'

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
test('last guesser cannot transfer a turn to another player',()=>{
  const party={order:['first','second'],places:['first'],current:'second'}
  assert.equal(hasOtherGuessers(party),false)
  assert.equal(hasOtherGuessers({...party,places:[]}),true)
})
test('TV roster exposes voting progress for solved players without losing their rank',()=>{
  const party={step:'guess',current:'second',places:['first'],votes:['first']}
  const player={id:'first',connected:true}
  assert.equal(voteStatus(party,player),'Ответил')
  assert.equal(voteStatus({...party,votes:[]},player),'Готовит ответ')
  assert.equal(voteStatus(party,{...player,connected:false}),'Нет связи')
  assert.equal(voteStatus({...party,step:'ask'},player),null)
  assert.equal(roundPlace(party,player.id),1)
})

test('Russian number forms and round ranks use own turns with ties',()=>{
  assert.deepEqual([1,2,3,4,5,11,21,22].map(n=>n+' '+pluralRu(n,'раунд','раунда','раундов')),['1 раунд','2 раунда','3 раунда','4 раунда','5 раундов','11 раундов','21 раунд','22 раунда'])
  const party={places:['a','b','c'],turnCounts:{a:3,b:1,c:1}}
  assert.equal(roundPlace(party,'a'),3)
  assert.equal(roundPlace(party,'b'),1)
  assert.equal(roundPlace(party,'c'),1)
  assert.equal(solvedLabel(party,'a'),'Угадал за 3 хода')
  assert.equal(turnLabel(5),'5 ходов')
})
