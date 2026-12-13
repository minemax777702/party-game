<script setup>
import { ref, computed } from 'vue'
import Players from '../components/Players.vue'
import Question from '../components/Question.vue'
import RoomInfo from '../components/RoomInfo.vue'
const props = defineProps({ state: Object, me: Object, administrator: Boolean, pending: Boolean, online: Boolean })
const emit = defineEmits(['command'])
const name = ref(''), code = ref('')
const confirmReset = ref(false)
const ready = computed(() => !props.pending && props.online)
function send(action, fields = {}) { emit('command', action, fields) }
</script>
<template>
  <form v-if="!me && !administrator" class="panel join-panel" @submit.prevent="send('join', { name: name.trim(), code })">
    <span class="eyebrow accent-text">Присоединяйтесь</span><h1>Войти в игру</h1>
    <label>Имя<input v-model="name" maxlength="24" autocomplete="nickname" placeholder="Ваше имя" required></label>
    <label>Код комнаты<input v-model="code" maxlength="4" inputmode="numeric" pattern="[0-9]{4}" placeholder="0000" required></label>
    <button class="primary" :disabled="!ready || !name.trim() || !/^[0-9]{4}$/.test(code)">Подключиться</button>
  </form>
  <section v-else-if="!me" class="panel"><h2>Сессия недоступна</h2><p>Откройте комнату заново в приложении.</p></section>
  <template v-else>
    <template v-if="state.phase === 'LOBBY'">
      <div class="split"><h1>Лобби</h1><span class="tag">{{ state.players.length }} / 8</span></div>
      <RoomInfo v-if="me.host" :state="state" administrator />
      <section class="panel"><h2>Игроки</h2><Players :players="state.players" :phase="state.phase" :self="me.id" /></section>
      <button v-if="me.host" class="primary" :disabled="!ready || state.players.filter(p => p.connected).length < 2" @click="send('start')">Начать игру</button>
      <template v-else><p class="muted center">Ожидаем начала игры</p><button class="secondary" :disabled="!ready" @click="send('leave')">Выйти из комнаты</button></template>
    </template>
    <template v-else-if="state.phase === 'RESULTS'">
      <h1>Результаты</h1><section class="panel"><Players :players="state.players" :phase="state.phase" :self="me.id" /></section>
      <button v-if="me.host" class="primary" :disabled="!ready" @click="send('reset')">Новая игра</button>
    </template>
    <template v-else>
      <Question :state="state" :interactive="true" :answered="me.answered" :disabled="!ready" @answer="send('answer', { round: state.round, option: $event })" />
      <button v-if="me.host && state.phase === 'REVEAL'" class="primary" :disabled="!ready" @click="send('next')">{{ state.round === state.total ? 'Результаты' : 'Следующий вопрос' }}</button>
      <section v-if="state.phase === 'REVEAL'" class="panel"><h2>Счёт</h2><Players :players="state.players" :phase="state.phase" :self="me.id" /></section>
      <template v-if="me.host">
        <button v-if="!confirmReset" class="secondary" @click="confirmReset = true">Завершить игру</button>
        <section v-else class="panel"><p>Завершить текущую игру?</p><div class="split"><button class="secondary" @click="confirmReset = false">Отмена</button><button class="primary" :disabled="!ready" @click="confirmReset = false; send('reset')">Завершить</button></div></section>
      </template>
    </template>
  </template>
</template>
