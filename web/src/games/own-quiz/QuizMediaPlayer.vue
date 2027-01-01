<script setup>
import { computed, ref, watch, nextTick } from 'vue'
import Icon from '../../components/Icon.vue'

const props = defineProps({ items: {type:Array,default:()=>[]}, paused:Boolean, active:Boolean })
const index = ref(0)
const element = ref(null)
const status = ref('loading')
const playing = ref(false)
const duration = ref(0)
const position = ref(0)
const muted = ref(false)
const current = computed(()=>props.items[index.value])
const isVideo = computed(()=>current.value?.mime.startsWith('video/'))
const isImage = computed(()=>current.value?.mime.startsWith('image/'))
const source = computed(()=>current.value?'/game-media/own-quiz/'+current.value.id:'')
const label = computed(()=>status.value==='error'?'Не удалось воспроизвести':status.value==='loading'?'Загрузка…':status.value==='ended'?'Просмотр завершён':status.value==='blocked'?'Нажмите для воспроизведения':playing.value?'Воспроизведение':'Пауза')
function clock(value) {
  const time=Math.max(0,Math.floor(Number.isFinite(value)?value:0))
  return Math.floor(time/60)+':'+String(time%60).padStart(2,'0')
}
function reset() {status.value='loading';playing.value=false;duration.value=0;position.value=0}
async function play(){
  if(!element.value||props.paused||!props.active)return
  try {await element.value.play()} catch {if(status.value!=='error')status.value='blocked'}
}
function ready(){
  if(!element.value)return
  duration.value=Number.isFinite(element.value.duration)?element.value.duration:0
  if(status.value==='loading'){status.value='ready';void play()}
}
function toggle(){
  if(!element.value||!props.active||props.paused)return
  if(element.value.paused){if(element.value.ended)element.value.currentTime=0;void play()}
  else element.value.pause()
}
function seek(event){if(element.value&&duration.value>0)element.value.currentTime=Number(event.target.value)}
function update(){position.value=element.value?.currentTime||0}
function ended(){playing.value=false;status.value='ended';if(index.value+1<props.items.length)move(1)}
function move(offset){index.value=Math.max(0,Math.min(props.items.length-1,index.value+offset))}
watch(()=>source.value,reset)
watch(()=>props.paused,paused=>{if(paused)element.value?.pause();else if(props.active&&status.value!=='ended')void play()})
watch(()=>props.active,active=>{if(!active)element.value?.pause();else if(status.value!=='ended')void play()})
async function retry(){reset();await nextTick();element.value?.load()}
</script>
<template>
  <div v-if="current" class="quiz-player-media">
    <div class="media-view" :class="{'audio-view':!isVideo&&!isImage}">
      <img v-if="isImage" :key="source" :src="source" alt="Иллюстрация к вопросу">
      <template v-else>
        <video v-if="isVideo" :key="source" ref="element" :src="source" :muted="muted" playsinline preload="auto" @loadedmetadata="ready" @canplay="ready" @waiting="status='loading'" @playing="status='ready';playing=true" @pause="playing=false" @timeupdate="update" @ended="ended" @error="status='error';playing=false"/>
        <audio v-else :key="source" ref="element" :src="source" :muted="muted" preload="auto" @loadedmetadata="ready" @canplay="ready" @waiting="status='loading'" @playing="status='ready';playing=true" @pause="playing=false" @timeupdate="update" @ended="ended" @error="status='error';playing=false"/>
        <Icon v-if="!isVideo" name="music" size="52"/>
        <div v-if="status==='loading'||status==='error'||status==='blocked'" class="media-overlay">
          <span>{{label}}</span>
          <button v-if="status==='blocked'" type="button" @click="play">Воспроизвести</button>
          <button v-if="status==='error'" type="button" @click="retry">Повторить</button>
        </div>
      </template>
    </div>
    <div v-if="!isImage" class="media-controls">
      <button type="button" :disabled="paused||!active||status==='error'" :aria-label="playing?'Пауза':'Воспроизвести'" @click="toggle"><Icon :name="playing?'pause':'play'" size="20"/></button>
      <span>{{clock(position)}}</span><input type="range" min="0" :max="duration||1" step=".1" :value="position" :disabled="!duration||!active" aria-label="Позиция воспроизведения" @input="seek"><span>{{clock(duration)}}</span>
      <button type="button" :aria-label="muted?'Включить звук':'Выключить звук'" @click="muted=!muted"><Icon :name="muted?'muted':'volume'" size="20"/></button>
    </div>
    <div v-if="items.length>1" class="media-pages"><button type="button" :disabled="index===0" @click="move(-1)">Назад</button><span>{{index+1}} / {{items.length}}</span><button type="button" :disabled="index+1>=items.length" @click="move(1)">Далее</button></div>
  </div>
</template>
<style scoped>
.quiz-player-media{width:100%;min-width:0;background:#10141c;border:1px solid #39465f;border-radius:14px;overflow:hidden}
.media-view{position:relative;display:grid;place-items:center;width:100%;height:220px;background:#090c12;overflow:hidden}
.media-view video,.media-view img{width:100%;height:100%;object-fit:contain;min-height:0;min-width:0}
.audio-view{height:94px;color:#ffda8b}.media-view audio{display:none}
.media-overlay{position:absolute;inset:0;display:flex;flex-direction:column;justify-content:center;align-items:center;gap:10px;background:#10141cbb;color:white;font-size:16px}
.media-controls,.media-pages{display:flex;align-items:center;gap:9px;padding:7px 12px;color:#c3cee2;font-size:13px;font-variant-numeric:tabular-nums}
.media-controls input{flex:1;min-width:0;accent-color:#c5f477}
button{border:1px solid #39465f;background:#242a38;color:#f5f6ff;border-radius:8px;min-height:36px;padding:6px 12px;display:inline-flex;align-items:center;justify-content:center}
button:disabled{opacity:.45}.media-pages{justify-content:center}
</style>
