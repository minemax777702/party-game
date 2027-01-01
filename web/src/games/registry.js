import { defineAsyncComponent } from 'vue'

const boards = Object.freeze({
  'who-am-i': defineAsyncComponent(() => import('./who-am-i/Board.vue'))
})
const settings = Object.freeze({
  'who-am-i': {title:'Настройки «Кто я?»',action:'whoSettings',component:defineAsyncComponent(() => import('./who-am-i/Settings.vue'))}
})
const personalResults = Object.freeze({})

export function gameBoard(mode) { return boards[mode] || null }
export function gameSettings(mode) { return settings[mode] || null }
export function gamePersonalResult(mode) { return personalResults[mode] || null }
