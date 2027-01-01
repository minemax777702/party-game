export function roundPlace(party, id) {
  const index=(party?.places||[]).indexOf(id)
  return index<0?null:index+1
}
export function playerStatus(party, player) {
  const place=roundPlace(party,player.id)
  if(place!==null)return {label:place===1?'Первое место':place+' место',kind:'solved'}
  if(!player.connected)return {label:'Нет связи',kind:'offline'}
  if(party.step==='assign')return (party.assigned||[]).includes(player.id)?{label:'Готов',kind:'ready'}:{label:'Придумывает',kind:'waiting'}
  if(party.current===player.id)return {label:'Сейчас ходит',kind:'active'}
  if(['vote','guess'].includes(party.step))return (party.votes||[]).includes(player.id)?{label:'Ответил',kind:'ready'}:{label:'Готовит ответ',kind:'waiting'}
  return {label:'В игре',kind:'waiting'}
}
export function hasOtherGuessers(party) {
  const solved=new Set(party?.places||[])
  return (party?.order||[]).some(id=>id!==party?.current&&!solved.has(id))
}
export function voteStatus(party, player) {
  if(!['vote','guess'].includes(party?.step)||party.current===player.id||roundPlace(party,player.id)===null)return null
  if(!player.connected)return 'Нет связи'
  return (party.votes||[]).includes(player.id)?'Ответил':'Готовит ответ'
}
