<script setup>
import { ref, computed, watch } from 'vue'
import { gameBoard, gameSettings, gamePersonalResult } from '../games/registry.js'
import Players from '../components/Players.vue'
import GameCatalog from '../components/GameCatalog.vue'
import RoomInfo from '../components/RoomInfo.vue'
import Countdown from '../components/Countdown.vue'
import Podium from '../components/Podium.vue'
import Avatar from '../components/Avatar.vue'
import Icon from '../components/Icon.vue'
import UiButton from '../components/UiButton.vue'
import Modal from '../components/Modal.vue'
import UiStatus from '../components/UiStatus.vue'
import { rank, invitationCode } from '../state.js'
import { availableGames, gameTitle, gameUi } from '../games.js'
const props=defineProps({state:Object,me:Object,administrator:Boolean,pending:Boolean,online:Boolean,loadHistory:Function,settingsRequest:Number,importPackage:Function,gameRequest:Function})
const emit=defineEmits(['command','close-room'])
const name=ref(''),code=ref(invitationCode(location.search)),avatar=ref(0),modal=ref(''),kickTarget=ref(null),volume=ref(35)
try {name.value=localStorage.getItem('party-player-name')||'';avatar.value=Number(localStorage.getItem('party-avatar'))||0}catch{}
const avatarOptions=Array.from({length:8},(_,index)=>index)
const occupiedAvatars=computed(()=>new Set(props.state.players.map(player=>player.avatar)))
const availableAvatars=computed(()=>avatarOptions.filter(value=>!occupiedAvatars.value.has(value)))
watch([availableAvatars,()=>props.me],([available,me])=>{
  if(me)return
  if(!available.includes(avatar.value))avatar.value=available[0]??null
},{immediate:true})
const ready=computed(()=>!props.pending&&props.online)
const participants=computed(()=>props.state.players.filter(p=>p.participating))
const place=computed(()=>rank(participants.value).find(p=>p.id===props.me?.id)?.rank)
const games=computed(()=>availableGames(props.state))
const selectedGame=computed(()=>games.value.find(game=>game.id===props.state.mode)||null)
const selectedSettings=computed(()=>gameSettings(selectedGame.value?.id))
const configurableGames=computed(()=>games.value.filter(game=>gameSettings(game.id)).map(game=>game.id))
const settingsTarget=ref(null)
function openGameSettings(mode){
  if(!props.me?.host||!ready.value||props.state.phase!=='LOBBY'||!configurableGames.value.includes(mode))return
  if(props.state.mode===mode){modal.value='settings';return}
  settingsTarget.value=mode
  send('selectGame',{mode})
}
watch([()=>props.state.mode,()=>props.pending],([mode,pending])=>{
  if(!settingsTarget.value)return
  if(props.state.phase!=='LOBBY'||!props.me?.host){settingsTarget.value=null;return}
  if(mode===settingsTarget.value){settingsTarget.value=null;modal.value='settings'}
  else if(!pending)settingsTarget.value=null
})
const partyActive=computed(()=>!!props.state.party)
const selectedUi=computed(()=>gameUi(props.state.mode))
const launchVariant=computed(()=>selectedUi.value.launchVariant?.(props.state)||null)
const chosenVariant=ref(null)
const canStart=computed(()=>Boolean(props.me?.host&&ready.value&&props.state.phase==='LOBBY'&&selectedGame.value&&connected.value>=selectedGame.value.minimum&&connected.value<=(selectedGame.value.maximum||8)))
function requestStart(){
  if(!canStart.value)return
  if(!launchVariant.value){send('start');return}
  chosenVariant.value=null
  modal.value='launch'
}
function startWithVariant(){
  if(!canStart.value||!selectedSettings.value||!launchVariant.value?.options.some(option=>option.value===chosenVariant.value))return
  send('start',{mode:selectedGame.value.id,settingsAction:selectedSettings.value.action,settings:launchVariant.value.payload(chosenVariant.value)})
}
const canManageRound=computed(()=>selectedUi.value.pause(props.state))
const canSkipRound=computed(()=>selectedUi.value.skip(props.state))
const connected=computed(()=>props.state.players.filter(p=>p.connected).length)
const gameOpen=computed(()=>props.state.phase==='LOBBY'&&!props.state.locked)
function send(action,fields={}) {
  if(action==='join'){try{localStorage.setItem('party-player-name',name.value);localStorage.setItem('party-avatar',String(avatar.value))}catch{}}
  emit('command',action,fields)
}
const history=ref([]),historyLoading=ref(false),historyFailed=ref(false)
async function open(which){
  if(which==='room-settings')volume.value=props.state.musicVolume
  modal.value=which
  if(which!=='history')return
  history.value=[]
  historyLoading.value=true
  historyFailed.value=false
  try {
    const result=await props.loadHistory()
    if(Array.isArray(result?.history))history.value=result.history
    else historyFailed.value=true
  } finally {historyLoading.value=false}
}
function kick(id){kickTarget.value=props.state.players.find(p=>p.id===id);if(kickTarget.value)modal.value='kick'}
function confirm(action,fields={}){modal.value='';send(action,fields)}
watch(()=>props.me?.answered,(value,old)=>{if(value&&!old&&typeof navigator.vibrate==='function')navigator.vibrate(45)})
watch(()=>props.state.phase,()=>{settingsTarget.value=null;if(['kick','settings','history','reset','room-settings','launch'].includes(modal.value))modal.value=''})
watch(()=>props.settingsRequest,()=>{if(props.me?.host)open('room-settings')})
</script>
<template>
  <form v-if="!me&&!administrator" class="panel join-panel" @submit.prevent="avatar!==null&&ready&&gameOpen&&send('join',{name:name.trim(),code,avatar})">
    <div class="join-emblem"><Icon name="users" size="29"/></div>
    <div><span class="eyebrow accent-text">Party Game</span><h1>Войти в комнату</h1></div>
    <label class="field">Ваше имя<input v-model="name" maxlength="24" autocomplete="nickname" placeholder="Например, Алексей" required></label>
    <div class="avatar-picker"><span class="field-caption">Аватар</span><div class="avatar-grid"><button v-for="value in avatarOptions" :key="value" type="button" class="avatar-choice" :class="{selected:avatar===value}" :aria-label="'Аватар '+(value+1)+(occupiedAvatars.has(value)?' — занят':'')" :aria-pressed="avatar===value" :disabled="occupiedAvatars.has(value)" @click="avatar=value"><Avatar :value="value"/></button></div></div>
    <label class="field">Код комнаты<input v-model="code" maxlength="4" inputmode="numeric" pattern="[0-9]{4}" placeholder="0000" required class="code-input"></label>
    <p v-if="!gameOpen" class="form-warning">Подключение временно закрыто</p>
    <UiButton variant="primary" icon="arrow" type="submit" :disabled="!ready||!gameOpen||avatar===null||!name.trim()||!/^[0-9]{4}$/.test(code)">{{pending ? "Подключение…" : "Подключиться"}}</UiButton>
  </form>
  <UiStatus v-else-if="!me" panel variant="error" icon="info" title="Комната недоступна" message="Откройте комнату заново в приложении."/>
  <template v-else>
    <section v-if="state.phase==='LOBBY'" class="lobby-screen">
      <div class="lobby-scroll">
        <div class="page-title"><h1>Лобби</h1><span class="tag"><Icon name="users" size="16"/>{{state.players.length}} / 8</span></div>
        <div v-if="me.host" class="panel lobby-room"><RoomInfo :state="state" administrator/></div>
        <section class="panel roster-panel"><div class="panel-heading"><h2>Игроки</h2><span class="muted">{{connected}} в сети</span></div><Players :players="state.players" :phase="state.phase" :self="me.id" :manage="me.host" @kick="kick"/></section>
        <GameCatalog v-if="me.host&&games.length" :games="games" :selected="selectedGame?.id" :disabled="!ready" :configurable="configurableGames" @select="send('selectGame',{mode:$event})" @settings="openGameSettings"/>
        <UiStatus v-if="me.host&&!games.length" icon="star" title="Пока нет доступных игр" message="Комната готова для подключения участников."/>
        <UiStatus v-else-if="me.host&&!selectedGame" icon="star" message="Выберите карточку игры."/>
        <UiStatus v-if="!me.host" :icon="selectedGame?'timer':'star'" :message="selectedGame?'Ожидаем начала игры':'Пока нет доступных игр'"/>
      </div>
      <div v-if="me.host&&selectedGame" class="action-footer lobby-footer">
        <div v-if="selectedGame.id==='own-quiz'" class="flex gap-2"><UiButton variant="icon" icon="settings" label="Настройки и пакеты «Своя игра»" :disabled="!ready" @click="openGameSettings(selectedGame.id)"/><UiButton variant="primary" icon="play" :disabled="!ready||connected<selectedGame.minimum||connected>(selectedGame.maximum||8)" @click="requestStart">Начать игру</UiButton></div><template v-else><UiButton variant="primary" icon="play" :disabled="!ready||connected<selectedGame.minimum||connected>(selectedGame.maximum||8)" @click="requestStart">Начать игру</UiButton></template>
        <small v-if="connected<selectedGame.minimum||connected>(selectedGame.maximum||8)">Игроков: {{selectedGame.maximum===selectedGame.minimum?selectedGame.minimum:selectedGame.minimum+'–'+(selectedGame.maximum||8)}}</small>
      </div>
      <div v-else-if="!me.host" class="action-footer lobby-footer"><UiButton icon="logout" :disabled="!ready" @click="send('leave')">Выйти из комнаты</UiButton></div>
    </section>
    <template v-else-if="state.phase==='RESULTS'">
      <component :is="gameBoard(state.mode)" v-if="selectedUi.resultsBoard" :state="state" :me="me" interactive disabled/>
      <Podium v-if="!selectedUi.ownsResults" :players="state.players" unit="очков"/>
      <section v-if="!selectedUi.ownsResults" class="panel roster-panel"><h2>Итоговый счёт</h2><Players :players="participants" :phase="partyActive?'PARTY_SCORE':state.phase" :self="me.id"/></section>
      <div v-if="me.host" class="action-footer host-action-bar"><UiButton variant="primary" icon="play" :disabled="!ready" @click="send('reset')">Новая игра</UiButton></div>
    </template>
    <template v-else>
      <component :is="gameBoard(state.mode)" v-if="state.phase!=='COUNTDOWN'" :state="state" :me="me" interactive :disabled="!ready" @command="send"/>
      <Countdown v-else-if="state.phase==='COUNTDOWN'" :state="state"/>
      <component :is="gamePersonalResult(state.mode)" v-if="state.phase==='REVEAL'&&me.participating&&gamePersonalResult(state.mode)" :player="me" :place="place"/>
      <template v-if="me.host">
        <div v-if="!selectedUi.compactHostControls||state.phase==='REVEAL'" class="game-controls host-action-bar">
          <UiButton v-if="canManageRound" :icon="state.paused?'play':'pause'" :disabled="!ready" @click="send(state.paused?'resume':'pause')">{{state.paused?'Продолжить':'Пауза'}}</UiButton>
          <UiButton v-if="state.phase==='QUESTION'&&canSkipRound" icon="skip" :disabled="!ready" @click="send('skip')">Пропустить</UiButton>
          <UiButton v-else-if="state.phase==='REVEAL'" variant="primary" icon="arrow" :disabled="!ready||state.paused" @click="send('next')">{{state.round===state.total?'Итоги':'Далее'}}</UiButton>
          <UiButton variant="icon" class="end-game-button" icon="stop" label="Завершить игру" @click="open('reset')"/>
        </div>
      </template>
      <section v-if="state.phase==='REVEAL'&&!selectedUi.ownsResults" class="panel roster-panel"><h2>Рейтинг</h2><Players :players="participants" :phase="partyActive?'PARTY_SCORE':state.phase" :self="me.id"/></section>
    </template>
  </template>
  <Modal v-if="modal==='launch'&&me?.host&&selectedGame&&launchVariant&&state.phase==='LOBBY'" :title="'Режим игры «'+selectedGame.title+'»'" @close="modal=''">
    <div class="launch-variant">
      <div class="launch-variant-options" role="group" aria-label="Выберите режим">
        <button v-for="option in launchVariant.options" :key="option.value" type="button" class="launch-variant-card" :class="{'is-active':chosenVariant===option.value}" :aria-pressed="chosenVariant===option.value" :disabled="!ready" @click="chosenVariant=option.value">
          <span class="launch-variant-name">{{option.label}}<Icon v-if="chosenVariant===option.value" name="check" size="20"/></span>
          <span class="launch-variant-description">{{option.description}}</span>
        </button>
      </div>
      <UiButton variant="primary" icon="play" :disabled="!canStart||!chosenVariant" @click="startWithVariant">Начать игру</UiButton>
    </div>
  </Modal>
  <Modal v-if="modal==='settings' && selectedSettings && me?.host && state.phase==='LOBBY'" :title="selectedSettings.title" contained :tall="selectedGame?.id==='own-quiz'" @close="modal=''"><component :is="selectedSettings.component" :state="state" :disabled="!ready" :import-package="importPackage" :game-request="gameRequest" @save="send(selectedSettings.action,$event);modal=''"/></Modal>
  <Modal v-if="modal==='room-settings' && me?.host" title="Настройки комнаты" @close="modal=''">
    <div class="room-settings">
      <section v-if="state.phase==='LOBBY'" class="settings-section">
        <h3>Подключение</h3>
        <label class="switch-row"><span>Разрешить вход игроков</span><input type="checkbox" class="switch" :checked="!state.locked" :disabled="!ready" @change="send('lock',{locked:!$event.target.checked})"></label>
        <small>{{state.locked?'Новые игроки не могут войти.':'Новые игроки могут подключаться.'}}</small>
      </section>
      <section class="settings-section">
        <h3>Звук телевизора</h3>
        <label class="switch-row"><span>Музыка</span><input type="checkbox" class="switch" :checked="state.musicEnabled" :disabled="!ready" @change="send('music',{enabled:$event.target.checked,volume:state.musicVolume})"></label>
        <label class="field">Громкость · {{volume}}%<input v-model.number="volume" type="range" min="0" max="100" step="5" :disabled="!ready" @change="send('music',{enabled:state.musicEnabled,volume})"></label>
      </section>
      <section v-if="state.phase==='LOBBY'" class="settings-section">
        <h3>История</h3>
        <UiButton icon="history" :disabled="!ready" @click="open('history')">История игр</UiButton>
      </section>
      <section v-if="state.phase==='QUESTION'&&selectedUi.compactHostControls" class="settings-section">
        <h3>Управление игрой</h3>
        <UiButton v-if="canManageRound" :icon="state.paused?'play':'pause'" :disabled="!ready" @click="confirm(state.paused?'resume':'pause')">{{state.paused?'Продолжить':'Пауза'}}</UiButton>
        <UiButton v-if="canSkipRound" icon="skip" :disabled="!ready||state.paused" @click="confirm('skip')">Пропустить ход</UiButton>
        <UiButton variant="danger" icon="stop" @click="open('reset')">Завершить игру</UiButton>
      </section>
      <section v-if="administrator" class="settings-section">
        <UiButton variant="danger" icon="logout" @click="emit('close-room')">Закрыть комнату</UiButton>
      </section>
    </div>
  </Modal>
  <Modal v-if="modal==='history'" title="История игр" @close="open('room-settings')">
    <UiStatus v-if="historyLoading" variant="loading" message="Загрузка истории…"/>
    <UiStatus v-else-if="historyFailed" variant="error" message="Не удалось загрузить историю"><UiButton @click="open('history')">Повторить</UiButton></UiStatus>
    <UiStatus v-else-if="!history.length" icon="history" message="Завершённых игр пока нет"/>
    <article v-for="game in [...history].reverse()" :key="game.gameId" class="history-entry">
      <h3>{{new Date(game.date).toLocaleString('ru-RU')}}</h3><small>{{gameTitle(game.mode)}} · {{game.rounds}} раундов</small>
      <div v-for="p in rank(game.players.filter(p=>p.participating))" :key="p.id" class="history-row"><span>{{p.rank}}. {{p.name}}</span><strong>{{p.score}}</strong></div>
    </article>
  </Modal>
  <Modal v-if="modal==='kick'" title="Исключить игрока?" @close="modal=''"><p class="muted mb-4">{{kickTarget?.name}} покинет комнату.</p><div class="grid grid-cols-2 gap-3"><UiButton @click="modal=''">Отмена</UiButton><UiButton variant="danger" :disabled="!ready" @click="confirm('kick',{playerId:kickTarget.id})">Исключить</UiButton></div></Modal>
  <Modal v-if="modal==='reset'" title="Завершить игру?" @close="modal=''"><p class="muted mb-4">Текущий результат не будет сохранён.</p><div class="grid grid-cols-2 gap-3"><UiButton @click="modal=''">Отмена</UiButton><UiButton variant="danger" :disabled="!ready" @click="confirm('reset')">Завершить</UiButton></div></Modal>
</template>

