<script setup>
import { ref, computed, watch } from 'vue'
import Players from '../components/Players.vue'
import Question from '../components/Question.vue'
import RoomInfo from '../components/RoomInfo.vue'
import GameSettings from '../components/GameSettings.vue'
import Countdown from '../components/Countdown.vue'
import Podium from '../components/Podium.vue'
import { rank } from '../state.js'
const props = defineProps({ state: Object, me: Object, administrator: Boolean, pending: Boolean, online: Boolean })
const emit = defineEmits(['command'])
const avatars = ['⭐','🐱','🐶','🦊','🐼','🐸','🦉','🐙']
const name = ref(''), code = ref(''), avatar = ref(0), confirmReset = ref(false), settingsOpen = ref(false), historyOpen = ref(false)
try { name.value = localStorage.getItem('party-player-name') || ''; avatar.value = Number(localStorage.getItem('party-avatar')) || 0 } catch {}
const ready = computed(() => !props.pending && props.online)
const place = computed(() => rank(props.state.players.filter(p => p.participating)).find(p => p.id === props.me?.id)?.rank)
function send(action, fields = {}) {
  if (action === 'join') { try { localStorage.setItem('party-player-name', name.value); localStorage.setItem('party-avatar', String(avatar.value)) } catch {} }
  emit('command', action, fields)
}
watch(() => props.me?.answered, (value, old) => { if (value && !old && typeof navigator.vibrate === 'function') navigator.vibrate(45) })
watch(() => props.state.phase, () => { confirmReset.value = false })
</script>
<template>
  <form v-if="!me && !administrator" class="panel join-panel" @submit.prevent="send('join', { name: name.trim(), code, avatar })">
    <span class="eyebrow accent-text">Присоединяйтесь</span><h1>Войти в игру</h1>
    <label>Имя<input v-model="name" maxlength="24" autocomplete="nickname" placeholder="Ваше имя" required></label>
    <div class="grid grid-cols-4 gap-2 my-3"><button v-for="(icon,index) in avatars" :key="icon" type="button" class="avatar-choice" :class="{selected:avatar===index}" :aria-label="'Аватар ' + (index+1)" :aria-pressed="avatar===index" @click="avatar=index">{{icon}}</button></div>
    <label>Код комнаты<input v-model="code" maxlength="4" inputmode="numeric" pattern="[0-9]{4}" placeholder="0000" required></label>
    <p v-if="state.locked || state.phase !== 'LOBBY'" class="notice">Подключение временно закрыто</p>
    <button class="primary" :disabled="!ready || state.locked || state.phase !== 'LOBBY' || !name.trim() || !/^[0-9]{4}$/.test(code)">Подключиться</button>
  </form>
  <section v-else-if="!me" class="panel"><h2>Сессия недоступна</h2><p>Откройте комнату заново в приложении.</p></section>
  <template v-else>
    <template v-if="state.phase === 'LOBBY'">
      <div class="split"><h1>Лобби</h1><span class="tag">{{ state.players.length }} / 8</span></div>
      <RoomInfo v-if="me.host" :state="state" administrator />
      <section class="panel"><h2>Игроки</h2><Players :players="state.players" :phase="state.phase" :self="me.id" :manage="me.host && ready" @kick="send('kick',{playerId:$event})" /></section>
      <template v-if="me.host">
        <button class="primary" :disabled="!ready || state.players.filter(p => p.connected).length < 2" @click="send('start')">Начать игру · {{state.settings.rounds}} вопросов</button>
        <button class="secondary" @click="settingsOpen=!settingsOpen">Настройки игры</button>
        <GameSettings v-if="settingsOpen" :state="state" :disabled="!ready" @save="send('configure',$event)" />
        <button class="secondary" :disabled="!ready" @click="send('lock',{locked:!state.locked})">{{ state.locked ? 'Открыть подключение' : 'Закрыть подключение' }}</button>
        <section class="panel"><h2>Музыка телевизора</h2><label class="split my-3">Разрешить музыку<input type="checkbox" :checked="state.musicEnabled" :disabled="!ready" class="h-5 w-5 accent-accent" @change="send('music',{enabled:$event.target.checked,volume:state.musicVolume})"></label><label class="setting">Громкость {{state.musicVolume}}%<input type="range" min="0" max="100" step="5" :value="state.musicVolume" :disabled="!ready" @change="send('music',{enabled:state.musicEnabled,volume:Number($event.target.value)})"></label></section>
        <button class="secondary" @click="historyOpen=!historyOpen">История игр ({{state.history.length}})</button>
        <section v-if="historyOpen" class="panel"><p v-if="!state.history.length" class="muted">Завершённых игр пока нет</p><article v-for="game in [...state.history].reverse()" :key="game.gameId" class="py-3 border-b border-stroke"><p>{{new Date(game.date).toLocaleString('ru-RU')}} · {{game.rounds}} вопросов</p><p v-for="p in rank(game.players.filter(p=>p.participating))" :key="p.id" class="text-sm text-muted">{{p.rank}}. {{p.name}} — {{p.score}}</p></article></section>
      </template>
      <template v-else><p class="muted center">Ожидаем начала игры</p><button class="secondary" :disabled="!ready" @click="send('leave')">Выйти из комнаты</button></template>
    </template>
    <template v-else-if="state.phase === 'RESULTS'">
      <h1>Результаты</h1><Podium :players="state.players" /><section class="panel"><Players :players="state.players.filter(p=>p.participating)" :phase="state.phase" :self="me.id" /></section>
      <button v-if="me.host" class="primary" :disabled="!ready" @click="send('reset')">Новая игра</button>
    </template>
    <template v-else>
      <Countdown v-if="state.phase==='COUNTDOWN'" :state="state" />
      <section v-else-if="state.phase==='QUESTION' && (me.answered || !me.participating)" class="panel text-center py-10"><div class="text-5xl text-accent mb-4">✓</div><h1>{{me.answered?'Ответ принят':'Вы наблюдаете'}}</h1><p class="muted mt-4">Ожидаем остальных · {{Math.ceil(state.remaining/1000)}} с</p></section>
      <Question v-else :state="state" :interactive="me.participating" :answered="me.answered" :disabled="!ready" @answer="send('answer', { gameId:state.gameId, round: state.round, option: $event })" />
      <section v-if="state.phase==='REVEAL' && me.participating" class="panel"><h2>{{me.result?.correct?'Правильный ответ!':me.result?'Неверный ответ':'Время вышло'}}</h2><div class="split mt-4"><strong class="text-3xl text-accent">+{{me.result?.points || 0}}</strong><span>{{place}} место · {{me.score}} очков</span></div></section>
      <button v-if="me.host && state.phase === 'REVEAL'" class="primary" :disabled="!ready || state.paused" @click="send('next')">{{ state.round === state.total ? 'Результаты' : 'Следующий вопрос' }}</button>
      <section v-if="state.phase === 'REVEAL'" class="panel"><h2>Счёт</h2><Players :players="state.players.filter(p=>p.participating)" :phase="state.phase" :self="me.id" /></section>
      <template v-if="me.host">
        <div class="grid grid-cols-2 gap-2"><button class="secondary" :disabled="!ready" @click="send(state.paused?'resume':'pause')">{{state.paused?'Продолжить':'Пауза'}}</button><button v-if="state.phase==='QUESTION'" class="secondary" :disabled="!ready" @click="send('skip')">Пропустить</button></div>
        <button v-if="!confirmReset" class="secondary" @click="confirmReset = true">Завершить игру</button>
        <section v-else class="panel"><p>Завершить текущую игру?</p><div class="split"><button class="secondary" @click="confirmReset = false">Отмена</button><button class="primary" :disabled="!ready" @click="confirmReset = false; send('reset')">Завершить</button></div></section>
      </template>
    </template>
  </template>
</template>
