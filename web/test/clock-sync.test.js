import test from 'node:test'
import assert from 'node:assert/strict'
import { clockSample,bestClockSample,signalVisible } from '../src/clockSync.js'
test('minimum round trip clock sample aligns distinct device clocks',()=>{
  const tv=bestClockSample([clockSample(100,300,10170),clockSample(400,420,10410)])
  const phone=clockSample(900,920,10410)
  assert.equal(tv.offset,10000)
  assert.equal(phone.offset,9500)
  assert.equal(signalVisible('WAIT',11000,tv.offset,999),false)
  assert.equal(signalVisible('WAIT',11000,phone.offset,1499),false)
  assert.equal(signalVisible('WAIT',11000,tv.offset,1000),true)
  assert.equal(signalVisible('WAIT',11000,phone.offset,1500),true)
  assert.equal(signalVisible('REVEAL',11000,tv.offset,1100),false)
})
test('unsynchronized clients fall back to authoritative server phase',()=>{
  assert.equal(signalVisible('WAIT',11000,null,5000),false)
  assert.equal(signalVisible('SIGNAL',11000,null,5000),true)
  assert.equal(clockSample(10,9,500),null)
})
