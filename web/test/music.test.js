import test from 'node:test'
import assert from 'node:assert/strict'
import { themes, renderTheme, encodeWav, sampleRate } from '../scripts/music.js'
for (const [name, theme] of Object.entries(themes)) {
  test(name + ' is a valid original PCM loop', () => {
    const samples = renderTheme(theme)
    const wav = encodeWav(samples)
    assert.equal(wav.toString('ascii', 0, 4), 'RIFF')
    assert.equal(wav.toString('ascii', 8, 12), 'WAVE')
    assert.equal(wav.readUInt32LE(24), sampleRate)
    assert.equal(wav.readUInt32LE(40), samples.length * 2)
    assert.equal(wav.length, 44 + samples.length * 2)
    assert.equal(samples[0], 0)
    assert.equal(samples[samples.length - 1] + 0, 0)
    assert.ok(samples.some(value => Math.abs(value) > .05))
    assert.ok(samples.every(value => Number.isFinite(value) && Math.abs(value) < 1))
  })
}
