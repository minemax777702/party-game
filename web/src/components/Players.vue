<script setup>
import { computed } from 'vue'
import { rank } from '../state.js'
const props = defineProps({ players: Array, phase: String, self: String, manage: Boolean })
const emit = defineEmits(['kick'])
const avatars = ['⭐','🐱','🐶','🦊','🐼','🐸','🦉','🐙']
const ordered = computed(() => ['REVEAL', 'RESULTS'].includes(props.phase) ? rank(props.players) : props.players)
</script>
<template>
  <div class="players">
    <article v-for="(player, index) in ordered" :key="player.id" class="player" :class="{ self: player.id === self }">
      <span class="avatar" :data-color="index % 4">{{ avatars[player.avatar] || player.name.slice(0, 1).toUpperCase() }}</span>
      <span class="identity"><strong>{{ player.name }} <svg v-if="player.host" class="crown" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" role="img" aria-label="Администратор"><path d="m2 8 5 4 5-7 5 7 5-4-3 12H5L2 8Z"/><path d="M5 16h14"/></svg></strong><small v-if="player.id === self || !player.connected">{{ !player.connected ? 'Нет связи' : 'Вы' }}</small></span>
      <span v-if="phase === 'LOBBY'" class="presence" :class="{ offline: !player.connected }" :aria-label="player.connected ? 'В сети' : 'Нет связи'"></span>
      <span v-else-if="phase === 'QUESTION'" class="answer-status" :class="{ done: player.answered }">{{ player.answered ? '✓' : '…' }}</span>
      <strong v-else class="score">{{ player.score ?? 0 }}</strong>
      <button v-if="manage && !player.host" type="button" class="p-2 text-muted" :aria-label="'Исключить ' + player.name" @click="emit('kick', player.id)">✕</button>
      <small v-if="phase === 'RESULTS'" class="whitespace-nowrap">{{player.correctCount}} верно</small>
    </article>
  </div>
</template>
