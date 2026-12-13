<script setup>
import { computed, inject } from 'vue'
import { gameClockKey } from '../useGame.js'
import Icon from './Icon.vue'
const props = defineProps({ duration: Number, paused: Boolean, reveal: Boolean })
const remaining = inject(gameClockKey)
const seconds = computed(() => Math.ceil((remaining.value || 0) / 1000))
const progress = computed(() => Math.min(1, Math.max(0, (remaining.value || 0) / Math.max(1, props.duration * 1000))))
</script>
<template>
  <div class="timer-block" :class="{urgent:seconds<=5 && !reveal}">
    <div class="timer-label"><Icon :name="paused?'pause':'timer'" size="18"/><strong>{{ seconds }}</strong><span>с</span></div>
    <div class="timer-track" role="progressbar" :aria-valuenow="Math.round(progress*100)" aria-valuemin="0" aria-valuemax="100">
      <div class="timer-fill" :style="{transform:'scaleX('+progress+')'}"></div>
    </div>
  </div>
</template>
