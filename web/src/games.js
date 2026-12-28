export const games = [
  {id:'QUIZ',title:'Викторина',minimum:2,icon:'star',description:'Ответы на вопросы и бонусы за скорость.'},
  {id:'REACTION',title:'Битва на реакцию',minimum:2,icon:'bolt',rounds:5,description:'Ждите сигнала и нажмите быстрее остальных. Фальстарт: −50 очков.'},
  {id:'WORD_DUEL',title:'Словесная дуэль',minimum:2,maximum:2,icon:'info',rounds:5,description:'Составляйте слова из общего набора букв.'},
  {id:'BATTLESHIP',title:'Морской бой',minimum:2,maximum:2,icon:'flag',description:'Расставьте флот и потопите все корабли соперника.'}
]
export function gameTitle(mode){return games.find(game=>game.id===mode)?.title||'Неизвестная игра'}
export function gameInfo(mode) { return games.find(game=>game.id===mode) || games[0] }
export function privateKey(state, playerId) {
  return state?.party && playerId ? [state.roomId,state.gameId,state.round,state.party.stage,playerId].join(':') : ''
}

const difficulty = {mixed:'Смешанная',easy:'Лёгкая',medium:'Средняя',hard:'Сложная'}
const playerCount = game => game.maximum === 2 ? '2 игрока' : 'от '+game.minimum+' игроков'
const roundSummary = game => game.rounds+' раундов'
const defaultUi = {
  lobby: (state, game) => [{icon:'star',text:roundSummary(game)},{icon:'users',text:playerCount(game)}],
  pause: state => !state.party,
  skip: state => !state.party,
  resultsBoard: false,
  rosterPhase: state => state.party && ['REVEAL','RESULTS'].includes(state.phase) ? 'PARTY_SCORE' : state.phase,
  questionStatus: (state, answered, count) => answered+' из '+count+' ответили',
  privatePolling: () => false,
  privateOnce: () => false
}
const interfaces = {
  QUIZ: {
    lobby: (state, game) => [{icon:'star',text:state.settings.rounds+' вопросов'},{icon:'timer',text:state.settings.seconds+' с'},{text:difficulty[state.settings.difficulty]},{icon:'users',text:playerCount(game)}]
  },
  WORD_DUEL: {
    lobby: (state, game) => [{icon:'star',text:roundSummary(game)},{icon:'timer',text:(state.wordSeconds||45)+' с'},{icon:'users',text:playerCount(game)}],
    pause: state => ['WORDS','WORD_REVIEW'].includes(state.party?.stage),
    skip: state => state.party?.stage==='WORDS',
    nativeAction: {label:'Словарь',icon:'info',url:'partygame://dictionary'},
    privatePolling: state => ['WORDS','WORD_REVIEW','REVEAL'].includes(state.party?.stage),
    privateOnce: state => state.party?.stage==='REVEAL'
  },
  BATTLESHIP: {
    lobby: (state, game) => [{icon:'star',text:'Поле 10 × 10'},{icon:'users',text:playerCount(game)}],
    pause: state => ['FLEET_SETUP','FLEET_FIRE'].includes(state.party?.stage),
    resultsBoard: true,
    rosterPhase: state => state.party ? 'PARTY_SCORE' : state.phase,
    questionStatus: (state, answered) => state.party?.stage==='FLEET_SETUP' ? answered+' / 2 готовы' : 'Выстрел '+state.round,
    privatePolling: state => !!state.party
  },
  REACTION: {
    signal: state => state.party
  }
}
export function gameUi(mode) {
  return {...defaultUi,...interfaces[mode || 'QUIZ']}
}
