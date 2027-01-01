import test from 'node:test'
import assert from 'node:assert/strict'
import { gameSoundEvent, timerSoundEvent } from '../src/games/own-quiz/soundEvents.js'
const state=(sequence,event,round=1)=>({roomId:'r',gameId:'g',round,party:{soundSequence:sequence,soundEvent:event,revision:1,timed:true}})
test('effects follow server sequence without repeating on identical snapshots',()=>{
  const a=state(1,'round'), b=state(2,'correct')
  assert.equal(gameSoundEvent(a,b),'correct')
  assert.equal(gameSoundEvent(b,b),null)
  assert.equal(gameSoundEvent(b,a),null)
  assert.equal(gameSoundEvent(null,b),null)
  assert.equal(gameSoundEvent(b,state(3,'round',2)),'round')
  assert.equal(gameSoundEvent({phase:'LOBBY',roomId:'r'},a),'round')
})
test('timer ticks only as an active phase counts down',()=>{
  const a=state(1,'round')
  assert.equal(timerSoundEvent(a,a,6100,5000),'tick')
  assert.equal(timerSoundEvent(a,a,5000,4900),null)
  assert.equal(timerSoundEvent(a,{...a,paused:true},4100,4000),null)
  assert.equal(timerSoundEvent(a,a,1000,0),null)
})
