import test from 'node:test'
import assert from 'node:assert/strict'
import {roundPlace,playerStatus,feedback,hasOtherGuessers,voteStatus} from '../src/games/who-am-i/presentation.js'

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

test('turn transfer feedback is hidden when only the current player remains',()=>{
  const party={order:['first','second','third'],places:['first','second'],current:'third'}
  for(const last of ['Нет ответов — ход передан','Ход передан','Ход пропущен']){
    assert.equal(feedback(last,party),null)
    assert.equal(feedback(last),null)
    assert.equal(feedback(last,{...party,places:['first']}).kind,'neutral')
  }
  assert.deepEqual(feedback('Время хода истекло',party),{text:'Время вышло!',kind:'neutral'})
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
