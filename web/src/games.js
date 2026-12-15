export const games = [
  {id:'QUIZ',title:'Викторина',minimum:2,icon:'star',description:'Ответы на вопросы и бонусы за скорость.'},
  {id:'REACTION',title:'Битва на реакцию',minimum:2,icon:'bolt',rounds:5,description:'Ждите сигнала и нажмите быстрее остальных. Фальстарт: −50 очков.'},
  {id:'AUCTION',title:'Аукцион',minimum:2,maximum:2,icon:'star',rounds:8,description:'Тайные ставки, стартовый баланс 500. Выигрыш доступен в следующем раунде.'},
  {id:'WORD_DUEL',title:'Словесная дуэль',minimum:2,maximum:2,icon:'info',rounds:5,description:'Составляйте слова из общего набора букв.'},
  {id:'BATTLESHIP',title:'Морской бой',minimum:2,maximum:2,icon:'flag',description:'Расставьте флот и потопите все корабли соперника.'}
]
const retiredTitles={BLUFF:'Правда или ложь',FUNNY:'Самый смешной ответ',SPY:'Шпион',TERRITORY:'Битва территорий',COLOR_TRAP:'Цветовая ловушка'}
export function gameTitle(mode){return games.find(game=>game.id===mode)?.title||retiredTitles[mode]||games[0].title}
export function gameInfo(mode) { return games.find(game=>game.id===mode) || games[0] }
export function privateKey(state, playerId) {
  return state?.party && playerId ? [state.roomId,state.gameId,state.round,state.party.stage,playerId].join(':') : ''
}
