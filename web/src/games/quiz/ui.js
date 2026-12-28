export const descriptor = {id:'QUIZ',title:'Викторина',minimum:2,icon:'star',description:'Ответы на вопросы и бонусы за скорость.'}

const difficulty = {mixed:'Смешанная',easy:'Лёгкая',medium:'Средняя',hard:'Сложная'}
export default {
  lobby: (state, game) => [{icon:'star',text:state.settings.rounds+' вопросов'},{icon:'timer',text:state.settings.seconds+' с'},{text:difficulty[state.settings.difficulty]},{icon:'users',text:game.maximum===2?'2 игрока':'от '+game.minimum+' игроков'}]
}
