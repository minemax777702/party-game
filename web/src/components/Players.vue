<script setup>
import { computed } from 'vue'
import { rank } from '../state.js'
import Icon from './Icon.vue'
import Avatar from './Avatar.vue'
import UiButton from './UiButton.vue'

const props = defineProps({ players: {type:Array,default:()=>[]}, phase: String, self: String, manage: Boolean })
const emit = defineEmits(['kick'])
const ranked = computed(() => ['REVEAL','RESULTS','PARTY_SCORE'].includes(props.phase))
const ordered = computed(() => ranked.value ? rank(props.players) : props.players)
</script>
<template>
  <div class="players">
    <article v-for="player in ordered" :key="player.id" class="player"
      :class="{ 'player-self': player.id === self }">
      <span v-if="ranked" class="player-rank">{{ player.rank }}</span>
      <Avatar :value="player.avatar" :name="player.name"/>
      <div class="player-identity">
        <div class="player-name"><span>{{ player.name }}</span><span v-if="player.host" class="crown" role="img" aria-label="Администратор" title="Администратор"><Icon name="crown" size="17"/></span></div>
        <small v-if="phase==='PARTY_SCORE'&&player.partyResult" class="player-subtitle">{{player.partyResult.message}}</small>
        <small v-else-if="!player.connected || player.id === self" class="player-subtitle">{{ !player.connected ? 'Нет связи' : 'Вы' }}</small>
      </div>
      <span v-if="phase === 'LOBBY' || phase === 'COUNTDOWN'" class="presence" :class="{offline:!player.connected}" :aria-label="player.connected?'В сети':'Нет связи'"></span>
      <span v-else-if="phase === 'QUESTION'" class="answer-status" :class="{done:player.answered}" :aria-label="player.answered?'Ответил':'Ожидает'"><Icon :name="player.answered?'check':'timer'" size="19"/></span>
      <template v-else>
        <div class="player-points"><strong>{{ player.score ?? 0 }}</strong><small v-if="phase==='PARTY_SCORE'&&player.partyResult">{{player.partyResult.points>0?'+':''}}{{player.partyResult.points}}</small></div>
      </template>
      <UiButton v-if="manage && !player.host" variant="icon" icon="close" :label="'Исключить '+player.name" @click="emit('kick',player.id)"/>
    </article>
    <p v-if="!players.length" class="empty-state">Пока нет игроков</p>
  </div>
</template>

<style scoped>
.answer-status{color:var(--muted);display:grid;place-items:center;width:28px;height:28px;flex:none}
.answer-status.done{color:var(--pending)}
</style>
