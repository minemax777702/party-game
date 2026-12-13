<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
const props = defineProps({ phase: String, remaining: Number, paused: Boolean, remoteEnabled: Boolean, remoteVolume: Number })
const enabled = ref(false)
const playing = ref(false)
const blocked = ref(false)
const volume = ref(.35)
const expanded = ref(false)
let audio
let attempt = 0
let effectsContext
let lastTick = -1
const track = computed(() => props.phase === 'QUESTION' ? 'question' : props.phase === 'RESULTS' ? 'results' : 'lobby')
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
    tone.start(at); tone.stop(at+.16)
  })
}
watch(() => props.phase, (phase, previous) => { lastTick=-1; if(previous && phase==="REVEAL") effect([523,659,784]); if(previous && phase==="RESULTS") effect([523,659,784,1047]) })
watch(() => props.remaining, remaining => { const second=Math.ceil((remaining||0)/1000); if(!props.paused && (props.phase==="COUNTDOWN" || props.phase==="QUESTION" && second<=5) && second>0 && second!==lastTick) {lastTick=second;effect([props.phase==="COUNTDOWN"?660:440])} })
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
onMounted(() => {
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
onUnmounted(() => { effectsContext?.close(); ++attempt; if (audio) { audio.pause(); audio.removeAttribute('src'); audio.load(); audio = null } })
</script>
<template>
  <div class="relative flex items-center gap-2">
    <button type="button" class="inline-flex min-h-11 items-center gap-2 rounded-xl border border-stroke bg-panel px-3 py-2 text-sm font-semibold text-[#f5f5f7]" :aria-label="playing ? 'Выключить музыку' : 'Включить музыку'" :aria-pressed="playing" :disabled="!remoteEnabled" @click="toggle">
      <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 9v6h4l5 4V5L7 9H3Z"/><template v-if="playing"><path d="M15 9a4 4 0 0 1 0 6M18 5a9 9 0 0 1 0 14"/></template><template v-else><path d="m16 9 5 6m0-6-5 6"/></template></svg>
      <span>{{ playing ? 'Музыка' : 'Включить музыку' }}</span>
    </button>
    <button v-if="playing" type="button" class="rounded-xl border border-stroke bg-panel p-3 text-muted" aria-label="Громкость музыки" :aria-expanded="expanded" @click="expanded = !expanded">
      <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" aria-hidden="true"><path d="M4 7h16M4 17h16"/><circle cx="9" cy="7" r="3" fill="#1b1f2b"/><circle cx="15" cy="17" r="3" fill="#1b1f2b"/></svg>
    </button>
    <div v-if="expanded && playing" class="absolute right-0 top-full z-10 mt-2 w-52 rounded-xl border border-stroke bg-panel p-4">
      <label class="block text-sm" for="tv-volume">Громкость {{ Math.round(volume * 100) }}%</label>
      <input id="tv-volume" v-model.number="volume" class="mt-3 w-full accent-accent" type="range" min="0" max="1" step=".05">
    </div>
    <span v-if="blocked" class="sr-only" role="status">Для воспроизведения нажмите кнопку включения музыки.</span>
  </div>
</template>
