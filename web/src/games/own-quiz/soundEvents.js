const available = new Set(['correct','wrong','select','finish','round','ready','buzz','special','timeout'])
function sameGame(a,b) { return Boolean(a?.party&&b?.party&&a.roomId===b.roomId&&a.gameId===b.gameId) }
export function gameSoundEvent(previous,next) {
  if(!sameGame(previous,next)) {
    return previous?.phase==='LOBBY'&&previous.roomId===next?.roomId&&next?.party?.soundEvent==='round'?'round':null
  }
  const sequence=next.party.soundSequence
  if(!Number.isSafeInteger(sequence)||sequence<=(previous.party.soundSequence??0))return null
  return available.has(next.party.soundEvent)?next.party.soundEvent:null
}
export function timerSoundEvent(previous,next,beforeRemaining,remaining) {
  if(!sameGame(previous,next)||previous.round!==next.round||previous.paused||next.paused||
    !previous.party.timed||!next.party.timed||previous.party.revision!==next.party.revision)return null
  const seconds=Math.ceil(remaining/1000)
  return seconds>0&&seconds<=5&&seconds<Math.ceil(beforeRemaining/1000)?'tick':null
}
