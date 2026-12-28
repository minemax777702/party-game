import quizUi, { descriptor as quiz } from './games/quiz/ui.js'
import reactionUi, { descriptor as reaction } from './games/reaction/ui.js'
import wordDuelUi, { descriptor as wordDuel } from './games/word-duel/ui.js'
import battleshipUi, { descriptor as battleship } from './games/battleship/ui.js'

export const games = [
  {...quiz,ui:quizUi},
  {...reaction,ui:reactionUi},
  {...wordDuel,ui:wordDuelUi},
  {...battleship,ui:battleshipUi}
]
export function gameTitle(mode){return games.find(game=>game.id===mode)?.title||'Неизвестная игра'}
export function gameInfo(mode) { return games.find(game=>game.id===mode) || games[0] }
export function privateKey(state, playerId) {
  return state?.party && playerId ? [state.roomId,state.gameId,state.round,state.party.stage,playerId].join(':') : ''
}

const defaultUi = {
  lobby: (state, game) => [{icon:'star',text:game.rounds+' раундов'},{icon:'users',text:game.maximum === 2 ? '2 игрока' : 'от '+game.minimum+' игроков'}],
  pause: state => !state.party,
  skip: state => !state.party,
  resultsBoard: false,
  rosterPhase: state => state.party && ['REVEAL','RESULTS'].includes(state.phase) ? 'PARTY_SCORE' : state.phase,
  questionStatus: (state, answered, count) => answered+' из '+count+' ответили',
  privatePolling: () => false,
  privateOnce: () => false
}
export function gameUi(mode) {
  return {...defaultUi,...gameInfo(mode).ui}
}
