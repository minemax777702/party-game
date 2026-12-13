export function acceptState(current, incoming) {
  return incoming?.type === 'state' && Number.isSafeInteger(incoming.sequence) &&
    typeof incoming.roomId === 'string' &&
    (!current || current.roomId !== incoming.roomId || incoming.sequence > current.sequence)
}

// The transport envelope and timer are not presentation state.
export function mergePresentation(current, incoming) {
  const { sequence, remaining, type, serverNow, ...data } = incoming
  if (!current || current.roomId !== data.roomId) return data
  let changed = false
  const next = {}
  for (const [key, value] of Object.entries(data)) {
    const previous = current[key]
    const equal = previous === value || (
      value !== null && typeof value === 'object' &&
      JSON.stringify(previous) === JSON.stringify(value)
    )
    next[key] = equal ? previous : value
    if (!equal) changed = true
  }
  return changed || Object.keys(current).length !== Object.keys(next).length ? next : current
}

export function remainingAt(anchor, now) {
  return Math.max(0, anchor.remaining - (anchor.running ? Math.max(0, now - anchor.at) : 0))
}

export function rank(players) {
  const sorted = [...players].sort((a, b) => (b.score ?? 0) - (a.score ?? 0))
  return sorted.map(player => ({ ...player, rank: sorted.findIndex(item => item.score === player.score) + 1 }))
}

export function invitationCode(search) {
  const code = new URLSearchParams(search).get('code') || ''
  return /^[0-9]{4}$/.test(code) ? code : ''
}

export function answerOutcome(player, phase) {
  if (phase !== 'REVEAL' || !player.participating) return null
  if (!player.result) return 'missed'
  return player.result.correct === true ? 'correct' : 'incorrect'
}
