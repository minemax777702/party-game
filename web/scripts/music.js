export const sampleRate = 22050
export const themes = {
  lobby: { bpm: 100, chords: [[60,64,67,71],[57,60,64,67],[53,57,60,64],[55,59,62,69]], melody: [null, 76, 79, null, 74, 76, 72, null, 72, null, 76, 79, null, 74, 72, null] },
  question: { bpm: 120, chords: [[57,60,64,67],[53,57,60,64],[60,64,67,71],[55,59,62,65]], melody: [null, 69, null, 72, 76, null, 72, null, null, 67, null, 71, 74, null, 71, null] },
  results: { bpm: 112, chords: [[60,64,67,72],[55,59,62,67],[57,60,64,69],[53,57,60,65]], melody: [72, 76, 79, null, 74, 76, 79, null, 76, 81, 79, null, 76, 72, 74, null] },
}
const tau = 2 * Math.PI
const frequency = note => 440 * 2 ** ((note - 69) / 12)

export function renderTheme(theme) {
  const beat = 60 / theme.bpm
  const samples = new Float32Array(Math.round(32 * beat * sampleRate))
  function tone(note, start, duration, level, kind) {
    const from = Math.round(start * sampleRate)
    const length = Math.round(duration * sampleRate)
    const hz = frequency(note)
    const attack = kind === 'pad' ? .16 : .012
    const release = kind === 'pad' ? .28 : .09
    for (let index = 0; index < length; index++) {
      const t = index / sampleRate
      const envelope = Math.max(0, Math.min(1, t / attack, (duration - t) / release))
      const angle = tau * hz * t
      const wave = kind === 'pad' ? Math.sin(angle) * .78 + Math.sin(angle * 2) * .16 + Math.sin(angle * 3) * .06
        : kind === 'bass' ? Math.sin(angle) * .85 + Math.sin(angle * 2) * .15
        : (Math.sin(angle) * .75 + Math.sin(angle * 2) * .19 + Math.sin(angle * 3) * .06) * Math.exp(-t * 2.5)
      samples[(from + index) % samples.length] += wave * envelope * level
    }
  }
  for (let bar = 0; bar < 8; bar++) {
    const chord = theme.chords[bar % theme.chords.length]
    for (const note of chord) tone(note, bar * 4 * beat, 4 * beat + .12, .028, 'pad')
    for (let step = 0; step < 8; step++) {
      const time = (bar * 4 + step / 2) * beat
      const note = chord[step % chord.length] + 12
      tone(note, time, beat * .46, .065, 'pluck')
      if (step % 2 === 0) tone(chord[0] - 12, time, beat * .8, .075, 'bass')
      const melody = theme.melody[(bar * 8 + step) % theme.melody.length]
      if (melody !== null) tone(melody, time, beat * .68, .055, 'pluck')
    }
  }
  // Fade both ends of the loop to prevent a click when a browser restarts playback.
  const edge = Math.round(.025 * sampleRate)
  for (let i = 0; i < edge; i++) {
    const gain = i / edge
    samples[i] *= gain
    samples[samples.length - 1 - i] *= gain
  }
  samples[0] = 0
  samples[samples.length - 1] = 0
  return samples
}

export function encodeWav(samples) {
  const buffer = Buffer.alloc(44 + samples.length * 2)
  buffer.write('RIFF', 0)
  buffer.writeUInt32LE(buffer.length - 8, 4)
  buffer.write('WAVEfmt ', 8)
  buffer.writeUInt32LE(16, 16)
  buffer.writeUInt16LE(1, 20)
  buffer.writeUInt16LE(1, 22)
  buffer.writeUInt32LE(sampleRate, 24)
  buffer.writeUInt32LE(sampleRate * 2, 28)
  buffer.writeUInt16LE(2, 32)
  buffer.writeUInt16LE(16, 34)
  buffer.write('data', 36)
  buffer.writeUInt32LE(samples.length * 2, 40)
  for (let i = 0; i < samples.length; i++) buffer.writeInt16LE(Math.round(Math.max(-1, Math.min(1, samples[i])) * 32767), 44 + i * 2)
  return buffer
}
