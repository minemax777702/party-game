import test from 'node:test'
import assert from 'node:assert/strict'
import {fleetCues,fleetEffectNames,renderFleetEffect} from '../src/games/battleship/audio.js'
for(const name of fleetEffectNames)test(name+' is a bounded original effect',()=>{
  const samples=renderFleetEffect(name)
  assert.ok(samples.length>2000)
  assert.equal(samples[0],0)
  assert.equal(samples.at(-1),0)
  assert.ok(samples.some(value=>Math.abs(value)>.05))
  assert.ok(samples.every(value=>Number.isFinite(value)&&Math.abs(value)<=.951))
})
function state(stage,cell=null,mark=null,ready=0){
  const marks=Array(100).fill('unknown')
  if(cell!==null)marks[cell]=mark
  return {mode:'BATTLESHIP',roomId:'room',gameId:'match',players:[{participating:true,answered:ready>0},{participating:true,answered:ready>1}],party:{stage,lastTarget:cell!==null?'b':null,lastShot:cell,fleets:{b:marks}}}
}
test('shoots once per new server-confirmed cell, including the final shot',()=>{
  const start=state('FLEET_FIRE')
  const hit=state('FLEET_FIRE',12,'hit')
  const miss=state('FLEET_FIRE',18,'miss')
  const final=state('RESULTS',21,'sunk')
  assert.deepEqual(fleetCues(start,hit).map(c=>c.name),['shot','hit'])
  assert.deepEqual(fleetCues(hit,structuredClone(hit)),[])
  assert.deepEqual(fleetCues(hit,miss).map(c=>c.name),['shot','miss'])
  assert.deepEqual(fleetCues(miss,final).map(c=>c.name),['shot','sunk','victory'])
  assert.deepEqual(fleetCues(null,final),[])
  assert.deepEqual(fleetCues(final,{...final,gameId:'new'}),[])
})
test('fleet ready and start are derived from stage and readiness',()=>{
  const setup=state('FLEET_SETUP')
  const ready=state('FLEET_SETUP',null,null,1)
  assert.deepEqual(fleetCues(setup,ready).map(c=>c.name),['ready'])
  assert.deepEqual(fleetCues(ready,state('FLEET_FIRE')).map(c=>c.name),['start'])
})
