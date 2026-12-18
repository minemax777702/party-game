import { fleetCues, renderFleetEffect } from './battleship/audio.js'

const defaultAudio = Object.freeze({
  cues: () => [],
  render: null,
  countdown: true,
  results: true
})

const profiles = Object.freeze({
  BATTLESHIP: Object.freeze({
    cues: fleetCues,
    render: renderFleetEffect,
    countdown: false,
    results: false
  })
})

export function gameAudio(mode) {
  return profiles[mode] || defaultAudio
}
