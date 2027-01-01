<script setup>
import { inject, onUnmounted, ref, watch } from 'vue'
import UiButton from '../../components/UiButton.vue'
import { gameClockKey } from '../../useGame.js'
import { gameSoundEvent, timerSoundEvent } from './soundEvents.js'
import yes from './sounds/confirmation_001.ogg?no-inline'
import no from './sounds/error_001.ogg?no-inline'
import unknown from './sounds/question_001.ogg?no-inline'
import solved from './sounds/confirmation_004.ogg?no-inline'
import tick from './sounds/tick_001.ogg?no-inline'
import timeout from './sounds/bong_001.ogg?no-inline'

const props = defineProps({ state: Object, online: Boolean })
const remaining = inject(gameClockKey, ref(0))
const enabled = ref(false)
const failed = ref(false)
const effects = { yes, no, unknown, solved, tick, timeout }
let audio = null
let playback = 0

function stop() {
  playback++
  audio?.pause()
}

async function play(event) {
  if (!enabled.value || !effects[event]) return
  if (event === 'tick' && audio && !audio.paused && !audio.ended) return
  if (!audio) {
    audio = new Audio()
    audio.preload = 'auto'
    audio.volume = 0.55
  }
  stop()
  const attempt = playback
  try {
    audio.src = effects[event]
    audio.currentTime = 0
    await audio.play()
    if (attempt === playback) failed.value = false
  } catch {
    if (attempt === playback) {
      enabled.value = false
      failed.value = true
    }
  }
}

function toggle() {
  if (enabled.value) {
    enabled.value = false
    stop()
  } else {
    enabled.value = true
    failed.value = false
    void play('yes')
  }
}

watch(() => [props.online, props.state, remaining.value], (next, previous) => {
  if (!next[0]) {
    stop()
    return
  }
  if (!enabled.value || !previous?.[0]) return
  const event = gameSoundEvent(previous[1], next[1])
  if (event) {
    void play(event)
    return
  }
  const timer = timerSoundEvent(previous[1], next[1], previous[2], next[2])
  if (timer) void play(timer)
})

onUnmounted(() => {
  stop()
  if (audio) {
    audio.removeAttribute('src')
    audio.load()
    audio = null
  }
})
</script>
<template>
  <UiButton variant="icon" :icon="enabled ? 'volume' : 'muted'" :label="failed ? 'Звук недоступен. Повторить' : enabled ? 'Выключить игровые звуки' : 'Включить игровые звуки'" :aria-pressed="enabled" @click="toggle"/>
</template>
