export const games = [
  {id:'QUIZ',title:'Викторина',minimum:2,icon:'star',description:'Ответы на вопросы и бонусы за скорость.'},
  {id:'REACTION',title:'Битва на реакцию',minimum:2,icon:'bolt',rounds:5,description:'Ждите сигнала и нажмите быстрее остальных. Фальстарт: −50 очков.'},
  {id:'BLUFF',title:'Правда или ложь',minimum:3,icon:'info',rounds:5,description:'Придумайте убедительную ложь, затем найдите настоящий ответ.'},
  {id:'FUNNY',title:'Самый смешной ответ',minimum:3,icon:'heart',rounds:5,description:'Придумайте ответ и голосуйте за самый смешной.'},
  {id:'SPY',title:'Шпион',minimum:4,icon:'orbit',rounds:3,description:'Задавайте вопросы и вычислите игрока, который не знает локацию.'}
]
export function gameInfo(mode) { return games.find(game=>game.id===mode) || games[0] }
export function privateKey(state, playerId) {
  return state?.party && playerId ? [state.roomId,state.gameId,state.round,state.party.stage,playerId].join(':') : ''
}
