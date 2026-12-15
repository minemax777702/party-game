<script setup>
import { computed, onMounted, onUnmounted, provide, ref, watch } from 'vue'
import { useGame, gameClockKey, connectionKey, privateGameKey, reactionSignalKey } from './useGame.js'
import Television from './views/Television.vue'
import Controller from './views/Controller.vue'
import MusicControl from './components/MusicControl.vue'
import UiButton from './components/UiButton.vue'
import Icon from './components/Icon.vue'

const role=location.pathname==='/host'?'host':location.pathname==='/play'?'player':'tv'
const {state,me,online,remaining,error,pending,command,personal,reactionSignal}=useGame(role)
provide(gameClockKey,remaining)
provide(connectionKey,online)
provide(privateGameKey,personal)
provide(reactionSignalKey,reactionSignal)
const scale=ref(1),fullscreenActive=ref(false)
const stageStyle=computed(()=>role==='tv'?{transform:'translate(-50%, -50%) scale('+scale.value+')'}:undefined)
let errorTimer
function resize(){scale.value=Math.min(window.innerWidth/1280,window.innerHeight/720)}
function syncFullscreen(){fullscreenActive.value=!!(document.fullscreenElement||document.webkitFullscreenElement);resize()}
function closeRoom(){location.href='partygame://close-room'}
function fullscreen(){
  const root=document.documentElement
  if(fullscreenActive.value){
    if(document.exitFullscreen)document.exitFullscreen().catch(()=>{})
    else document.webkitExitFullscreen?.()
  }else if(root.requestFullscreen)root.requestFullscreen().catch(()=>{})
  else root.webkitRequestFullscreen?.()
}
watch(error,value=>{clearTimeout(errorTimer);if(value)errorTimer=setTimeout(()=>{error.value=''},5000)})
onMounted(()=>{
  document.body.classList.toggle('tv-mode',role==='tv')
  document.body.classList.toggle('native-host',role==='host')
  if(role==='tv'){
    resize()
    window.addEventListener('resize',resize)
    document.addEventListener('fullscreenchange',syncFullscreen)
    document.addEventListener('webkitfullscreenchange',syncFullscreen)
  }
})
onUnmounted(()=>{clearTimeout(errorTimer);window.removeEventListener('resize',resize);document.removeEventListener('fullscreenchange',syncFullscreen);document.removeEventListener('webkitfullscreenchange',syncFullscreen)})
</script>
<template>
  <div class="app-viewport" :class="{'tv-viewport':role==='tv'}">
    <main class="shell" :class="{'television':role==='tv','host-shell':role==='host'}" :style="stageStyle">
      <header class="app-header">
        <div class="brand"><span class="brand-mark"><svg viewBox="0 0 32 32" width="32" height="32" aria-hidden="true"><path d="M10 7h8a6 6 0 0 1 0 12h-4v6h-4V7Zm4 4v4h4a2 2 0 0 0 0-4Z" fill="currentColor"/><circle cx="23" cy="24" r="2" fill="currentColor"/></svg></span><strong>Party<span>Game</span></strong></div>
        <div class="header-actions">
          <MusicControl v-if="role==='tv'" :phase="state?.phase" :paused="state?.paused" :remote-enabled="state?.musicEnabled" :remote-volume="state?.musicVolume" :game-state="state"/>
          <UiButton v-if="role==='tv'" variant="icon" :icon="fullscreenActive?'exitFullscreen':'fullscreen'" label="Полноэкранный режим" @click="fullscreen"/>
          <UiButton v-if="role==='host'" variant="icon" icon="logout" label="Закрыть комнату" @click="closeRoom"/>
          <span class="connection" :class="{connected:online}" :title="online?'Подключено':'Восстанавливаем соединение'"><i></i><span>{{online?'В сети':'Нет связи'}}</span></span>
        </div>
      </header>
      <div class="screen-body">
        <section v-if="!state" class="panel empty-screen"><Icon name="screen" size="38"/><h1>Подключение</h1><p class="muted">Подключитесь к локальной сети.</p></section>
        <Television v-else-if="role==='tv'" :state="state"/>
        <Controller v-else :state="state" :me="me" :administrator="role==='host'" :pending="pending" :online="online" @command="command"/>
      </div>
      <div v-if="error" class="toast" role="alert"><Icon name="info"/><span>{{error}}</span><UiButton variant="icon" icon="close" label="Закрыть сообщение" @click="error=''"/></div>
    </main>
  </div>
</template>
