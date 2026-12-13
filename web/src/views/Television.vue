<script setup>
import { computed } from 'vue'
import Players from '../components/Players.vue'
import Question from '../components/Question.vue'
import RoomInfo from '../components/RoomInfo.vue'
import Countdown from '../components/Countdown.vue'
import Podium from '../components/Podium.vue'
import Icon from '../components/Icon.vue'
const props=defineProps({state:Object})
const lobby=computed(()=>props.state.phase==='LOBBY')
const results=computed(()=>props.state.phase==='RESULTS')
const players=computed(()=>lobby.value?props.state.players:props.state.players.filter(p=>p.participating))
const connected=computed(()=>players.value.filter(p=>p.connected).length)
const answered=computed(()=>players.value.filter(p=>p.answered).length)
</script>
<template>
  <div class="tv-layout" :class="{'tv-lobby':lobby,'tv-results':results}">
    <section v-if="lobby" class="panel tv-welcome">
      <div class="tv-welcome-heading"><span class="eyebrow accent-text">Викторина для компании</span><h1>Пора играть<span class="accent-text">.</span></h1><p>Подключитесь со смартфона и присоединяйтесь к комнате.</p></div>
      <RoomInfo :state="state"/>
      <div class="tv-game-meta"><span><Icon name="star" size="21"/>{{state.settings.rounds}} вопросов</span><span><Icon name="timer" size="21"/>{{state.settings.seconds}} с на ответ</span></div>
    </section>
    <Podium v-else-if="results" :players="players"/>
    <Countdown v-else-if="state.phase==='COUNTDOWN'" :state="state"/>
    <Question v-else :state="state"/>
    <aside class="panel tv-roster">
      <div class="panel-heading"><h2>{{results?'Результаты':state.phase==='REVEAL'?'Таблица лидеров':'Игроки'}}</h2><span class="tag">{{lobby?players.length+' / 8':players.length}}</span></div>
      <Players :players="players" :phase="state.phase"/>
      <div class="tv-roster-footer"><Icon :name="results?'trophy':state.phase==='QUESTION'?'check':state.locked?'lock':'users'" size="19"/><span>{{results?'Игра завершена':lobby?(state.locked?'Комната закрыта':connected+' в сети · ожидание старта'):state.phase==='QUESTION'?answered+' из '+players.length+' ответили':state.phase==='COUNTDOWN'?'Следующий раунд':'Очки начислены'}}</span></div>
    </aside>
  </div>
</template>
