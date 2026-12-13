import test from 'node:test'
import assert from 'node:assert/strict'
import { invitationCode, answerOutcome } from '../src/state.js'

test('QR invitation fills valid room code only', () => {
  assert.equal(invitationCode('?code=4827'),'4827')
  assert.equal(invitationCode('?code=0042'),'0042')
  for (const search of ['', '?code=123', '?code=abc1', '?code=12345']) assert.equal(invitationCode(search),'')
})

test('outcomes are hidden until reveal and distinguish missed answers', () => {
  const correct = {participating:true,result:{correct:true}}
  const incorrect = {participating:true,result:{correct:false}}
  const missed = {participating:true,result:null}
  assert.equal(answerOutcome(correct,'QUESTION'),null)
  assert.equal(answerOutcome(correct,'REVEAL'),'correct')
  assert.equal(answerOutcome(incorrect,'REVEAL'),'incorrect')
  assert.equal(answerOutcome(missed,'REVEAL'),'missed')
  assert.equal(answerOutcome({participating:false},'REVEAL'),null)
})
