import { defineAsyncComponent } from 'vue'

const enabled = typeof __PARTY_WHO_AM_I__ === 'undefined' || __PARTY_WHO_AM_I__
const quizEnabled = typeof __PARTY_OWN_QUIZ__ === 'undefined' || __PARTY_OWN_QUIZ__
const boards = Object.freeze({
  ...(enabled ? {'who-am-i': defineAsyncComponent(() => import('./who-am-i/Board.vue'))} : {}),
  ...(quizEnabled ? {'own-quiz': defineAsyncComponent(() => import('./own-quiz/Board.vue'))} : {})
})
const settings = Object.freeze({
  ...(enabled ? {'who-am-i': {title:'Настройки «Кто я?»',action:'whoSettings',component:defineAsyncComponent(() => import('./who-am-i/Settings.vue'))}} : {}),
  ...(quizEnabled ? {'own-quiz': {title:'Настройки «Своя игра»',action:'quizSettings',component:defineAsyncComponent(() => import('./own-quiz/Settings.vue'))}} : {})
})
const personalResults = Object.freeze({})
const sounds = Object.freeze({
  ...(enabled ? {'who-am-i': defineAsyncComponent(() => import('./who-am-i/Sound.vue'))} : {}),
  ...(quizEnabled ? {'own-quiz': defineAsyncComponent(() => import('./own-quiz/Sound.vue'))} : {})
})

export function gameBoard(mode) { return boards[mode] || null }
export function gameSettings(mode) { return settings[mode] || null }
export function gamePersonalResult(mode) { return personalResults[mode] || null }

export function gameSound(mode) { return sounds[mode] || null }
