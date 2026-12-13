<script setup>
import { computed } from 'vue'
const props = defineProps({ state: Object, interactive: Boolean, answered: Boolean, disabled: Boolean })
const emit = defineEmits(['answer'])
const seconds = computed(() => Math.max(0, Math.ceil(props.state.remaining / 1000)))
const letters = ['А', 'Б', 'В', 'Г']
</script>
<template>
  <section class="panel question-panel">
    <div class="split round-meta"><span class="eyebrow">Вопрос {{ state.round }} / {{ state.total }}</span><span v-if="state.phase === 'QUESTION'" class="timer" :class="{ urgent: seconds <= 5 }">{{ seconds }} с</span><span v-else class="tag">Ответы открыты</span></div>
    <div v-if="state.phase === 'QUESTION'" class="progress"><div :style="{ width: Math.min(100, state.remaining / (state.settings.seconds * 10)) + '%' }"></div></div>
    <p v-if="state.paused" class="notice">Игра на паузе</p>
    <p v-if="state.category" class="eyebrow mt-4">{{ state.categories[state.category] }}</p>
    <h1 class="question">{{ state.question }}</h1>
    <div class="answers">
      <component :is="interactive && state.phase === 'QUESTION' ? 'button' : 'div'" v-for="(option, index) in state.options" :key="index" class="answer" :class="{ correct: state.correct === index, subdued: state.phase === 'REVEAL' && state.correct !== index }" :disabled="answered || disabled || state.paused" @click="interactive && state.phase === 'QUESTION' && !answered && !disabled && !state.paused && emit('answer', index)">
        <span class="letter">{{ letters[index] }}</span><span>{{ option }}</span><span v-if="state.correct === index" class="check">✓</span>
      </component>
    </div>
    <p v-if="state.phase === 'REVEAL' && state.explanation" class="feedback">{{ state.explanation }}</p>
    <p v-if="interactive && answered && state.phase === 'QUESTION'" class="feedback" role="status">Ответ принят. Ожидаем остальных игроков.</p>
  </section>
</template>
