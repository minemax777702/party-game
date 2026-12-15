<script setup>
import { computed } from 'vue'
import Players from '../components/Players.vue'
import Question from '../components/Question.vue'
import RoomInfo from '../components/RoomInfo.vue'
import Countdown from '../components/Countdown.vue'
import Podium from '../components/Podium.vue'
import AuctionAccounts from '../components/AuctionAccounts.vue'
import Icon from '../components/Icon.vue'
import { answerOutcome } from '../state.js'
import { gameInfo } from '../games.js'
import PartyBoard from '../components/PartyBoard.vue'
import FleetBoard from '../components/FleetBoard.vue'
const props=defineProps({state:Object})
const selectedGame=computed(()=>gameInfo(props.state.mode))
const partyActive=computed(()=>!!props.state.party)
const lobby=computed(()=>props.state.phase==='LOBBY')
const results=computed(()=>props.state.phase==='RESULTS')
const players=computed(()=>lobby.value?props.state.players:props.state.players.filter(p=>p.participating))
const connected=computed(()=>players.value.filter(p=>p.connected).length)
const answered=computed(()=>players.value.filter(p=>p.answered).length)
const correctCount=computed(()=>players.value.filter(p=>answerOutcome(p,props.state.phase)==='correct').length)
const incorrectCount=computed(()=>players.value.filter(p=>answerOutcome(p,props.state.phase)==='incorrect').length)
const missedCount=computed(()=>players.value.filter(p=>answerOutcome(p,props.state.phase)==='missed').length)
</script>
<template>
  <div class="tv-layout" :class="{'tv-lobby':lobby,'tv-results':results}">
    <section v-if="lobby" class="panel tv-welcome">
      <div class="tv-welcome-heading"><span class="eyebrow accent-text">{{selectedGame.title}}{{state.testMode?' · Тест':''}}</span><h1>Пора играть<span class="accent-text">.</span></h1><p>{{state.testMode?'Тестовая партия с виртуальными игроками.':'Подключитесь со смартфона и присоединяйтесь к комнате.'}}</p></div>
      <RoomInfo :state="state"/>
      <div class="tv-game-meta"><span><Icon name="star" size="21"/>{{selectedGame.id==='QUIZ'?state.settings.rounds+' вопросов':selectedGame.id==='BATTLESHIP'?'Поле 10 × 10':selectedGame.id==='TERRITORY'?'Поле 6 × 6':selectedGame.rounds+' раундов'}}</span><span v-if="selectedGame.id==='WORD_DUEL'"><Icon name="timer" size="21"/>{{state.wordSeconds||45}} с</span><span><Icon name="users" size="21"/>{{selectedGame.maximum===2?'2 игрока':'От '+selectedGame.minimum+' игроков'}}</span></div>
    </section>
    <FleetBoard v-else-if="state.mode==='BATTLESHIP'&&partyActive" :state="state"/>
    <Podium v-else-if="results" :players="players" :unit="state.mode==='AUCTION'?'баланс':'очков'"/>
    <PartyBoard v-else-if="partyActive" :state="state"/>
    <Countdown v-else-if="state.phase==='COUNTDOWN'" :state="state"/>
    <Question v-else :state="state"/>
    <aside class="panel tv-roster">
      <div class="panel-heading"><h2>{{results?'Результаты':state.phase==='REVEAL'?'Результаты раунда':'Игроки'}}</h2><span class="tag">{{state.testMode?'Тест · ':''}}{{lobby?players.length+' / 8':players.length}}</span></div>
      <AuctionAccounts v-if="results&&state.mode==='AUCTION'" :state="state"/>
      <Players v-else :players="players" :phase="partyActive&&(['REVEAL','RESULTS'].includes(state.phase)||state.mode==='TERRITORY'||state.mode==='BATTLESHIP')?'PARTY_SCORE':state.phase"/>
      <div class="tv-roster-footer"><Icon :name="results?'trophy':state.phase==='QUESTION'?'check':state.locked?'lock':'users'" size="19"/><span>{{results?'Игра завершена':lobby?(state.locked?'Комната закрыта':connected+' в сети · ожидание старта'):state.phase==='QUESTION'?state.mode==='BATTLESHIP'?(state.party.stage==='FLEET_SETUP'?answered+' / 2 готовы':'Выстрел '+state.round):answered+' из '+players.length+' ответили':state.phase==='COUNTDOWN'?'Следующий раунд':partyActive?'Очки начислены':correctCount+' верно · '+incorrectCount+' неверно · '+missedCount+' без ответа'}}</span></div>
    </aside>
  </div>
</template>
