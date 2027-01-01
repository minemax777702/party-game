<script setup>
import { computed, inject, ref, watch } from 'vue'
import { privateGameKey } from '../../useGame.js'
import { privateKey } from '../../games.js'
import UiButton from '../../components/UiButton.vue'
import RoundTimer from '../../components/RoundTimer.vue'
import Avatar from '../../components/Avatar.vue'
const props=defineProps({state:Object,me:Object,interactive:Boolean,disabled:Boolean})
const emit=defineEmits(['command'])
const personal=inject(privateGameKey,ref(null))
const party=computed(()=>props.state.party||{})
const step=computed(()=>party.value.step)
const playerMap=computed(()=>Object.fromEntries(props.state.players.map(player=>[player.id,player])))
const name=id=>playerMap.value[id]?.name||'Игрок'
const mine=computed(()=>props.interactive&&props.me?.id===party.value.current)
const eligible=computed(()=>props.interactive&&party.value.order?.includes(props.me?.id))
const locked=computed(()=>props.disabled||props.state.paused)
const privateData=computed(()=>personal.value?.scope===privateKey(props.state,props.me?.id)?personal.value:null)
const card=ref('')
watch(()=>props.state.round,()=>{card.value=''})
const voted=computed(()=>party.value.votes?.includes(props.me?.id))
const assigned=computed(()=>party.value.assigned?.includes(props.me?.id))
function send(action,fields={}){
  if(locked.value||!eligible.value)return
  emit('command',action,{gameId:props.state.gameId,round:props.state.round,revision:party.value.revision,...fields})
}
</script>
<template>
  <section class="panel who-board">
    <div class="panel-heading">
      <div><span class="eyebrow accent-text">Кто я? · {{state.round}} / {{party.rounds}}</span><h2>{{step==='assign'?'Назначение персонажей':step==='finished'?'Итоги раунда':'Угадай себя'}}</h2></div>
      <RoundTimer v-if="party.timed" :duration="party.duration" :paused="state.paused"/>
    </div>
    <template v-if="step==='assign'">
      <p class="muted">Готовы {{party.assigned?.length||0}} из {{party.order?.length||0}}</p>
      <form v-if="eligible&&!assigned&&privateData?.assignTarget" class="who-actions" @submit.prevent="send('whoAssign',{card:card.trim()})">
        <label class="field">Придумайте персонажа для {{name(privateData.assignTarget)}}<input v-model="card" maxlength="60" placeholder="Например, Шрек" required></label>
        <UiButton variant="primary" type="submit" :disabled="locked||!card.trim()">Назначить</UiButton>
      </form>
      <p v-else class="muted">{{assigned?'Персонаж назначен. Ждём остальных.':'Ожидаем назначения персонажей.'}}</p>
    </template>
    <template v-else-if="step==='finished'">
      <p class="who-message">{{party.summary}}</p>
      <div v-for="id in party.order" :key="id" class="who-row"><strong :title="name(id)">{{name(id)}}</strong><span :title="party.characters?.[id]">{{party.characters?.[id]}}</span><small>{{party.places?.includes(id)?'Место '+(party.places.indexOf(id)+1):'Не угадал'}}</small></div>
    </template>
    <template v-else>
      <div class="who-turn">
        <Avatar :value="playerMap[party.current]?.avatar"/>
        <div><span class="eyebrow">{{mine?'Ваш ход':'Текущий ход'}}</span><h1>{{name(party.current)}}</h1></div>
      </div>
      <p class="who-message">{{state.paused?'Игра на паузе':step==='guess'?'Подтвердите догадку':step==='vote'?'Ответьте на вопрос':mine?'Задайте вопрос вслух':'Игрок задаёт вопрос о себе'}}</p>
      <p v-if="party.last" class="muted">{{party.last}}</p>
      <p class="muted">Угадали {{party.places?.length||0}} / {{party.order?.length||0}} · вопросов за ход: {{party.questionsAsked||0}}</p>
      <div v-if="mine&&step==='ask'" class="who-actions">
        <UiButton variant="primary" :disabled="locked" @click="send('whoQuestion')">Вопрос задан</UiButton>
        <UiButton icon="check" :disabled="locked" @click="send('whoGuess')">Я знаю, кто я</UiButton>
        <UiButton :disabled="locked" @click="send('whoPass')">Передать ход</UiButton>
      </div>
      <div v-else-if="eligible&&!mine&&['vote','guess'].includes(step)&&!voted" class="who-votes">
        <UiButton variant="primary" :disabled="locked||!privateData?.characters" @click="send('whoVote',{answer:'yes'})">Да</UiButton>
        <UiButton variant="danger" :disabled="locked||!privateData?.characters" @click="send('whoVote',{answer:'no'})">Нет</UiButton>
        <UiButton :disabled="locked||!privateData?.characters" @click="send('whoVote',{answer:'unknown'})">Не знаю</UiButton>
      </div>
      <p v-else-if="['vote','guess'].includes(step)" class="muted">{{voted?'Голос принят. ':''}}Ответили {{party.votes?.length||0}} / {{Math.max(0,(party.order?.length||1)-1)}}</p>
      <div v-if="interactive&&eligible" class="who-characters">
        <h3>Персонажи остальных</h3>
        <p v-if="!privateData?.characters" class="muted">Получаем секретные карточки…</p>
        <div v-for="(character,id) in privateData?.characters||{}" :key="id" class="who-row"><strong>{{name(id)}}</strong><span>{{character}}</span></div>
      </div>
      <div v-else class="who-queue">
        <div v-for="id in party.order" :key="id" class="who-row" :class="{'who-current':id===party.current}"><strong>{{name(id)}}</strong><small>{{party.places?.includes(id)?'Место '+(party.places.indexOf(id)+1):id===party.current?'Ходит':'Ожидает'}}</small></div>
      </div>
    </template>
  </section>
</template>
<style scoped>
.who-board{display:flex;flex-direction:column;gap:12px;min-width:0}
.who-turn{display:flex;align-items:center;gap:12px;padding:12px;border:1px solid var(--stroke);border-radius:14px}
.who-message{font-size:18px;font-weight:650;overflow-wrap:anywhere}
.who-actions,.who-characters,.who-queue{display:flex;flex-direction:column;gap:8px}
.who-votes{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:6px}
.who-votes :deep(button){padding:8px;font-size:13px}
.who-row{display:flex;align-items:center;justify-content:space-between;gap:8px;padding:8px 10px;background:var(--surface);border:1px solid transparent;border-radius:10px;min-width:0}
.who-row strong,.who-row span{min-width:0;overflow-wrap:anywhere}
.who-current{border-color:var(--accent)}
.television .who-board{gap:10px}
.television .who-turn h1{font-size:32px}
.television .who-message{font-size:22px}
.television .who-row{padding:5px 10px;line-height:1.15}
.television .who-queue{gap:4px}
.television .who-row strong,.television .who-row span{overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.television .who-row small{flex-shrink:0}
</style>
