import { whoAmI } from './games/who-am-i/definition.js'
import { ownQuiz } from './games/own-quiz/definition.js'
import { pluralRu } from './games/who-am-i/presentation.js'

export const games = Object.freeze(
  [
    ...((typeof __PARTY_WHO_AM_I__ === 'undefined' || __PARTY_WHO_AM_I__) ? [whoAmI] : []),
    ...((typeof __PARTY_OWN_QUIZ__ === 'undefined' || __PARTY_OWN_QUIZ__) ? [ownQuiz] : [])
  ]
)
export function availableGames(state) {
  const enabled = new Set((state?.games || []).map(game => game.id))
  return games.filter(game => enabled.has(game.id))
}
export function gameTitle(mode){return games.find(game=>game.id===mode)?.title||'Неизвестная игра'}
export function gameInfo(mode) { return games.find(game=>game.id===mode) || null }
export function privateKey(state, playerId) {
  return state?.party && playerId ? [state.roomId,state.gameId,state.round,state.party.stage,playerId,state.party.privateVersion??''].join(':') : ''
}

const defaultUi = {
  lobby: (state, game) => [{icon:'star',text:game.rounds+' '+pluralRu(game.rounds,'раунд','раунда','раундов')},{icon:'users',text:game.maximum === 2 ? '2 игрока' : 'от '+game.minimum+' игроков'}],
  pause: state => !state.party,
  skip: state => !state.party,
  resultsBoard: false,
  ownsResults: false,
  ownsTvLayout: false,
  compactHostControls: false,
  rosterPhase: state => state.party && ['REVEAL','RESULTS'].includes(state.phase) ? 'PARTY_SCORE' : state.phase,
  questionStatus: (state, answered, count) => answered+' из '+count+' ответили',
  privatePolling: () => false,
  privateOnce: () => false
}
export function gameUi(mode) {
  return {...defaultUi,...gameInfo(mode)?.ui}
}
