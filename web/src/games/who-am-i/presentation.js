export function roundPlace(party, id) {
  const places=party?.places||[]
  const index=places.indexOf(id)
  if(index<0)return null
  if(!party?.turnCounts)return index+1
  const turns=party.turnCounts[id]??1
  return 1+places.filter(player=>(party.turnCounts[player]??1)<turns).length
}
export function pluralRu(count, one, few, many) {
  const number=Math.abs(Math.trunc(count))
  const remainder=number%100
  return remainder>=11&&remainder<=14?many:number%10===1?one:number%10>=2&&number%10<=4?few:many
}
export function turnLabel(count) {
  return count+' '+pluralRu(count,'ход','хода','ходов')
}
export function solvedLabel(party,id) {
  const count=party?.turnCounts?.[id]
  if(count!=null)return 'Угадал за '+turnLabel(count)
  const place=roundPlace(party,id)
  return place===1?'Первое место':place+' место'
}
export function playerStatus(party, player) {
  const place=roundPlace(party,player.id)
  if(place!==null)return {label:solvedLabel(party,player.id),kind:'solved'}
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
