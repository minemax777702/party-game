import test from 'node:test'
import assert from 'node:assert/strict'
import { clockSample, bestClockSample } from '../src/clockSync.js'
test('clock offset uses the lowest latency sample', () => {
  assert.deepEqual(bestClockSample([clockSample(100,300,10170),clockSample(400,420,10410)]), {offset:10000,rtt:20})
  assert.equal(clockSample(10,9,500),null)
})
