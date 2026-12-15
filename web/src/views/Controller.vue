<script setup>
import { ref, computed, watch } from 'vue'
import Players from '../components/Players.vue'
import Question from '../components/Question.vue'
import RoomInfo from '../components/RoomInfo.vue'
import GameSettings from '../components/GameSettings.vue'
import Countdown from '../components/Countdown.vue'
import Podium from '../components/Podium.vue'
import AuctionAccounts from '../components/AuctionAccounts.vue'
import Avatar from '../components/Avatar.vue'
import Icon from '../components/Icon.vue'
import UiButton from '../components/UiButton.vue'
import Modal from '../components/Modal.vue'
import { rank, invitationCode } from '../state.js'
import { games, gameInfo } from '../games.js'
import PartyBoard from '../components/PartyBoard.vue'
import FleetBoard from '../components/FleetBoard.vue'
const props=defineProps({state:Object,me:Object,administrator:Boolean,pending:Boolean,online:Boolean})
const emit=defineEmits(['command'])
const name=ref(''),code=ref(invitationCode(location.search)),avatar=ref(0),modal=ref(''),kickTarget=ref(null),volume=ref(35),wordSeconds=ref(45)
try {name.value=localStorage.getItem('party-player-name')||'';avatar.value=Number(localStorage.getItem('party-avatar'))||0}catch{}
const ready=computed(()=>!props.pending&&props.online)
const participants=computed(()=>props.state.players.filter(p=>p.participating))
const place=computed(()=>rank(participants.value).find(p=>p.id===props.me?.id)?.rank)
const selectedGame=computed(()=>gameInfo(props.state.mode))
const partyActive=computed(()=>!!props.state.party)
const canManageRound=computed(()=>!partyActive.value||(!['REACTION'].includes(props.state.mode)&&['WRITE','DISCUSS','VOTE','BID','WORDS','WORD_REVIEW','CLAIM','COLOR','FLEET_SETUP','FLEET_FIRE'].includes(props.state.party.stage)))
const canSkipRound=computed(()=>!partyActive.value||['WRITE','DISCUSS','VOTE','BID','WORDS'].includes(props.state.party.stage))
const connected=computed(()=>props.state.players.filter(p=>p.connected).length)
const fleetSeconds=ref(30),fleetDifficulty=ref(1)
const botCount=ref(1),autoHost=ref(false)
const botMinimum=computed(()=>selectedGame.value.minimum-1)
const botMaximum=computed(()=>(selectedGame.value.maximum||8)-1)
const canTest=computed(()=>props.state.players.every(p=>p.host||p.bot))
const gameOpen=computed(()=>props.state.phase==='LOBBY'&&!props.state.locked)
const difficulty={mixed:'Смешанная',easy:'Лёгкая',medium:'Средняя',hard:'Сложная'}
function send(action,fields={}) {
  if(action==='join'){try{localStorage.setItem('party-player-name',name.value);localStorage.setItem('party-avatar',String(avatar.value))}catch{}}
  emit('command',action,fields)
}
function openDictionary(){location.href='partygame://dictionary'}
function open(which){if(which==='fleetSettings'){fleetSeconds.value=props.state.fleetSeconds||30;fleetDifficulty.value=props.state.fleetDifficulty??1;}if(which==='bots'){botCount.value=props.state.botCount||botMinimum.value;autoHost.value=!!props.state.autoHost;}if(which==='music')volume.value=props.state.musicVolume;if(which==='wordSettings')wordSeconds.value=props.state.wordSeconds||45;modal.value=which}
function kick(id){kickTarget.value=props.state.players.find(p=>p.id===id);if(kickTarget.value)modal.value='kick'}
function confirm(action,fields={}){modal.value='';send(action,fields)}
watch(()=>props.me?.answered,(value,old)=>{if(value&&!old&&typeof navigator.vibrate==='function')navigator.vibrate(45)})
watch(()=>props.state.phase,()=>{if(['kick','settings','history','reset','games','wordSettings','bots','fleetSettings'].includes(modal.value))modal.value=''})
</script>
<template>
  <form v-if="!me&&!administrator" class="panel join-panel" @submit.prevent="send('join',{name:name.trim(),code,avatar})">
    <div class="join-emblem"><Icon name="users" size="29"/></div>
    <div><span class="eyebrow accent-text">Party Game</span><h1>Войти в игру</h1></div>
    <label class="field">Ваше имя<input v-model="name" maxlength="24" autocomplete="nickname" placeholder="Например, Алексей" required></label>
    <div class="avatar-picker"><span class="field-caption">Аватар</span><div class="avatar-grid"><button v-for="index in 8" :key="index" type="button" class="avatar-choice" :class="{selected:avatar===index-1}" :aria-label="'Аватар '+index" :aria-pressed="avatar===index-1" @click="avatar=index-1"><Avatar :value="index-1"/></button></div></div>
    <label class="field">Код комнаты<input v-model="code" maxlength="4" inputmode="numeric" pattern="[0-9]{4}" placeholder="0000" required class="code-input"></label>
    <p v-if="!gameOpen" class="form-warning">Подключение временно закрыто</p>
    <UiButton variant="primary" icon="arrow" type="submit" :disabled="!ready||!gameOpen||!name.trim()||!/^[0-9]{4}$/.test(code)">Подключиться</UiButton>
  </form>
  <section v-else-if="!me" class="panel empty-screen"><Icon name="info" size="32"/><h1>Комната недоступна</h1><p class="muted">Откройте комнату заново в приложении.</p></section>
  <template v-else>
    <template v-if="state.phase==='LOBBY'">
      <div class="page-title"><div><span class="eyebrow accent-text">{{selectedGame.title}}</span><h1>Лобби</h1></div><span class="tag"><Icon name="users" size="16"/>{{state.players.length}} / 8</span></div>
      <div v-if="me.host" class="panel lobby-room"><RoomInfo :state="state" administrator/><div v-if="state.mode==='QUIZ'||!state.mode" class="room-summary"><span><Icon name="star" size="17"/>{{state.settings.rounds}} вопросов</span><span><Icon name="timer" size="17"/>{{state.settings.seconds}} с</span><span>{{difficulty[state.settings.difficulty]}}</span></div><div v-else class="room-summary"><span>{{selectedGame.id==='BATTLESHIP'?'Поле 10 × 10':selectedGame.id==='TERRITORY'?'Поле 6 × 6':selectedGame.rounds+' раундов'}} · {{selectedGame.maximum===2?'2 игрока':'от '+selectedGame.minimum+' игроков'}}</span><span v-if="selectedGame.id==='WORD_DUEL'"><Icon name="timer" size="17"/>{{state.wordSeconds||45}} с</span></div></div>
      <section class="panel roster-panel"><div class="panel-heading"><h2>Игроки</h2><span class="muted">{{connected}} в сети</span></div><Players :players="state.players" :phase="state.phase" :self="me.id" :manage="me.host" @kick="kick"/></section>
      <template v-if="me.host">
        <div v-if="state.testMode" class="question-feedback waiting"><Icon name="info"/>Тестовый режим · {{state.botCount}} бот(ов) · {{state.autoHost?'Автоматическая партия':'Ручное управление'}}</div>
        <UiButton icon="star" @click="open('games')">Выбрать игру · {{selectedGame.title}}</UiButton>
        <div class="admin-tools">
          <UiButton v-if="['QUIZ','WORD_DUEL','BATTLESHIP'].includes(selectedGame.id)" icon="settings" @click="open(selectedGame.id==='BATTLESHIP'?'fleetSettings':selectedGame.id==='WORD_DUEL'?'wordSettings':'settings')">Настройки</UiButton>
          <UiButton v-if="!state.testMode" :icon="state.locked?'lock':'unlock'" :disabled="!ready" @click="send('lock',{locked:!state.locked})">{{state.locked?'Закрыто':'Открыто'}}</UiButton>
          <UiButton icon="music" @click="open('music')">Музыка</UiButton>
          <UiButton icon="history" @click="open('history')">История</UiButton>
          <UiButton icon="users" :disabled="!ready||!canTest" @click="open('bots')">{{state.testMode?'Настройки теста':'Тест с ботами'}}</UiButton>
          <UiButton v-if="administrator&&selectedGame.id==='WORD_DUEL'" icon="info" @click="openDictionary">Словарь</UiButton>
        </div>
        <div class="action-footer"><UiButton variant="primary" icon="play" :disabled="!ready||connected<selectedGame.minimum||connected>(selectedGame.maximum||8)" @click="send('start')">Начать игру</UiButton><small v-if="connected<selectedGame.minimum||connected>(selectedGame.maximum||8)">Игроков: {{selectedGame.maximum===selectedGame.minimum?selectedGame.minimum:selectedGame.minimum+'–'+(selectedGame.maximum||8)}}</small></div>
      </template>
      <div v-else class="action-footer"><p class="muted text-center">Ожидаем начала игры</p><UiButton icon="logout" :disabled="!ready" @click="send('leave')">Выйти из комнаты</UiButton></div>
    </template>
    <template v-else-if="state.phase==='RESULTS'">
      <FleetBoard v-if="state.mode==='BATTLESHIP'" :state="state" :me="me" interactive disabled/>
      <Podium :players="state.players" :unit="state.mode==='AUCTION'?'баланс':'очков'"/>
      <AuctionAccounts v-if="state.mode==='AUCTION'" :state="state" :self="me.id" details/>
      <section class="panel roster-panel"><h2>Итоговый счёт</h2><Players :players="participants" :phase="partyActive?'PARTY_SCORE':state.phase" :self="me.id"/></section>
      <div v-if="me.host" class="action-footer"><UiButton variant="primary" icon="play" :disabled="!ready" @click="send('reset')">Новая игра</UiButton></div>
    </template>
    <template v-else>
      <div v-if="state.testMode" class="question-feedback waiting"><Icon name="info"/>Тестовый режим{{state.autoHost?' · Автоигра':''}}</div>
      <FleetBoard v-if="state.mode==='BATTLESHIP'&&partyActive" :state="state" :me="me" interactive :disabled="!ready||state.autoHost" @command="send"/>
      <PartyBoard v-else-if="partyActive" :state="state" :me="me" interactive :disabled="!ready||state.autoHost" @command="send"/>
      <Countdown v-else-if="state.phase==='COUNTDOWN'" :state="state"/>
      <Question v-else :state="state" :interactive="me.participating" :answered="me.answered" :result="me.result" :disabled="!ready||state.autoHost" @answer="send('answer',{gameId:state.gameId,round:state.round,option:$event})"/>
      <section v-if="!partyActive&&state.phase==='REVEAL'&&me.participating" class="panel personal-result">
        <div class="result-symbol" :class="{negative:!me.result?.correct}"><Icon :name="me.result?.correct?'check':'close'" size="25"/></div>
        <div class="result-text"><h2>{{me.result?.correct?'Правильный ответ':me.result?'Неверный ответ':'Время вышло'}}</h2><small>{{place}} место · {{me.score}} очков</small></div>
        <strong class="result-points">+{{me.result?.points||0}}</strong>
      </section>
      <template v-if="me.host">
        <div class="game-controls">
          <UiButton v-if="canManageRound" :icon="state.paused?'play':'pause'" :disabled="!ready" @click="send(state.paused?'resume':'pause')">{{state.paused?'Продолжить':'Пауза'}}</UiButton>
          <UiButton v-if="state.phase==='QUESTION'&&canSkipRound" icon="skip" :disabled="!ready" @click="send('skip')">Пропустить</UiButton>
          <UiButton v-else-if="state.phase==='REVEAL'&&!state.autoHost" variant="primary" icon="arrow" :disabled="!ready||state.paused" @click="send('next')">{{state.round===state.total?'Итоги':'Далее'}}</UiButton>
          <UiButton variant="icon" icon="music" label="Музыка" @click="open('music')"/>
          <UiButton variant="icon" class="end-game-button" icon="stop" label="Завершить игру" @click="open('reset')"/>
        </div>
      </template>
      <section v-if="state.phase==='REVEAL'" class="panel roster-panel"><h2>Рейтинг</h2><Players :players="participants" :phase="partyActive?'PARTY_SCORE':state.phase" :self="me.id"/></section>
    </template>
  </template>
  <Modal v-if="modal==='bots'" title="Тестирование с ботами" @close="modal=''">
    <form class="settings-form" @submit.prevent="confirm('configureBots',{count:botCount,automatic:autoHost})">
      <label class="field">Количество ботов<select v-model.number="botCount"><option v-for="count in (botMaximum-botMinimum+1)" :key="count" :value="botMinimum+count-1">{{botMinimum+count-1}}</option></select></label>
      <label class="switch-row"><span>Автоматическая партия</span><input v-model="autoHost" type="checkbox" class="switch"/></label>
      <p class="muted text-sm">{{autoHost?'Боты управляют всеми участниками и переходят между раундами.':'Вы играете за себя, остальные участники — боты.'}}</p>
      <p class="muted text-sm">Тестовые результаты не сохраняются в историю и словарь.</p>
      <UiButton variant="primary" icon="check" type="submit" :disabled="!ready">Применить</UiButton>
      <UiButton v-if="state.testMode" :disabled="!ready" @click="confirm('configureBots',{count:0,automatic:false})">Отключить тестовый режим</UiButton>
    </form>
  </Modal>
  <Modal v-if="modal==='games'" title="Выберите игру" @close="modal=''">
    <div class="game-catalog"><button v-for="game in games" :key="game.id" type="button" class="game-catalog-item" :class="{selected:selectedGame.id===game.id}" :disabled="!ready" @click="confirm('selectGame',{mode:game.id})"><span class="game-catalog-icon"><Icon :name="game.icon" size="26"/></span><span><strong>{{game.title}}</strong><small>{{game.maximum===game.minimum?game.minimum:game.minimum+'–'+(game.maximum||8)}} игроков · {{game.description}}</small></span><Icon v-if="selectedGame.id===game.id" name="check"/></button></div>
  </Modal>
  <Modal v-if="modal==='fleetSettings'" title="Морской бой" @close="modal=''">
    <form class="settings-form" @submit.prevent="confirm('configureFleet',{seconds:fleetSeconds,difficulty:fleetDifficulty})">
      <label class="field">Время хода<select v-model.number="fleetSeconds"><option v-for="seconds in [15,20,30,45,60]" :key="seconds" :value="seconds">{{seconds}} с</option></select></label>
      <label class="field">Сложность бота<select v-model.number="fleetDifficulty"><option :value="0">Лёгкая</option><option :value="1">Средняя</option><option :value="2">Сложная</option></select></label>
      <UiButton variant="primary" icon="check" type="submit" :disabled="!ready">Сохранить</UiButton>
    </form>
  </Modal>
  <Modal v-if="modal==='wordSettings'" title="Словесная дуэль" @close="modal=''">
    <form class="settings-form" @submit.prevent="confirm('configureWordDuel',{seconds:wordSeconds})">
      <label class="field">Время раунда<select v-model.number="wordSeconds"><option v-for="seconds in [30,45,60,90,120,180]" :key="seconds" :value="seconds">{{seconds}} с</option></select></label>
      <UiButton variant="primary" icon="check" type="submit" :disabled="!ready">Сохранить</UiButton>
    </form>
  </Modal>
  <Modal v-if="modal==='settings'" title="Настройки игры" @close="modal=''"><GameSettings :state="state" :disabled="!ready" @save="confirm('configure',$event)"/></Modal>
  <Modal v-if="modal==='music'" title="Музыка телевизора" @close="modal=''">
    <label class="switch-row"><span>Музыка</span><input type="checkbox" class="switch" :checked="state.musicEnabled" :disabled="!ready" @change="send('music',{enabled:$event.target.checked,volume:state.musicVolume})"></label>
    <label class="field mt-4">Громкость · {{volume}}%<input v-model.number="volume" type="range" min="0" max="100" step="5" :disabled="!ready" @change="send('music',{enabled:state.musicEnabled,volume})"></label>
  </Modal>
  <Modal v-if="modal==='history'" title="История игр" @close="modal=''">
    <p v-if="!state.history.length" class="empty-state">Завершённых игр пока нет</p>
    <article v-for="game in [...state.history].reverse()" :key="game.gameId" class="history-entry">
      <h3>{{new Date(game.date).toLocaleString('ru-RU')}}</h3><small>{{gameInfo(game.mode).title}} · {{game.rounds}} раундов</small>
      <div v-for="p in rank(game.players.filter(p=>p.participating))" :key="p.id" class="history-row"><span>{{p.rank}}. {{p.name}}</span><strong>{{p.score}}</strong></div>
    </article>
  </Modal>
  <Modal v-if="modal==='kick'" title="Исключить игрока?" @close="modal=''"><p class="muted mb-4">{{kickTarget?.name}} покинет комнату.</p><div class="grid grid-cols-2 gap-3"><UiButton @click="modal=''">Отмена</UiButton><UiButton variant="danger" :disabled="!ready" @click="confirm('kick',{playerId:kickTarget.id})">Исключить</UiButton></div></Modal>
  <Modal v-if="modal==='reset'" title="Завершить игру?" @close="modal=''"><p class="muted mb-4">Текущий результат не будет сохранён.</p><div class="grid grid-cols-2 gap-3"><UiButton @click="modal=''">Отмена</UiButton><UiButton variant="danger" :disabled="!ready" @click="confirm('reset')">Завершить</UiButton></div></Modal>
</template>
