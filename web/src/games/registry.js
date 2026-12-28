import QuizBoard from './quiz/Board.vue'
import ReactionBoard from './reaction/Board.vue'
import WordDuelBoard from './word-duel/Board.vue'
import BattleshipBoard from './battleship/Board.vue'

const boards = Object.freeze({
  QUIZ: QuizBoard,
  REACTION: ReactionBoard,
  WORD_DUEL: WordDuelBoard,
  BATTLESHIP: BattleshipBoard
})

export function gameBoard(mode) {
  return boards[mode] || boards.QUIZ
}

import QuizSettings from './quiz/Settings.vue'
import WordDuelSettings from './word-duel/Settings.vue'
import BattleshipSettings from './battleship/Settings.vue'

const settings = Object.freeze({
  QUIZ: { component: QuizSettings, action: 'configure', title: 'Настройки игры' },
  WORD_DUEL: { component: WordDuelSettings, action: 'configureWordDuel', title: 'Словесная дуэль' },
  BATTLESHIP: { component: BattleshipSettings, action: 'configureFleet', title: 'Морской бой' }
})

export function gameSettings(mode) {
  return settings[mode] || null
}


import QuizPersonalResult from './quiz/PersonalResult.vue'
const personalResults = Object.freeze({ QUIZ: QuizPersonalResult })
export function gamePersonalResult(mode) {
  return personalResults[mode] || null
}
