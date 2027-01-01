<script setup>
import { computed } from 'vue'
import UiButton from '../../components/UiButton.vue'
import Icon from '../../components/Icon.vue'
import Timer from './Timer.vue'

const props=defineProps({party:Object,playerMap:Object,me:Object,interactive:Boolean,locked:Boolean,paused:Boolean})
const emit=defineEmits(['command'])
const duel=computed(()=>props.party.duel)
const id=computed(()=>props.me?.id)
const participant=computed(()=>props.interactive&&[duel.value.attacker,duel.value.defender].includes(id.value))
const task=computed(()=>participant.value?duel.value.tasks?.[id.value]:null)
const position=computed(()=>duel.value.progress?.[id.value]??0)
const balance=computed(()=>props.party.coins?.[id.value]??0)
const choosing=computed(()=>!duel.value.defense)
const canDefend=computed(()=>participant.value&&id.value===duel.value.defender&&choosing.value)
const used=computed(()=>props.party.usedDefenses?.[id.value]||[])
const activeDefense=computed(()=>duel.value.defense==='shield'?'Щит активирован':duel.value.defense==='reflect'?'Отражение активировано':'Без защиты')
const defenseHint=computed(()=>duel.value.defense==='shield'?'Щит поглотит атаку при поражении.':duel.value.defense==='reflect'?'Если защитник победит, атака вернётся инициатору.':'Победа защитника отменит атаку.')
const title=computed(()=>duel.value.kind==='math'?'Быстрый счёт':duel.value.kind==='odd'?'Найди лишнее':'Сравни числа')
const name=id=>props.playerMap[id]?.name||'Игрок'
</script>
<template>
  <section class="chaos-duel">
    <div class="chaos-duel-title">
      <span class="chaos-eyebrow">Мини-дуэль · {{duel.ability==='replace'?'Подмена':'Кража'}}</span>
      <h1>{{choosing?'Выбор защиты':title}}</h1>
      <p>{{name(duel.attacker)}} против {{name(duel.defender)}}</p>
    </div>
    <Timer :duration="party.duration" :paused="paused"/>
    <template v-if="choosing">
      <div v-if="canDefend" class="chaos-defense">
        <UiButton :disabled="locked||balance<35||used.includes('shield')" @click="emit('command','whoDefend',{ability:'shield'})"><span>Щит</span><span class="chaos-cost" :aria-label="'35 монет'"><Icon name="coins" size="15"/> 35</span></UiButton>
        <UiButton :disabled="locked||balance<30||used.includes('reflect')" @click="emit('command','whoDefend',{ability:'reflect'})"><span>Отражение</span><span class="chaos-cost" :aria-label="'30 монет'"><Icon name="coins" size="15"/> 30</span></UiButton>
        <small>Щит блокирует атаку даже при поражении. Отражение возвращает атаку при победе. Каждую защиту можно использовать один раз за раунд.</small>
        <UiButton class="chaos-no-defense" :disabled="locked" @click="emit('command','whoDefend',{ability:'none'})">Без защиты</UiButton>
      </div>
      <p v-else>{{name(duel.defender)}} выбирает защиту</p>
    </template>
    <template v-else>
      <div v-if="duel.defense!=='none'" class="chaos-active-defense" role="status"><strong>{{activeDefense}}</strong><small>{{defenseHint}}</small></div>
    <div class="chaos-duel-progress">
      <div v-for="player in [duel.attacker,duel.defender]" :key="player">
        <strong>{{name(player)}}</strong>
        <span>{{duel.progress[player]}} из {{duel.total}}</span>
        <progress :max="duel.total" :value="duel.progress[player]"/>
      </div>
    </div>
    <template v-if="participant">
      <div v-if="task" class="chaos-question">
        <h2>{{task.prompt}}</h2>
        <div class="chaos-options">
          <UiButton v-for="(option,index) in task.options" :key="index" :disabled="locked" @click="emit('command','whoDuelAnswer',{index:position,choice:index})">{{option}}</UiButton>
        </div>
      </div>
      <h2 v-else>Ждём соперника</h2>
    </template>
    <p v-else>Основная игра продолжится после дуэли.</p>
    </template>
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
.chaos-cost{display:inline-flex;align-items:center;gap:3px;color:#ffdc91;white-space:nowrap;font-variant-numeric:tabular-nums}
.chaos-defense small,.chaos-no-defense{grid-column:1/-1}
.chaos-active-defense{display:grid;gap:4px;padding:10px 14px;border:1px solid #b4a1ff;border-radius:12px;background:#39324f;color:#f4edff;animation:defense-appear .25s ease-out}
.chaos-active-defense small{color:#d4cdea}
@keyframes defense-appear{from{opacity:0;transform:scale(.97)}to{opacity:1;transform:scale(1)}}
@media(prefers-reduced-motion:reduce){.chaos-active-defense{animation:none}}
</style>
