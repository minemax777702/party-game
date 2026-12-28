<script setup>
import { computed, inject, onMounted, onUnmounted, ref, watch } from 'vue'
import { gameClockKey } from '../useGame.js'
import UiButton from './UiButton.vue'
import { gameAudio } from '../games/audio.js'
const remaining = inject(gameClockKey)
const props = defineProps({ phase: String, paused: Boolean, remoteEnabled: Boolean, remoteVolume: Number, gameState: Object })
const audioProfile = computed(() => gameAudio(props.gameState?.mode))
const enabled = ref(false)
const playing = ref(false)
const blocked = ref(false)
const volume = ref(.35)
const expanded = ref(false)
let audio
let attempt = 0
let effectsContext
let lastTick = -1
const effectBuffers = new Map()
const effectSources = new Set()
let effectGain
function stopGameEffects() {
  for(const source of effectSources) { try { source.stop() } catch {} }
  effectSources.clear()
}
function effectVolume() {
  if(effectGain)effectGain.gain.value=enabled.value&&props.remoteEnabled?Math.min(.85,volume.value*(props.remoteVolume??100)/100*1.6):0
}
function playGameCues(cues) {
  if(!cues.length||!enabled.value||!props.remoteEnabled||effectsContext?.state!=='running')return
  if(!effectGain){effectGain=effectsContext.createGain();effectGain.connect(effectsContext.destination)}
  effectVolume()
  const start=effectsContext.currentTime+.015
  for(const cue of cues){
    const key = `${props.gameState?.mode}:${cue.name}`
    let buffer=effectBuffers.get(key)
    if(!buffer){
      const samples=audioProfile.value.render(cue.name,effectsContext.sampleRate)
      buffer=effectsContext.createBuffer(1,samples.length,effectsContext.sampleRate)
      buffer.getChannelData(0).set(samples)
      effectBuffers.set(key,buffer)
    }
    const source=effectsContext.createBufferSource()
    source.buffer=buffer;source.connect(effectGain);effectSources.add(source)
    source.onended=()=>{effectSources.delete(source);source.disconnect()}
    source.start(start+cue.delay)
  }
}
watch(()=>props.gameState,(current,previous)=>{
  if(current?.gameId!==previous?.gameId||current?.roomId!==previous?.roomId||current?.phase==='LOBBY')stopGameEffects()
  if(current?.mode!==previous?.mode||current?.roomId!==previous?.roomId)effectBuffers.clear()
  playGameCues(audioProfile.value.cues(previous,current))
})
watch([enabled,volume,()=>props.remoteVolume,()=>props.remoteEnabled],()=>{
  effectVolume()
  if(!enabled.value||!props.remoteEnabled)stopGameEffects()
})
const track = computed(() => 'lobby')
function remember() {
  try { localStorage.setItem('party-tv-music', JSON.stringify({ enabled: enabled.value, volume: volume.value })) } catch {}
}
async function play() {
  if (!audio || !enabled.value || !props.remoteEnabled) return
  const current = ++attempt
  try {
    await audio.play()
    if (current === attempt) { playing.value = true; blocked.value = false }
  } catch {
    if (current === attempt) { playing.value = false; blocked.value = true }
  }
}
function unlockEffects() {
  const AudioContext = window.AudioContext || window.webkitAudioContext
  if (!AudioContext) return
  try { if (!effectsContext) effectsContext = new AudioContext(); effectsContext.resume().catch(()=>{}) } catch {}
}
function effect(notes) {
  if (!enabled.value || !props.remoteEnabled || !effectsContext || effectsContext.state !== "running") return
  const start = effectsContext.currentTime
  notes.forEach((note,index) => {
    const tone = effectsContext.createOscillator(), gain = effectsContext.createGain()
    const at = start + index * .12
    tone.frequency.value = note
    gain.gain.setValueAtTime(0,at)
    gain.gain.linearRampToValueAtTime(.08 * volume.value * (props.remoteVolume ?? 100) / 100,at+.015)
    gain.gain.exponentialRampToValueAtTime(.0001,at+.15)
    tone.connect(gain); gain.connect(effectsContext.destination)
    tone.onended = () => { tone.disconnect(); gain.disconnect() }
    tone.start(at); tone.stop(at+.16)
  })
}
watch(() => props.phase, (phase, previous) => { lastTick=-1; if(previous && phase==="REVEAL") effect([523,659,784]); if(previous && phase==="RESULTS" && audioProfile.value.results) effect([523,659,784,1047]) })
watch(remaining, remaining => { const second=Math.ceil((remaining||0)/1000); if(audioProfile.value.countdown && !props.paused && (props.phase==="COUNTDOWN" || props.phase==="QUESTION" && second<=5) && second>0 && second!==lastTick) {lastTick=second;effect([props.phase==="COUNTDOWN"?660:440])} })
function toggle() {
  unlockEffects()
  if (!audio) return
  if (enabled.value && playing.value) {
    enabled.value = false
    ++attempt
    audio.pause()
    playing.value = false
    blocked.value = false
  } else {
    enabled.value = true
    play()
  }
  remember()
}
watch(track, value => {
  if (!audio) return
  ++attempt
  playing.value = false
  audio.src = '/music/' + value + '.wav'
  if (enabled.value) play()
})
watch(volume, value => { if (audio) audio.volume = value * ((props.remoteVolume ?? 100) / 100); remember() })
watch(() => props.remoteEnabled, allowed => { if (!audio) return; if (!allowed) { ++attempt; audio.pause(); playing.value=false } else if (enabled.value) play() })
watch(() => props.remoteVolume, value => { if (audio) audio.volume = volume.value * ((value ?? 100) / 100) })
function unlockOnGesture(){if(enabled.value&&props.remoteEnabled)unlockEffects()}
onMounted(() => {
  window.addEventListener('pointerdown',unlockOnGesture)
  window.addEventListener('keydown',unlockOnGesture)
  try {
    const saved = JSON.parse(localStorage.getItem('party-tv-music') || '{}')
    enabled.value = saved.enabled === true
    if (typeof saved.volume === 'number') volume.value = Math.max(0, Math.min(1, saved.volume))
  } catch {}
  audio = new Audio('/music/' + track.value + '.wav')
  audio.loop = true
  audio.preload = 'none'
  audio.volume = volume.value * ((props.remoteVolume ?? 100) / 100)
  audio.addEventListener('pause', () => { playing.value = false })
  audio.addEventListener('playing', () => { playing.value = true; blocked.value = false })
  audio.addEventListener('error', () => { playing.value = false; if (enabled.value) blocked.value = true })
  if (enabled.value) play()
})
onUnmounted(() => { window.removeEventListener('pointerdown',unlockOnGesture);window.removeEventListener('keydown',unlockOnGesture);stopGameEffects();effectBuffers.clear();effectsContext?.close().catch(()=>{});effectsContext=null;effectGain=null; ++attempt; if (audio) { audio.pause(); audio.removeAttribute('src'); audio.load(); audio = null } })
</script>
<template>
  <div class="music-control">
    <UiButton variant="icon" :icon="playing?'volume':'muted'" :label="playing?'Выключить музыку':'Включить музыку'" :aria-pressed="playing" :disabled="!remoteEnabled" @click="toggle"/>
    <UiButton v-if="playing" variant="icon" icon="settings" label="Громкость музыки" :aria-expanded="expanded" @click="expanded=!expanded"/>
    <div v-if="expanded&&playing" class="music-popover"><label class="field" for="tv-volume">Громкость · {{Math.round(volume*100)}}%<input id="tv-volume" v-model.number="volume" type="range" min="0" max="1" step=".05"></label></div>
    <span v-if="blocked" class="sr-only" role="status">Нажмите кнопку включения музыки.</span>
  </div>
</template>
