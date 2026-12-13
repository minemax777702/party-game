<script setup>
import Players from '../components/Players.vue'
import Question from '../components/Question.vue'
import RoomInfo from '../components/RoomInfo.vue'
import Countdown from '../components/Countdown.vue'
import Podium from '../components/Podium.vue'
defineProps({ state: Object })
</script>
<template>
  <div v-if="state.phase === 'LOBBY'" class="tv-layout">
    <section class="tv-welcome"><span class="eyebrow accent-text">Локальная викторина</span><h1>Собираемся<br>играть<span class="accent-text">.</span></h1><p class="lead">{{state.settings.rounds}} вопросов · {{state.settings.seconds}} секунд на ответ</p><RoomInfo :state="state" /></section>
    <section class="panel tv-roster"><div class="split"><h2>Игроки</h2><span class="tag">{{ state.players.length }} / 8</span></div><Players :players="state.players" :phase="state.phase" /><p class="muted mt-4">{{state.locked?'Подключение закрыто':'Ожидание запуска игры'}}</p></section>
  </div>
  <div v-else-if="state.phase === 'RESULTS'" class="tv-layout"><section class="tv-welcome"><span class="eyebrow accent-text">Финал игры</span><h1>Отличная<br>игра<span class="accent-text">!</span></h1><Podium :players="state.players" /></section><section class="panel"><h2>Результаты</h2><Players :players="state.players.filter(p=>p.participating)" :phase="state.phase" /></section></div>
  <div v-else-if="state.phase === 'COUNTDOWN'" class="tv-layout playing"><Countdown :state="state"/><section class="panel"><h2>Игроки</h2><Players :players="state.players.filter(p=>p.participating)" :phase="state.phase"/></section></div>
  <div v-else class="tv-layout playing"><Question :state="state" /><section class="panel tv-roster"><h2>{{ state.phase === 'REVEAL' ? 'Счёт' : 'Ответили' }}</h2><Players :players="state.players.filter(p=>p.participating)" :phase="state.phase" /></section></div>
</template>
