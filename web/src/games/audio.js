
const defaultAudio = Object.freeze({
  cues: () => [],
  render: null,
  countdown: true,
  results: true
})

const profiles = Object.freeze({})

export function gameAudio(mode) {
  return profiles[mode] || defaultAudio
}
