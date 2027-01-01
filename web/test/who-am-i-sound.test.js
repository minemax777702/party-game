import test from 'node:test'
import assert from 'node:assert/strict'
import { gameSoundEvent, timerSoundEvent } from '../src/games/who-am-i/soundEvents.js'

function state(sequence, event, extra = {}) {
  return { roomId:'room', gameId:'game', round:1, paused:false,
    party:{ soundSequence:sequence, soundEvent:event, revision:1, timed:true, ...extra } }
}

test('repeated identical answers each play once; unchanged packets and new rounds do not replay', () => {
  const first = state(1, 'yes')
  const second = state(2, 'yes')
  assert.equal(gameSoundEvent(first, second), 'yes')
  assert.equal(gameSoundEvent(second, second), null)
  assert.equal(gameSoundEvent(second, first), null)
  assert.equal(gameSoundEvent(null, second), null)
  assert.equal(gameSoundEvent(second, {...second, round:2}), null)
  assert.equal(gameSoundEvent(second, state(3, 'solved')), 'solved')
  assert.equal(gameSoundEvent(second, state(3, 'replacement')), null)
})

test('timer ticks only on a descending second within the same active timer', () => {
  const current = state(1, 'yes')
  assert.equal(timerSoundEvent(current, current, 6100, 5000), 'tick')
  assert.equal(timerSoundEvent(current, current, 5000, 4900), null)
  assert.equal(timerSoundEvent(current, current, 4100, 4000), 'tick')
  assert.equal(timerSoundEvent(current, current, 1000, 0), null)
  assert.equal(timerSoundEvent(current, {...current, paused:true}, 4100, 4000), null)
  assert.equal(timerSoundEvent(current, state(1, 'yes', {revision:2}), 4100, 4000), null)
  assert.equal(timerSoundEvent(current, current, 4100, 60000), null)
})
