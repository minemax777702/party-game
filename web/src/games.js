export const games = [
  {id:'QUIZ',title:'Викторина',minimum:2,icon:'star',description:'Ответы на вопросы и бонусы за скорость.'},
  {id:'REACTION',title:'Битва на реакцию',minimum:2,icon:'bolt',rounds:5,description:'Ждите сигнала и нажмите быстрее остальных. Фальстарт: −50 очков.'},
  {id:'BLUFF',title:'Правда или ложь',minimum:3,icon:'info',rounds:5,description:'Придумайте убедительную ложь, затем найдите настоящий ответ.'},
  {id:'FUNNY',title:'Самый смешной ответ',minimum:3,icon:'heart',rounds:5,description:'Придумайте ответ и голосуйте за самый смешной.'},
  {id:'SPY',title:'Шпион',minimum:4,icon:'orbit',rounds:3,description:'Задавайте вопросы и вычислите игрока, который не знает локацию.'},
  {id:'AUCTION',title:'Аукцион',minimum:2,maximum:2,icon:'star',rounds:8,description:'Тайные ставки, стартовый баланс 500. Выигрыш доступен в следующем раунде.'},
  {id:'TERRITORY',title:'Битва территорий',minimum:2,maximum:2,icon:'diamond',rounds:34,description:'Захватывайте соседние клетки поля 6 × 6.'},
  {id:'WORD_DUEL',title:'Словесная дуэль',minimum:2,maximum:2,icon:'info',rounds:5,description:'Составляйте слова из общего набора букв.'},
  {id:'COLOR_TRAP',title:'Цветовая ловушка',minimum:2,maximum:2,icon:'sun',rounds:10,description:'Выбирайте цвет надписи, игнорируя значение слова.'},
  {id:'BATTLESHIP',title:'Морской бой',minimum:2,maximum:2,icon:'flag',description:'Расставьте флот и потопите все корабли соперника.'}
]
export function gameInfo(mode) { return games.find(game=>game.id===mode) || games[0] }
export function privateKey(state, playerId) {
  return state?.party && playerId ? [state.roomId,state.gameId,state.round,state.party.stage,playerId].join(':') : ''
}
