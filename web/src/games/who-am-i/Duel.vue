<script setup>
import { computed } from 'vue'
import UiButton from '../../components/UiButton.vue'
import Timer from './Timer.vue'

const props=defineProps({party:Object,playerMap:Object,me:Object,interactive:Boolean,locked:Boolean,paused:Boolean})
const emit=defineEmits(['command'])
const duel=computed(()=>props.party.duel)
const id=computed(()=>props.me?.id)
const participant=computed(()=>props.interactive&&[duel.value.attacker,duel.value.defender].includes(id.value))
const task=computed(()=>participant.value?duel.value.tasks?.[id.value]:null)
const position=computed(()=>duel.value.progress?.[id.value]??0)
const balance=computed(()=>props.party.coins?.[id.value]??0)
const canDefend=computed(()=>participant.value&&id.value===duel.value.defender&&!duel.value.defense&&position.value===0)
const title=computed(()=>duel.value.kind==='math'?'Быстрый счёт':duel.value.kind==='odd'?'Найди лишнее':'Сравни числа')
const name=id=>props.playerMap[id]?.name||'Игрок'
</script>
<template>
  <section class="chaos-duel">
    <div class="chaos-duel-title">
      <span class="chaos-eyebrow">Мини-дуэль · {{duel.ability==='replace'?'Подмена':'Кража'}}</span>
      <h1>{{title}}</h1>
      <p>{{name(duel.attacker)}} против {{name(duel.defender)}}</p>
    </div>
    <Timer :duration="party.duration" :paused="paused"/>
    <div class="chaos-duel-progress">
      <div v-for="player in [duel.attacker,duel.defender]" :key="player">
        <strong>{{name(player)}}</strong>
        <span>{{duel.progress[player]}} из {{duel.total}}</span>
        <progress :max="duel.total" :value="duel.progress[player]"/>
      </div>
    </div>
    <template v-if="participant">
      <div v-if="canDefend" class="chaos-defense">
        <UiButton :disabled="locked||balance<20" @click="emit('command','whoDefend',{ability:'shield'})">Щит · 20</UiButton>
        <UiButton :disabled="locked||balance<30" @click="emit('command','whoDefend',{ability:'reflect'})">Отражение · 30</UiButton>
        <small>Щит даёт одну повторную попытку. Отражение увеличивает выигрыш или штраф.</small>
      </div>
      <div v-if="task" class="chaos-question">
        <h2>{{task.prompt}}</h2>
        <div class="chaos-options">
          <UiButton v-for="(option,index) in task.options" :key="index" :disabled="locked" @click="emit('command','whoDuelAnswer',{index:position,choice:index})">{{option}}</UiButton>
        </div>
      </div>
      <h2 v-else>Ждём соперника</h2>
    </template>
    <p v-else>Основная игра продолжится после дуэли.</p>
  </section>
</template>
<style scoped>
.chaos-duel{display:flex;flex-direction:column;align-items:center;text-align:center;gap:12px;padding:18px;border:1px solid #66558f;border-radius:22px;background:#28243d;min-width:0}
.chaos-duel-title{display:grid;gap:6px;max-width:100%;overflow-wrap:anywhere}
.chaos-eyebrow{color:#d1bfff;font-size:13px;font-weight:700}
.chaos-duel-progress,.chaos-options,.chaos-defense{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px;width:100%}
.chaos-duel-progress>div{display:grid;gap:4px;min-width:0;overflow-wrap:anywhere;color:#d4cdea}
.chaos-duel-progress progress{width:100%;accent-color:#b4a1ff}
.chaos-question{width:100%;display:grid;gap:10px}
.chaos-options :deep(.ui-button){font-size:24px;min-height:56px}
.chaos-defense small{grid-column:1/-1}
</style>
