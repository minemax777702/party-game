import test from 'node:test'
import assert from 'node:assert/strict'
import { invitationCode } from '../src/state.js'

test('QR invitation fills valid room code only', () => {
  assert.equal(invitationCode('?code=4827'),'4827')
  assert.equal(invitationCode('?code=0042'),'0042')
  for (const search of ['', '?code=123', '?code=abc1', '?code=12345']) assert.equal(invitationCode(search),'')
})

