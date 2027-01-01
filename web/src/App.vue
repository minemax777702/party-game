<script setup>
import { computed, nextTick, onMounted, onUnmounted, provide, ref, watch } from 'vue'
import { useGame, gameClockKey, connectionKey, privateGameKey } from './useGame.js'
import Television from './views/Television.vue'
import { gameSound } from './games/registry.js'
import Controller from './views/Controller.vue'
import UiButton from './components/UiButton.vue'
import Icon from './components/Icon.vue'
import UiStatus from './components/UiStatus.vue'

const role=location.pathname==='/host'?'host':location.pathname==='/play'?'player':'tv'
const {state,me,online,remaining,error,pending,command,personal,importGamePackage}=useGame(role)
provide(gameClockKey,remaining)
provide(connectionKey,online)
provide(privateGameKey,personal)
const scale=ref(1),fullscreenActive=ref(false),settingsRequest=ref(0),screenBody=ref(null)
const lobbyBody=computed(()=>role!=='tv'&&state.value?.phase==='LOBBY'&&Boolean(me.value))
watch([()=>state.value?.roomId,()=>state.value?.phase,lobbyBody],async()=>{
  if(role==='tv')return
  await nextTick()
  if(screenBody.value)screenBody.value.scrollTop=0
})
const stageStyle=computed(()=>role==='tv'?{transform:'translate(-50%, -50%) scale('+scale.value+')'}:undefined)
let errorTimer
function resize(){scale.value=Math.min(window.innerWidth/1280,window.innerHeight/720)}
function syncFullscreen(){fullscreenActive.value=!!(document.fullscreenElement||document.webkitFullscreenElement);resize()}
function navigateRemote(event){
  if (!['ArrowLeft','ArrowRight','ArrowUp','ArrowDown'].includes(event.key)) return
  const buttons = Array.from(document.querySelectorAll('.television button:not(:disabled)')).filter(button => button.getClientRects().length)
  if (!buttons.length) return
  const current = document.activeElement
  if (!buttons.includes(current)) { event.preventDefault(); buttons[0].focus(); return }
  const origin = current.getBoundingClientRect()
  const horizontal = event.key === 'ArrowLeft' || event.key === 'ArrowRight'
  const direction = event.key === 'ArrowLeft' || event.key === 'ArrowUp' ? -1 : 1
  const candidates = buttons.filter(button => button !== current).map(button => {
    const rect = button.getBoundingClientRect()
    const dx = rect.left + rect.width / 2 - origin.left - origin.width / 2
    const dy = rect.top + rect.height / 2 - origin.top - origin.height / 2
    const forward = (horizontal ? dx : dy) * direction
    return { button, forward, distance: Math.abs(horizontal ? dy : dx) * 2 + forward }
  }).filter(item => item.forward > 0).sort((a,b) => a.distance - b.distance)
  event.preventDefault()
  if (candidates.length) candidates[0].button.focus()
}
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
    document.addEventListener('keydown',navigateRemote)
    window.addEventListener('resize',resize)
    document.addEventListener('fullscreenchange',syncFullscreen)
    document.addEventListener('webkitfullscreenchange',syncFullscreen)
  }
})
onUnmounted(()=>{clearTimeout(errorTimer);document.removeEventListener('keydown',navigateRemote);window.removeEventListener('resize',resize);document.removeEventListener('fullscreenchange',syncFullscreen);document.removeEventListener('webkitfullscreenchange',syncFullscreen)})
</script>
<template>
  <div class="app-viewport" :class="{'tv-viewport':role==='tv'}">
    <main class="shell" :class="{'television':role==='tv','host-shell':role==='host'}" :style="stageStyle">
      <header class="app-header">
        <div class="brand"><span class="brand-mark"><svg viewBox="0 0 32 32" width="32" height="32" aria-hidden="true"><path d="M10 7h8a6 6 0 0 1 0 12h-4v6h-4V7Zm4 4v4h4a2 2 0 0 0 0-4Z" fill="currentColor"/><circle cx="23" cy="24" r="2" fill="currentColor"/></svg></span><strong>Party<span>Game</span></strong></div>
        <div class="header-actions">
          <component v-if="role==='tv'&&state" :is="gameSound(state.mode)" :state="state" :online="online"/>
          <UiButton v-if="role==='tv'" variant="icon" :icon="fullscreenActive?'exitFullscreen':'fullscreen'" label="Полноэкранный режим" @click="fullscreen"/>
          <UiButton v-if="role==='host' && me?.host" variant="icon" icon="settings" label="Настройки комнаты" @click="settingsRequest++"/>
          <span class="connection" role="status" :class="{connected:online,pending:online&&pending}" :title="online?(pending?'Выполняется запрос':'Подключено'):(state?'Восстанавливаем соединение':'Подключение к комнате')"><i></i><span>{{online?(pending?'Запрос…':'В сети'):(state?'Нет связи':'Соединение…')}}</span></span>
        </div>
      </header>
      <div ref="screenBody" class="screen-body" :class="{'lobby-body':lobbyBody}">
        <div v-if="state && !online" class="connection-warning" role="status"><Icon name="info"/><span>Связь потеряна. Восстанавливаем соединение…</span></div>
        <UiStatus v-if="!state" panel variant="loading" icon="screen" title="Подключение" message="Подключитесь к локальной сети."/>
        <Television v-else-if="role==='tv'" :state="state"/>
        <Controller v-else :state="state" :me="me" :administrator="role==='host'" :pending="pending" :online="online" :load-history="() => command('history')" :import-package="importGamePackage" :game-request="command" :settings-request="settingsRequest" @close-room="closeRoom" @command="command"/>
      </div>
      <div v-if="error" class="toast" role="alert"><Icon name="info"/><span>{{error}}</span><UiButton variant="icon" icon="close" label="Закрыть сообщение" @click="error=''"/></div>
    </main>
  </div>
</template>
