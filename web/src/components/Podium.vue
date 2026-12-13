<script setup>
import { computed } from 'vue'
import { rank } from '../state.js'
const props = defineProps({ players: Array })
const ranked = computed(() => rank(props.players.filter(p => p.participating)))
const winners = computed(() => ranked.value.slice(0,3))
const fastest = computed(() => ranked.value.filter(p => p.fastest != null).sort((a,b) => a.fastest-b.fastest)[0])
const streak = computed(() => [...ranked.value].sort((a,b) => b.bestStreak-a.bestStreak)[0])
</script>
<template>
  <section class="panel">
    <h2 class="text-center">Победители</h2>
    <div class="mt-6 grid grid-cols-3 items-end gap-3">
      <article v-for="p in winners" :key="p.id" class="podium-card" :class="{winner:p.rank===1}">
        <span class="text-3xl font-black">{{ p.rank }}</span><strong class="break-words">{{ p.name }}</strong><span class="tabular-nums">{{ p.score }} очков</span>
      </article>
    </div>
    <div class="mt-5 grid gap-2 text-sm text-muted">
      <p v-if="fastest">Самый быстрый правильный ответ: {{ fastest.name }} · {{ (fastest.fastest / 1000).toFixed(2) }} с</p>
      <p v-if="streak && streak.bestStreak > 0">Лучшая серия: {{ streak.name }} · {{ streak.bestStreak }}</p>
    </div>
  </section>
</template>
