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
export function feedback(last) {
  switch(last){
    case 'Да': return {text:'Да! Можно продолжать',kind:'positive'}
    case 'Нет': return {text:'Нет — ход переходит дальше',kind:'neutral'}
    case 'Не знаю / нет большинства': return {text:'Попробуйте другой вопрос',kind:'neutral'}
    case 'Неверная догадка': return {text:'Не в этот раз!',kind:'neutral'}
    case 'Догадка не подтверждена': return {text:'Догадку не подтвердили',kind:'neutral'}
    case 'Время хода истекло': return {text:'Время вышло!',kind:'neutral'}
    case 'Нет ответов — ход передан': return {text:'Переходим к следующему игроку',kind:'neutral'}
    case 'Ход передан': case 'Ход пропущен': return {text:'Следующий игрок!',kind:'neutral'}
    default:return last?{text:last,kind:'positive'}:null
  }
}
