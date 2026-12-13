<script setup>
defineProps({state:Object})
</script>
<template>
  <section class="panel text-center py-12"><p class="eyebrow">Раунд {{ state.round }} / {{ state.total }}</p><h1 class="mt-6">{{ state.paused ? 'Пауза' : 'Приготовьтесь' }}</h1><div class="countdown-number" aria-live="polite">{{ Math.ceil(state.remaining / 1000) }}</div></section>
</template>
