<script setup>
import {computed,inject,ref,watch} from 'vue'
import {privateGameKey} from '../useGame.js'
import {privateKey} from '../games.js'
import RoundTimer from './RoundTimer.vue'
import UiButton from './UiButton.vue'
import Icon from './Icon.vue'
const props=defineProps({state:Object,me:Object,interactive:Boolean,disabled:Boolean})
const emit=defineEmits(['command'])
const personal=inject(privateGameKey,null)
const stage=computed(()=>props.state.party.stage)
const setup=computed(()=>stage.value==='FLEET_SETUP')
const players=computed(()=>props.state.players.filter(p=>p.participating))
const enemy=computed(()=>players.value.find(p=>p.id!==props.me?.id))
const ownData=computed(()=>personal?.value?.scope===privateKey(props.state,props.me?.id)?personal.value:null)
const saved=computed(()=>ownData.value?.fleet||[])
const draft=ref([])
const vertical=ref(false)
const lengths=[4,3,3,2,2,2,1,1,1,1]
const remainingShips=computed(()=>{
  const left=[...lengths]
  for(const ship of draft.value){const index=left.indexOf(ship.length);if(index>=0)left.splice(index,1)}
  return left
})
const occupied=computed(()=>new Set(draft.value.flat()))
const ready=computed(()=>props.interactive&&props.me?.participating&&!props.disabled&&!props.state.paused&&!!ownData.value)
const canPlace=computed(()=>ready.value&&setup.value&&!props.me.answered)
const canShoot=computed(()=>ready.value&&!setup.value&&stage.value==='FLEET_FIRE'&&props.state.party.turn===props.me.id)
const turnName=computed(()=>players.value.find(p=>p.id===props.state.party.turn)?.name||'')
const dirty=computed(()=>JSON.stringify(draft.value)!==JSON.stringify(saved.value))
watch([()=>props.state.gameId,setup],()=>{draft.value=[];vertical.value=false},{immediate:true})
watch(saved,value=>{if(setup.value)draft.value=value.map(ship=>[...ship])},{immediate:true})
function action(name,fields={}){emit('command',name,{gameId:props.state.gameId,round:props.state.round,...fields})}
function edit(cell){
  if(!canPlace.value)return
  const existing=draft.value.findIndex(ship=>ship.includes(cell))
  if(existing>=0){draft.value=draft.value.filter((_,index)=>index!==existing);return}
  const length=remainingShips.value[0]
  if(!length)return
  const x=cell%10,y=Math.floor(cell/10)
  if(vertical.value?y+length>10:x+length>10)return
  const ship=Array.from({length},(_,index)=>cell+index*(vertical.value?10:1))
  if(ship.some(part=>[...occupied.value].some(other=>Math.abs(part%10-other%10)<=1&&Math.abs(Math.floor(part/10)-Math.floor(other/10))<=1)))return
  draft.value=[...draft.value,ship]
}
function marks(player){
  const publicMarks=props.state.party.fleets?.[player?.id]||Array(100).fill('unknown')
  if(!props.interactive||player?.id!==props.me?.id)return publicMarks
  const cells=new Set((setup.value?draft.value:saved.value).flat())
  return publicMarks.map((mark,index)=>mark==='unknown'&&cells.has(index)?'ship':mark)
}
function select(player,cell){
  if(setup.value&&player.id===props.me?.id){edit(cell);return}
  if(canShoot.value&&player.id===enemy.value?.id&&marks(player)[cell]==='unknown')action('shootFleet',{cell})
}
const boards=computed(()=>props.interactive?[enemy.value,players.value.find(p=>p.id===props.me?.id)].filter(p=>p&&(!setup.value||p.id===props.me?.id)):players.value)
const coordinates='АБВГДЕЖЗИК'
const descriptions={unknown:'Неизвестно',ship:'Корабль',hit:'Попадание',sunk:'Потоплен',miss:'Мимо',clear:'Пусто'}
</script>
<template>
  <section class="panel fleet-board" :class="'party-'+stage.toLowerCase()">
    <div class="question-meta"><div class="question-context"><span class="eyebrow">Морской бой</span><span class="category">{{setup?'Подготовка флота':'Выстрел '+state.round}}</span></div><RoundTimer v-if="stage!=='RESULTS'" :duration="setup?120:state.fleetSeconds||30" :paused="state.paused"/></div>
    <h1 class="fleet-title">{{stage==='RESULTS'?state.party.summary:setup?'Расставьте корабли':interactive&&canShoot?'Ваш ход': 'Ход: '+turnName}}</h1>
    <template v-if="setup&&interactive">
      <p v-if="!ownData" class="muted">Загрузка флота…</p>
      <p v-else-if="me.answered" class="question-feedback waiting">Флот готов. Ожидаем соперника.</p>
      <template v-else>
        <div class="fleet-tools"><UiButton icon="arrow" :disabled="!canPlace" @click="vertical=!vertical">{{vertical?'Вертикально':'Горизонтально'}}</UiButton><UiButton :disabled="!canPlace" @click="action('randomizeFleet')">Авторасстановка</UiButton></div>
        <p class="muted text-sm">Следующий: {{remainingShips[0]||'—'}} клетки · {{draft.length}} / 10 кораблей. Нажмите на корабль, чтобы убрать его.</p>
      </template>
    </template>
    <div v-if="setup&&!interactive" class="fleet-wait"><Icon name="flag" size="48"/><strong>Игроки готовят флот</strong><span>{{players.filter(p=>p.answered).length}} / 2 готовы</span></div>
    <div v-else class="fleet-grids">
      <div v-for="player in boards" :key="player.id" class="fleet-grid-panel">
        <div class="panel-heading"><h2>{{interactive?(player.id===me?.id?'Ваш флот':'Поле соперника'):player.name}}</h2><span v-if="!setup" class="tag">{{state.party.shipsLeft?.[player.id]??10}} кораблей</span></div>
        <div class="fleet-grid">
          <span></span><span v-for="letter in coordinates" :key="letter" class="fleet-coordinate">{{letter}}</span>
          <template v-for="row in 10" :key="row"><span class="fleet-coordinate">{{row}}</span>
            <component :is="interactive?'button':'div'" v-for="column in 10" :key="column" class="fleet-cell" :class="[marks(player)[(row-1)*10+column-1],{latest:state.party.lastTarget===player.id&&state.party.lastShot===(row-1)*10+column-1}]" :disabled="interactive&&!(setup?canPlace:canShoot&&player.id===enemy?.id&&marks(player)[(row-1)*10+column-1]==='unknown')" :aria-label="coordinates[column-1]+row+' · '+descriptions[marks(player)[(row-1)*10+column-1]]" @click="select(player,(row-1)*10+column-1)"><span v-if="['hit','sunk'].includes(marks(player)[(row-1)*10+column-1])">×</span><span v-else-if="['miss','clear'].includes(marks(player)[(row-1)*10+column-1])">·</span></component>
          </template>
        </div>
      </div>
    </div>
    <div v-if="setup&&interactive&&!me.answered" class="fleet-tools"><UiButton :disabled="!canPlace" @click="draft=[]">Очистить</UiButton><UiButton v-if="dirty" variant="primary" icon="check" :disabled="!canPlace" @click="action('arrangeFleet',{ships:draft})">Сохранить</UiButton><UiButton v-else variant="primary" icon="check" :disabled="!canPlace||remainingShips.length>0" @click="action('readyFleet')">Готов</UiButton></div>
    <p v-if="!setup&&state.party.summary" class="fleet-message" aria-live="polite">{{state.party.summary}}</p>
  </section>
</template>
