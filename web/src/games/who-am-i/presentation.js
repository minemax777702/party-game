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
export function feedback(last, party) {
  const hasNextPlayer=hasOtherGuessers(party)
  switch(last){
    case 'Да':
    case 'Неверная догадка': return null
    case 'Нет': return {text:'Ответ: нет',kind:'neutral'}
    case 'Не знаю / нет большинства': return {text:'Нет однозначного ответа',kind:'neutral'}
    case 'Догадка не подтверждена': return {text:'Догадку не подтвердили',kind:'neutral'}
    case 'Время хода истекло': return {text:'Время вышло!',kind:'neutral'}
    case 'Нет ответов — ход передан': return hasNextPlayer?{text:'Переходим к следующему игроку',kind:'neutral'}:null
    case 'Ход передан': case 'Ход пропущен': return hasNextPlayer?{text:'Следующий игрок!',kind:'neutral'}:null
    default:return last?{text:last,kind:'positive'}:null
  }
}
