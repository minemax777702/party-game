<script setup>
import { computed, inject, ref, watch } from 'vue'
import { privateGameKey } from '../../useGame.js'
import { privateKey } from '../../games.js'
import UiButton from '../../components/UiButton.vue'
import Avatar from '../../components/Avatar.vue'
import Icon from '../../components/Icon.vue'
import Modal from '../../components/Modal.vue'
import Timer from './Timer.vue'
import VoteProgress from './VoteProgress.vue'
import Roster from './Roster.vue'
import Results from './Results.vue'
import Duel from './Duel.vue'
import { roundPlace,hasOtherGuessers,solvedLabel } from './presentation.js'

const props=defineProps({state:Object,me:Object,interactive:Boolean,disabled:Boolean})
const emit=defineEmits(['command'])
const personal=inject(privateGameKey,ref(null))
const party=computed(()=>props.state.party||{})
const step=computed(()=>party.value.step)
const playerMap=computed(()=>Object.fromEntries(props.state.players.map(player=>[player.id,player])))
const players=computed(()=>(party.value.order||[]).map(id=>playerMap.value[id]).filter(Boolean))
const current=computed(()=>playerMap.value[party.value.current])
const currentName=computed(()=>current.value?.name||'Игрок')
const mine=computed(()=>props.interactive&&props.me?.id===party.value.current)
const eligible=computed(()=>props.interactive&&party.value.order?.includes(props.me?.id))
const locked=computed(()=>props.disabled||props.state.paused)
const privateData=computed(()=>props.interactive&&personal.value?.scope===privateKey(props.state,props.me?.id)?personal.value:null)
const character=computed(()=>privateData.value?.characters?.[party.value.current])
const card=ref(''),showCards=ref(false)
watch([()=>props.state.gameId,()=>props.state.round],()=>{card.value='';showCards.value=false})
watch([()=>party.value.current,step],()=>{showCards.value=false})
const voted=computed(()=>party.value.votes?.includes(props.me?.id))
const assigned=computed(()=>party.value.assigned?.includes(props.me?.id))
const voting=computed(()=>['vote','guess'].includes(step.value))
const voters=computed(()=>players.value.filter(player=>player.id!==party.value.current))
const myPlace=computed(()=>roundPlace(party.value,props.me?.id))
const progressPlayers=computed(()=>step.value==='assign'?players.value:voters.value)
const progressCompleted=computed(()=>(step.value==='assign'?party.value.assigned:party.value.votes)||[])
const showProgress=computed(()=>props.interactive&&(step.value==='assign'||voting.value)&&progressPlayers.value.length>1)
const canPass=computed(()=>hasOtherGuessers(party.value))
const chaos=computed(()=>party.value.variant==='chaos')
const balance=computed(()=>party.value.coins?.[props.me?.id]??0)
const canAttack=computed(()=>chaos.value&&eligible.value&&!mine.value&&myPlace.value===null&&party.value.attackAvailable&&(party.value.attacks?.[props.me?.id]??0)<2)
const canReplaceUnknown=computed(()=>eligible.value&&!mine.value&&step.value==='ask'&&party.value.replacementAvailable&&!party.value.replacementVotes?.includes(props.me?.id)&&Boolean(character.value))
const changed=computed(()=>props.interactive&&party.value.changedCards?.includes(props.me?.id))
const outcome=computed(()=>party.value.duelOutcome)
const duelMessage=computed(()=>{
  const result=outcome.value
  if(!result)return ''
  if(props.interactive&&![result.attacker,result.defender].includes(props.me?.id))return ''
  const target=playerMap.value[result.target]?.name||'Игрок'
  const detail=result.changed?target+' получает нового персонажа.':result.ability==='steal'?target+' теряет '+(result.stolen||'0')+' монет.':''
  switch(result.effect){
    case 'blocked':return 'Щит сработал! Атака заблокирована.'
    case 'reflected':return 'Отражение сработало! '+detail
    case 'hit':return 'Атака сработала! '+detail
    case 'repelled':return 'Защитник победил. Атака отменена.'
    case 'tie':return 'Ничья. Атака отменена.'
    default:return 'Дуэль завершена.'
  }
})
const canVote=computed(()=>eligible.value&&!mine.value&&voting.value&&!voted.value)
const privateCharacters=computed(()=>players.value.filter(player=>player.id!==props.me?.id&&privateData.value?.characters?.[player.id]))
const heading=computed(()=>{
  if(props.state.paused)return 'Небольшая пауза'
  if(step.value==='assign')return 'Кто кем будет?'
  if(mine.value)return voting.value?(step.value==='guess'?'Проверяем догадку':'Игроки отвечают'):'Твой ход!'
  if(props.interactive&&canVote.value)return step.value==='guess'?'Верная догадка?':'Что ответим?'
  if(props.interactive&&voted.value&&voting.value)return 'Ответ принят!'
  if(myPlace.value!==null&&!voting.value)return 'Ты уже угадал!'
  return props.interactive?'Ход другого игрока':voting.value?(step.value==='guess'?'Проверяем догадку':'Игроки отвечают'):'Сейчас ходит'
})
const hint=computed(()=>{
  if(props.state.paused)return 'Продолжим, когда все будут готовы.'
  if(step.value==='assign')return props.interactive?(assigned.value?'Твоя карточка готова.':'Придумай персонажа для другого игрока.'):'Каждый придумывает секретного персонажа.'
  if(mine.value)return voting.value?(step.value==='guess'?'Назови свою догадку вслух.':'Послушай ответы друзей.'):'Задай вопрос о себе вслух.'
  if(props.interactive&&canVote.value)return step.value==='guess'?'Подтверди, правильно ли назван персонаж.':'Послушай вопрос и выбери ответ.'
  if(props.interactive&&voted.value&&voting.value)return voters.value.some(player=>!progressCompleted.value.includes(player.id))?'Ждём остальных.':'Ответ отправлен.'
  if(myPlace.value!==null&&!voting.value)return 'Помогай остальным своими ответами.'
  return voting.value?(step.value==='guess'?'Верно ли назван персонаж?':'Послушаем, что скажут друзья.'):'Задаёт вопрос о себе.'
})
function send(action,fields={}){
  if(locked.value||!eligible.value)return
  emit('command',action,{gameId:props.state.gameId,round:props.state.round,revision:party.value.revision,...fields})
}
</script>
<template>
  <section class="who-board" :class="interactive?'who-mobile':'who-tv'">
    <header class="who-header">
      <div class="who-brand"><span class="who-mark" aria-hidden="true">?</span><h2>Кто я?</h2></div>
      <span v-if="chaos&&interactive" class="chaos-balance"  :aria-label="`Монеты: ${balance}`"><Icon name="coins" size="19"/> {{balance}}</span>
      <div class="who-round" :aria-label="'Раунд '+state.round+' из '+party.rounds"><span>Раунд {{state.round}}</span><span class="who-round-dots" aria-hidden="true"><i v-for="n in party.rounds" :key="n" :class="{passed:n<state.round,current:n===state.round}"></i></span></div>
    </header>
    <Results v-if="step==='finished'" :state="state" :players="players" :me="me" :interactive="interactive"/>
    <div v-else class="who-layout">
      <div class="who-stage">
        <Duel v-if="step==='duel'" :party="party" :player-map="playerMap" :me="me" :interactive="interactive" :locked="locked" :paused="state.paused" @command="send"/>
        <template v-else>
        <div v-if="changed" class="chaos-notice" role="status">У тебя новый персонаж! Начинай угадывать заново.</div>
        <div v-if="duelMessage" class="chaos-notice" role="status">{{duelMessage}}</div>
        <div class="who-hero" :class="{'my-turn':mine,'is-paused':state.paused,'is-assignment':step==='assign','is-timed':party.timed,'is-voting':voting}">
          <div :key="heading" class="who-hero-top" aria-live="polite">
            <span v-if="myPlace!==null" class="who-earned"><Icon name="trophy" size="15"/> {{solvedLabel(party,me.id)}}</span>
            <h1 class="who-heading">{{heading}}</h1>
          </div>
          <div v-if="step==='assign'" class="who-focus">
            <h2 v-if="interactive&&privateData?.assignTarget&&!assigned" class="who-name">{{playerMap[privateData.assignTarget]?.name}}</h2>
            <p class="who-hint">{{hint}}</p>
          </div>
          <div v-else-if="mine" class="who-focus who-own-focus">
            <p class="who-hint">{{hint}}</p>
          </div>
          <div v-else class="who-focus">
            <Avatar v-if="current&&!(interactive&&myPlace!==null&&!voting)" :value="current.avatar" class="who-main-avatar"/>
            <template v-if="interactive&&!mine&&character">
              <span class="who-character-label">{{currentName}} — это</span>
              <h2 class="who-secret">{{character}}</h2>
            </template>
            <h2 v-else-if="!mine&&current" class="who-name">{{currentName}}</h2>
            <p class="who-hint">{{hint}}</p>
          </div>
          <div v-if="party.timed" class="who-clock"><Timer :duration="party.duration" :paused="state.paused"/></div>
          <VoteProgress v-if="showProgress" :players="progressPlayers" :completed="progressCompleted"/>
        </div>
        <template v-if="interactive">
          <form v-if="step==='assign'&&eligible&&!assigned&&privateData?.assignTarget" class="who-actions" @submit.prevent="send('whoAssign',{card:card.trim()})">
            <label class="field">Секретный персонаж<input v-model="card" maxlength="60" placeholder="Например, Шрек" required :disabled="locked"></label>
            <UiButton class="who-primary" variant="primary" icon="check" type="submit" :disabled="locked||!card.trim()">Назначить</UiButton>
          </form>
          <div v-else-if="mine&&step==='ask'" class="who-actions">
            <UiButton class="who-primary" variant="primary" icon="check" :disabled="locked" @click="send('whoQuestion')">Вопрос задан</UiButton>
            <UiButton class="who-guess" icon="star" :disabled="locked" @click="send('whoGuess')">Я знаю, кто я!</UiButton>
            <UiButton v-if="canPass" class="who-pass" icon="arrow" :disabled="locked" @click="send('whoPass')">Передать ход</UiButton>
          </div>
          <div v-else-if="canVote" class="who-actions who-votes">
            <UiButton class="who-yes" icon="check" :disabled="locked||!character" @click="send('whoVote',{answer:'yes'})">Да</UiButton>
            <UiButton class="who-no" icon="close" :disabled="locked||!character" @click="send('whoVote',{answer:'no'})">Нет</UiButton>
            <UiButton class="who-unknown" :disabled="locked||!character" @click="send('whoVote',{answer:'unknown'})">Не знаю</UiButton>
          </div>
          <div v-if="canAttack" class="chaos-shop">
            <UiButton :disabled="locked||balance<60||!party.attackReplaceAvailable" @click="send('whoAttack',{ability:'replace'})"><span>Подмена</span><span class="chaos-cost" :aria-label="'60 монет'"><Icon name="coins" size="15"/> 60</span></UiButton>
            <UiButton :disabled="locked||balance<40" @click="send('whoAttack',{ability:'steal'})"><span>Кража</span><span class="chaos-cost" :aria-label="'40 монет'"><Icon name="coins" size="15"/> 40</span></UiButton>
          </div>
          <UiButton v-if="canReplaceUnknown" :disabled="locked" @click="send('whoReplaceUnknown')">Не знаю персонажа</UiButton>
          <div v-if="eligible&&step!=='assign'" class="who-secondary">
            <UiButton class="who-cards-button" icon="users" :disabled="!privateData?.characters" @click="showCards=true">Персонажи игроков <Icon name="arrow" size="17"/></UiButton>
          </div>
        </template>
        </template>
      </div>
      <Roster v-if="!interactive" :players="players" :party="party"/>
    </div>
    <Modal v-if="interactive&&showCards" title="Секретные персонажи" @close="showCards=false">
      <p class="who-card-note">Не показывай этот экран другим игрокам.</p>
      <div class="who-card-list">
        <article v-for="player in privateCharacters" :key="player.id" class="who-card-item">
          <Avatar :value="player.avatar"/><div><span>{{player.name}}<template v-if="roundPlace(party,player.id)!==null"> · {{solvedLabel(party,player.id)}}</template></span><strong>{{privateData.characters[player.id]}}</strong></div>
        </article>
      </div>
    </Modal>
  </section>
</template>
<style scoped src="./show.css"></style>
<style scoped>
.chaos-balance{display:inline-flex;align-items:center;gap:5px;color:#ffdc91;font-weight:800;white-space:nowrap;margin-left:auto}
.chaos-notice{padding:10px 12px;border:1px solid #8171b2;border-radius:12px;background:#39324f;color:#f4edff;font-size:14px}
.chaos-cost{display:inline-flex;align-items:center;gap:3px;color:#ffdc91;white-space:nowrap;font-variant-numeric:tabular-nums}
.chaos-shop{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px}
.who-tv :deep(.chaos-duel){flex:1;justify-content:center}
</style>
