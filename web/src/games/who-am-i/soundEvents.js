const available = new Set(['yes', 'no', 'unknown', 'solved', 'timeout'])

function sameRound(previous, next) {
  return Boolean(previous?.party && next?.party &&
    previous.roomId === next.roomId && previous.gameId === next.gameId &&
    previous.round === next.round)
}

export function gameSoundEvent(previous, next) {
  if (!sameRound(previous, next)) return null
  const sequence = next.party.soundSequence
  if (!Number.isSafeInteger(sequence) || sequence <= (previous.party.soundSequence ?? 0)) return null
  return available.has(next.party.soundEvent) ? next.party.soundEvent : null
}

export function timerSoundEvent(previous, next, previousRemaining, remaining) {
  if (!sameRound(previous, next) || previous.paused || next.paused ||
      !next.party.timed || !previous.party.timed ||
      previous.party.revision !== next.party.revision) return null
  const before = Math.ceil(previousRemaining / 1000)
  const seconds = Math.ceil(remaining / 1000)
  return seconds > 0 && seconds <= 5 && seconds < before ? 'tick' : null
}
