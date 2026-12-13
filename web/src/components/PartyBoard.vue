<script setup>
import { computed, inject, ref, watch } from 'vue'
import { gameInfo, privateKey } from '../games.js'
import { privateGameKey } from '../useGame.js'
import Icon from './Icon.vue'
import UiButton from './UiButton.vue'
import RoundTimer from './RoundTimer.vue'

const props=defineProps({state:Object,me:Object,interactive:Boolean,disabled:Boolean})
const emit=defineEmits(['command'])
const personal=inject(privateGameKey)
const stage=computed(()=>props.state.party.stage)
const mode=computed(()=>props.state.mode)
const info=computed(()=>gameInfo(mode.value))
const participating=computed(()=>props.interactive&&props.me?.participating)
const submitted=computed(()=>props.me?.answered)
const ready=computed(()=>participating.value&&!props.disabled&&!submitted.value&&!props.state.paused)
const privateData=computed(()=>personal?.value?.scope===privateKey(props.state,props.me?.id)?personal.value:null)
const secretReady=computed(()=>!!privateData.value)
const draft=ref('')
watch([()=>props.state.gameId,()=>props.state.round],()=>{draft.value=''})
const timed=computed(()=>props.state.party.timed)
const duration=computed(()=>({SIGNAL:5,WRITE:35,DISCUSS:120,VOTE:25})[stage.value]||1)
const labels={WAIT:'Ожидание сигнала',SIGNAL:'Сигнал',WRITE:'Придумайте ответ',DISCUSS:'Обсуждение',VOTE:'Голосование',REVEAL:'Результаты раунда'}
function action(name,fields={}) {emit('command',name,{gameId:props.state.gameId,round:props.state.round,...fields})}
function vote(choice) {if(ready.value&&secretReady.value&&choice.id!==privateData.value?.ownChoice)action('vote',{choiceId:choice.id})}
</script>
<template>
  <section class="panel party-board" :class="'party-'+stage.toLowerCase()">
    <div class="question-meta">
      <div class="question-context"><span class="eyebrow">Раунд {{state.round}} / {{state.total}}</span><span class="category">{{info.title}}</span></div>
      <RoundTimer v-if="timed" :duration="duration" :paused="state.paused"/>
      <span v-else class="tag">{{labels[stage]}}</span>
    </div>
    <p v-if="state.paused" class="question-feedback">Игра на паузе</p>
    <template v-if="mode==='REACTION'&&['WAIT','SIGNAL'].includes(stage)">
      <button v-if="participating" type="button" class="reaction-pad" :class="{signal:stage==='SIGNAL',submitted}" :disabled="!ready" @click="action('tap')"><Icon :name="submitted?'check':'bolt'" size="56"/><strong>{{submitted?'Принято':stage==='SIGNAL'?'ЖМИ!':'Ждите'}}</strong><span>{{submitted?'Ожидаем результаты':stage==='SIGNAL'?'Нажмите сейчас':'Не нажимайте до сигнала'}}</span></button>
      <div v-else class="reaction-pad" :class="{signal:stage==='SIGNAL'}"><Icon name="bolt" size="64"/><strong>{{stage==='SIGNAL'?'ЖМИ!':'Ждите сигнала'}}</strong><span>Нажимайте на смартфоне</span></div>
    </template>
    <template v-else>
      <h1 class="party-prompt">{{state.party.prompt}}</h1>
      <div v-if="mode==='SPY'&&participating&&['DISCUSS','VOTE'].includes(stage)" class="secret-card">
        <span class="eyebrow">Только для вас</span>
        <template v-if="secretReady"><strong>{{privateData.role==='spy'?'Вы — шпион':'Вы — мирный игрок'}}</strong><p>{{privateData.role==='spy'?'Попробуйте выяснить локацию, не выдавая себя.':'Локация: '+privateData.location}}</p></template>
        <p v-else>Загрузка секретной роли…</p>
      </div>
      <template v-if="stage==='WRITE'">
        <form v-if="participating&&!submitted" class="party-form" @submit.prevent="action('write',{text:draft.trim()})">
          <label class="field">Ваш вариант<input v-model="draft" maxlength="64" placeholder="Напишите ответ" autocomplete="off" required></label>
          <UiButton variant="primary" icon="arrow" type="submit" :disabled="!ready||!draft.trim()">Отправить</UiButton>
        </form>
        <div v-else class="party-wait"><Icon :name="submitted?'check':'timer'" size="40"/><p>{{submitted?'Ответ принят.':'Игроки придумывают ответы.'}}</p></div>
      </template>
      <div v-else-if="stage==='DISCUSS'" class="party-wait"><Icon name="users" size="48"/><p>Обсуждайте локацию, не называя её напрямую.</p></div>
      <template v-else-if="stage==='VOTE'||stage==='REVEAL'">
        <div v-if="stage==='REVEAL'&&state.party.summary" class="party-summary"><Icon name="info"/><strong>{{state.party.summary}}</strong></div>
        <div v-if="state.party.choices.length" class="party-choices">
          <component :is="participating&&stage==='VOTE'?'button':'div'" v-for="(choice,index) in state.party.choices" :key="choice.id" class="party-choice"
            :class="{truth:stage==='REVEAL'&&choice.truth,own:stage==='VOTE'&&privateData?.ownChoice===choice.id}" :disabled="participating&&stage==='VOTE'&&(!ready||!secretReady||privateData?.ownChoice===choice.id)" @click="stage==='VOTE'&&vote(choice)">
            <span class="letter">{{index+1}}</span><div class="party-choice-text"><strong>{{choice.text}}</strong><small v-if="stage==='REVEAL'&&choice.votes!=null">{{choice.author?choice.author+' · ':''}}Голосов: {{choice.votes}}</small><small v-else-if="stage==='VOTE'&&privateData?.ownChoice===choice.id">Ваш вариант</small></div>
            <Icon v-if="stage==='REVEAL'&&choice.truth" name="check" size="20"/>
          </component>
        </div>
        <p v-if="stage==='VOTE'&&participating&&submitted" class="question-feedback waiting">Голос принят. Ожидаем результатов.</p>
        <p v-if="stage==='REVEAL'&&participating&&me.partyResult" class="question-feedback">{{me.partyResult.message}} · {{me.partyResult.points>0?'+':''}}{{me.partyResult.points}} очков</p>
      </template>
    </template>
  </section>
</template>
