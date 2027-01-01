<script setup>
import { onBeforeUnmount, watch } from 'vue'
import Icon from './Icon.vue'
const props=defineProps({
  games:{type:Array,default:()=>[]},
  selected:String,
  disabled:Boolean,
  configurable:{type:Array,default:()=>[]}
})
const emit=defineEmits(['select','settings'])
const holdDuration=550
let gesture=null
let timer=null
let suppressClick=false
function canConfigure(game){
  return !props.disabled&&props.configurable.includes(game.id)
}
function clearTimer(){
  if(timer!==null)clearTimeout(timer)
  timer=null
}
function cancelGesture(){
  clearTimer()
  if(gesture)suppressClick=true
  gesture=null
}
function startGesture(event,game){
  if(!event.isPrimary||event.button!==0)return
  clearTimer()
  gesture=null
  suppressClick=false
  if(!canConfigure(game))return
  gesture={pointerId:event.pointerId,x:event.clientX,y:event.clientY}
  timer=setTimeout(()=>{
    timer=null
    if(!gesture||!canConfigure(game))return
    suppressClick=true
    emit('settings',game.id)
  },holdDuration)
}
function moveGesture(event){
  if(gesture?.pointerId!==event.pointerId)return
  if(Math.hypot(event.clientX-gesture.x,event.clientY-gesture.y)>12)cancelGesture()
}
function endGesture(event){
  if(gesture?.pointerId!==event.pointerId)return
  clearTimer()
  gesture=null
}
function select(event,game){
  if(event.detail!==0&&suppressClick){suppressClick=false;return}
  if(!props.disabled&&props.selected!==game.id)emit('select',game.id)
}
function contextSettings(event,game){
  if(!canConfigure(game)||gesture||suppressClick)return
  if(event.button===2||event.detail===0)emit('settings',game.id)
}
function keyboardSettings(event,game){
  if(!canConfigure(game))return
  if(event.key==='ContextMenu'||(event.shiftKey&&event.key==='F10')){
    event.preventDefault()
    emit('settings',game.id)
  }
}
watch(()=>props.disabled,disabled=>{if(disabled)cancelGesture()})
onBeforeUnmount(cancelGesture)
function playerCount(game){
  return game.minimum===game.maximum?String(game.minimum):game.minimum+'–'+game.maximum
}
</script>
<template>
  <section class="game-library" aria-labelledby="game-library-heading">
    <div class="game-library-heading">
      <h2 id="game-library-heading">Игры</h2>
      <span>Выбери игру. Удерживай карточку, чтобы открыть настройки.</span>
    </div>
    <div class="game-library-grid" :class="{'single-game':games.length===1}">
      <button v-for="game in games" :key="game.id" type="button" class="game-tile"
        :class="{'is-selected':selected===game.id}" :aria-label="game.title" :aria-pressed="selected===game.id"
        :disabled="disabled" :aria-haspopup="configurable.includes(game.id)?'dialog':undefined"
        @pointerdown="startGesture($event,game)" @pointermove="moveGesture" @pointerup="endGesture"
        @pointercancel="cancelGesture" @pointerleave="cancelGesture"
        @contextmenu.prevent="contextSettings($event,game)" @keydown="keyboardSettings($event,game)" @click="select($event,game)">
        <span class="game-tile-art" :style="{'--tile-background':game.cover?.background||'#303b4b','--tile-accent':game.cover?.accent||'#c5f477'}" aria-hidden="true">
          <span class="game-tile-orbit orbit-one"></span><span class="game-tile-orbit orbit-two"></span>
          <span class="game-tile-emblem"><span v-if="game.cover?.symbol">{{game.cover.symbol}}</span><Icon v-else :name="game.icon||'star'" size="38"/></span>
          <span class="game-tile-spark spark-one">✦</span><span class="game-tile-spark spark-two">✦</span>
        </span>
        <span class="game-tile-content">
          <strong>{{game.title}}</strong>
          <span class="game-tile-description">{{game.description}}</span>
          <span class="game-tile-meta"><Icon name="users" size="16"/>{{playerCount(game)}} игроков</span>
        </span>
        <span class="game-tile-selection" aria-hidden="true"><Icon v-if="selected===game.id" name="check" size="17"/></span>
      </button>
    </div>
  </section>
