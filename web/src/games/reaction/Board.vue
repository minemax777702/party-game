<script setup>
import { computed, inject } from 'vue'
import { gameInfo } from '../../games.js'
import { reactionSignalKey } from '../../useGame.js'
import Icon from '../../components/Icon.vue'
import RoundTimer from '../../components/RoundTimer.vue'

const props=defineProps({state:Object,me:Object,interactive:Boolean,disabled:Boolean})
const emit=defineEmits(['command'])
const stage=computed(()=>props.state.party.stage)
const synchronizedSignal=inject(reactionSignalKey,null)
const signal=computed(()=>synchronizedSignal?synchronizedSignal.value:stage.value==='SIGNAL')
const info=computed(()=>gameInfo('REACTION'))
const participating=computed(()=>props.interactive&&props.me?.participating)
const submitted=computed(()=>props.me?.answered)
const ready=computed(()=>participating.value&&!props.disabled&&!submitted.value&&!props.state.paused)
const timed=computed(()=>props.state.party.timed)
const duration=5
const labels={WAIT:'Ожидание сигнала',SIGNAL:'Сигнал',REVEAL:'Результаты раунда'}
function action(name){emit('command',name,{gameId:props.state.gameId,round:props.state.round})}
</script>
<template>
  <section class="panel party-board" :class="'party-'+stage.toLowerCase()">
    <div class="question-meta">
      <div class="question-context"><span class="eyebrow">Раунд {{state.round}} / {{state.total}}</span><span class="category">{{info.title}}</span></div>
      <RoundTimer v-if="timed" :duration="duration" :paused="state.paused"/>
      <span v-else class="tag">{{labels[stage]}}</span>
    </div>
    <p v-if="state.paused" class="question-feedback">Игра на паузе</p>
    <template v-if="['WAIT','SIGNAL'].includes(stage)">
      <button v-if="participating" type="button" class="reaction-pad" :class="{signal,submitted}" :disabled="!ready" @click="action('tap')"><Icon :name="submitted?'check':'bolt'" size="56"/><strong>{{submitted?'Принято':signal?'ЖМИ!':'Ждите'}}</strong><span>{{submitted?'Ожидаем результаты':signal?'Нажмите сейчас':'Не нажимайте до сигнала'}}</span></button>
      <div v-else class="reaction-pad" :class="{signal}"><Icon name="bolt" size="64"/><strong>{{signal?'ЖМИ!':'Ждите сигнала'}}</strong><span>Нажимайте на смартфоне</span></div>
    </template>
    <template v-else>
      <h1 class="party-prompt">{{state.party.prompt}}</h1>
      <div v-if="state.party.summary" class="party-summary"><Icon name="info"/><strong>{{state.party.summary}}</strong></div>
      <p v-if="participating&&me.partyResult" class="question-feedback">{{me.partyResult.message}} · {{me.partyResult.points>0?'+':''}}{{me.partyResult.points}} очков</p>
    </template>
  </section>
</template>

<style scoped src="./styles.css"></style>
