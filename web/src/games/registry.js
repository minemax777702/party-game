const boards = Object.freeze({})
const settings = Object.freeze({})
const personalResults = Object.freeze({})

export function gameBoard(mode) { return boards[mode] || null }
export function gameSettings(mode) { return settings[mode] || null }
export function gamePersonalResult(mode) { return personalResults[mode] || null }