</template>
<style scoped>
.game-library{display:grid;gap:12px;min-width:0}
.game-library-heading{display:flex;flex-direction:column;gap:3px;padding:0 2px}
.game-library-heading h2{font-size:21px}
.game-library-heading>span{font-size:13px;color:var(--muted)}
.game-library-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:10px;min-width:0}
.game-tile{position:relative;display:flex;flex-direction:column;min-width:0;padding:0;text-align:left;background:var(--panel);border:1px solid var(--stroke);border-radius:18px;overflow:hidden;touch-action:pan-y;user-select:none;-webkit-touch-callout:none;transition:border-color .15s,background-color .15s}
.game-tile.is-selected{border-color:var(--accent);box-shadow:0 0 0 1px var(--accent)}
.game-tile:disabled{opacity:.65}
.game-tile-art{position:relative;isolation:isolate;display:grid;place-items:center;min-height:110px;width:100%;overflow:hidden;color:var(--tile-accent);background:radial-gradient(ellipse at 50% 30%,var(--tile-background),#1c2030)}
.game-tile-orbit{position:absolute;border:1px solid currentColor;border-radius:50%;opacity:.14;width:128px;height:128px;pointer-events:none}
.orbit-two{width:168px;height:168px;opacity:.09}
.game-tile-emblem{display:grid;place-items:center;width:66px;height:76px;border:1px solid currentColor;border-radius:17px;background:var(--tile-background);transform:rotate(-9deg);box-shadow:7px 7px 0 #16192980;z-index:1}
.game-tile-emblem>span{font-size:56px;line-height:1;font-weight:850}
.game-tile-spark{position:absolute;font-size:15px;opacity:.8}
.spark-one{top:17%;left:18%}.spark-two{bottom:15%;right:16%;font-size:11px}
.game-tile-content{display:flex;flex-direction:column;align-items:flex-start;gap:6px;padding:12px;min-width:0;flex:1}
.game-tile-content>strong{font-size:18px;line-height:1.15;letter-spacing:-.025em;overflow-wrap:anywhere}
.game-tile-description{font-size:12px;color:var(--muted);line-height:1.4;overflow-wrap:anywhere;flex:1}
.game-tile-meta{display:flex;align-items:center;gap:6px;color:#d4d8e3;font-size:12px;font-weight:650;margin-top:3px}
.game-tile-selection{position:absolute;top:9px;right:9px;width:26px;height:26px;display:grid;place-items:center;border:1px solid #9fa5b7;border-radius:50%;background:#151823d9;color:#16200e;z-index:2}
.game-tile.is-selected .game-tile-selection{background:var(--accent);border-color:var(--accent)}
.single-game{grid-template-columns:minmax(0,1fr)}
.single-game .game-tile{display:grid;grid-template-columns:minmax(105px,34%) minmax(0,1fr);min-height:134px}
.single-game .game-tile-art{height:100%;min-height:134px}
.single-game .game-tile-content{padding:16px 35px 14px 14px;justify-content:center}
.single-game .game-tile-content>strong{font-size:23px}
.single-game .game-tile-description{flex:0;font-size:13px}
@media(max-width:350px){.single-game .game-tile-content{padding:12px 30px 12px 10px}.game-tile-art{min-height:95px}.game-tile-content{padding:10px}.game-tile-content>strong{font-size:16px}.game-tile-description{font-size:12px}}
@media(min-width:480px){.game-library-grid:not(.single-game){grid-template-columns:repeat(3,minmax(0,1fr))}}
</style>
