<script setup>
import { computed } from 'vue'
import { gameBoard } from '../games/registry.js'
import Players from '../components/Players.vue'
import RoomInfo from '../components/RoomInfo.vue'
import Countdown from '../components/Countdown.vue'
import Podium from '../components/Podium.vue'
import Icon from '../components/Icon.vue'
import { gameInfo, gameUi } from '../games.js'
const props=defineProps({state:Object})
const selectedGame=computed(()=>gameInfo(props.state.mode))
const selectedUi=computed(()=>gameUi(props.state.mode))
const partyActive=computed(()=>!!props.state.party)
const lobby=computed(()=>props.state.phase==='LOBBY')
const results=computed(()=>props.state.phase==='RESULTS')
const players=computed(()=>lobby.value?props.state.players:props.state.players.filter(p=>p.participating))
const connected=computed(()=>players.value.filter(p=>p.connected).length)
const answered=computed(()=>players.value.filter(p=>p.answered).length)
</script>
<template>
  <div class="tv-layout" :class="{'tv-lobby':lobby,'tv-results':results,'tv-game-owned':partyActive&&selectedUi.ownsTvLayout}">
    <section v-if="lobby" class="panel tv-welcome">
      <div class="tv-welcome-heading"><span class="eyebrow accent-text">{{selectedGame?.title || "Party Game"}}</span><h1>Игровая комната<span class="accent-text">.</span></h1><p>Подключитесь со смартфона и присоединяйтесь к комнате.</p></div>
      <RoomInfo :state="state"/>
      <div v-if="selectedGame" class="tv-game-meta"><span v-for="(item,index) in (selectedGame ? selectedUi.lobby(state,selectedGame) : []).filter(item=>item.icon)" :key="index"><Icon :name="item.icon" size="21"/>{{item.text}}</span></div>
    </section>
    <component :is="gameBoard(state.mode)" v-else-if="results&&selectedUi.resultsBoard&&partyActive" :state="state"/>
    <Podium v-else-if="results" :players="players" unit="очков"/>
    <component :is="gameBoard(state.mode)" v-else-if="partyActive" :state="state"/>
    <Countdown v-else-if="state.phase==='COUNTDOWN'" :state="state"/>
    <component :is="gameBoard(state.mode)" v-else :state="state"/>
    <aside v-if="!(partyActive&&selectedUi.ownsTvLayout)" class="panel tv-roster">
      <div class="panel-heading"><h2>{{results?'Результаты':state.phase==='REVEAL'?'Результаты раунда':'Игроки'}}</h2><span class="tag">{{lobby?players.length+' / 8':players.length}}</span></div>
      <Players :players="players" :phase="selectedUi.rosterPhase(state)"/>
      <div class="tv-roster-footer"><Icon :name="results?'trophy':state.phase==='QUESTION'?'check':state.locked?'lock':'users'" size="19"/><span>{{results?'Игра завершена':lobby?(state.locked?'Комната закрыта':connected+' в сети · '+(selectedGame?'ожидание старта':'нет доступных игр')):state.phase==='QUESTION'?selectedUi.questionStatus(state,answered,players.length):state.phase==='COUNTDOWN'?'Следующий раунд':'Очки начислены'}}</span></div>
    </aside>
  </div>
</template>

<style scoped>
.tv-game-owned{grid-template-columns:minmax(0,1fr)}
</style>
