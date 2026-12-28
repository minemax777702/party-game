export function acceptState(current, incoming) {
  return incoming?.type === 'state' && Number.isSafeInteger(incoming.sequence) &&
    typeof incoming.roomId === 'string' &&
    (!current || current.roomId !== incoming.roomId || incoming.sequence > current.sequence)
}

function equalJson(left, right) {
  if (left === right) return true
  if (left === null || right === null || typeof left !== 'object' || typeof right !== 'object') return false
  if (Array.isArray(left) !== Array.isArray(right)) return false
  if (Array.isArray(left)) {
    if (left.length !== right.length) return false
    for (let index = 0; index < left.length; index++) {
      if (!equalJson(left[index], right[index])) return false
    }
    return true
  }
  const keys = Object.keys(left)
  if (keys.length !== Object.keys(right).length) return false
  for (const key of keys) {
    if (!Object.prototype.hasOwnProperty.call(right, key) || !equalJson(left[key], right[key])) return false
  }
  return true
}

// The transport envelope and timer are not presentation state.
export function mergePresentation(current, incoming) {
  const { sequence, remaining, type, serverNow, ...data } = incoming
  if (!current || current.roomId !== data.roomId) return data
  let changed = false
  const next = {}
  for (const [key, value] of Object.entries(data)) {
    const previous = current[key]
    const equal = equalJson(previous, value)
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
  const ranks = new Map()
  return sorted.map((player, index) => {
    if (!ranks.has(player.score)) ranks.set(player.score, index + 1)
    return { ...player, rank: ranks.get(player.score) }
  })
}

export function invitationCode(search) {
  const code = new URLSearchParams(search).get('code') || ''
  return /^[0-9]{4}$/.test(code) ? code : ''
}

