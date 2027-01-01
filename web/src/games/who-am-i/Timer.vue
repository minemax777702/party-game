<script setup>
import { computed, inject, ref } from 'vue'
import { gameClockKey } from '../../useGame.js'
import Icon from '../../components/Icon.vue'
const props=defineProps({duration:Number,paused:Boolean})
const remaining=inject(gameClockKey,ref(0))
const seconds=computed(()=>Math.ceil(Math.max(0,remaining.value)/1000))
const progress=computed(()=>Math.min(1,Math.max(0,remaining.value/Math.max(1,props.duration*1000))))
</script>
<template>
  <div class="who-timer" :class="{urgent:seconds<=5&&!paused}" role="timer" :aria-label="paused?'Пауза':seconds+' секунд'">
    <svg class="who-timer-ring" viewBox="0 0 120 120" aria-hidden="true">
      <circle class="who-timer-track" cx="60" cy="60" r="53"/>
      <circle class="who-timer-progress" cx="60" cy="60" r="53" :stroke-dasharray="2*Math.PI*53" :stroke-dashoffset="2*Math.PI*53*(1-progress)"/>
    </svg>
    <div class="who-timer-value">
      <Icon v-if="paused" name="pause" size="28"/>
      <strong v-else>{{seconds}}</strong>
      <span>{{paused?'Пауза':'сек'}}</span>
    </div>
  </div>
</template>
<style scoped>
.who-timer{position:relative;width:112px;height:112px;flex:none;color:#c1b5ff}
.who-timer.urgent{color:#ffb6a7}
.who-timer-ring{position:absolute;inset:0;width:100%;height:100%;transform:rotate(-90deg);fill:none;stroke-width:6}
.who-timer-value :deep(.app-icon){width:28px;height:28px;flex:none;transform:none;stroke-width:1.8}
.who-timer-track{stroke:#3e3a58}
.who-timer-progress{stroke:currentColor;stroke-linecap:round;transition:stroke-dashoffset .1s linear}
.who-timer-value{position:absolute;inset:0;display:flex;flex-direction:column;align-items:center;justify-content:center}
.who-timer-value strong{font-size:36px;font-weight:800;line-height:1;font-variant-numeric:tabular-nums;letter-spacing:-.05em}
.who-timer-value span{font-size:12px;margin-top:3px;color:#c5c1dc}
</style>
