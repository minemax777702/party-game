export function acceptState(current, incoming) {
  return incoming?.type === 'state' && Number.isSafeInteger(incoming.sequence) &&
    (!current || current.roomId !== incoming.roomId || incoming.sequence > current.sequence)
}
export function rank(players) {
  const sorted = [...players].sort((a, b) => (b.score ?? 0) - (a.score ?? 0))
  return sorted.map(player => ({ ...player, rank: sorted.findIndex(item => item.score === player.score) + 1 }))
}
