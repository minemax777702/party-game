<script setup>
import { computed, inject } from 'vue'
import { gameClockKey } from '../useGame.js'
import Icon from './Icon.vue'
defineProps({state:Object})
const remaining=inject(gameClockKey)
const seconds=computed(()=>Math.ceil(remaining.value/1000))
</script>
<template>
  <section class="panel countdown-panel">
    <span class="eyebrow">Раунд {{state.round}} / {{state.total}}</span>
    <div class="countdown-dial"><Icon v-if="state.paused" name="pause" size="60"/><strong v-else>{{seconds || '·'}}</strong></div>
    <h1>{{state.paused?'Игра на паузе':'Приготовьтесь'}}</h1>
    <p class="muted">Следующий вопрос</p>
  </section>
</template>
