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
