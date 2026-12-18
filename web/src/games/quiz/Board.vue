<script setup>
import { computed, ref, watch } from 'vue'
import Icon from '../../components/Icon.vue'
import RoundTimer from '../../components/RoundTimer.vue'
const props = defineProps({ state:Object, interactive:Boolean, answered:Boolean, disabled:Boolean, result:Object })
const emit = defineEmits(['answer'])
const selected = ref(null)
const letters = ['А','Б','В','Г']
const revealing = computed(() => props.state.phase==='REVEAL')
watch([() => props.state.gameId,() => props.state.round], () => { selected.value = null })
function choose(index) {
  if (!props.interactive || props.answered || props.disabled || props.state.paused || revealing.value) return
  selected.value = index
  emit('answer',index)
}
</script>
<template>
  <section class="panel question-panel">
    <div class="question-meta">
      <div class="question-context"><span class="eyebrow">Вопрос {{ state.round }} / {{ state.total }}</span><span class="category">{{ state.categories[state.category] || 'Викторина' }}</span></div>
      <RoundTimer v-if="!revealing || state.settings.automatic" :duration="revealing?7:state.settings.seconds" :paused="state.paused" :reveal="revealing"/>
      <span v-else class="tag">Ответ открыт</span>
    </div>
    <h1 class="question-text">{{ state.question }}</h1>
    <div class="answers">
      <component :is="interactive?'button':'div'" v-for="(option,index) in state.options" :key="index"
        class="answer" :class="{correct:revealing && state.correct===index, incorrect:revealing && result?.option===index && !result.correct, selected:!revealing && answered && selected===index, subdued:revealing && state.correct!==index && result?.option!==index}"
        :type="interactive?'button':undefined" :disabled="interactive && (answered || disabled || state.paused || revealing)" @click="choose(index)">
        <span class="letter">{{ letters[index] }}</span><span class="answer-text">{{option}}</span>
        <span class="answer-marker"><Icon v-if="revealing && state.correct===index" name="check" size="22"/><Icon v-else-if="revealing && result?.option===index" name="close" size="22"/><Icon v-else-if="!revealing && answered && selected===index" name="timer" size="22"/></span>
      </component>
    </div>
    <div class="question-feedback" :class="{positive:revealing, waiting:!revealing && interactive && answered && !state.paused}">
      <template v-if="state.paused"><Icon name="pause"/><span>Игра на паузе</span></template>
      <template v-else-if="revealing"><Icon name="info"/><span>{{state.explanation || 'Правильный ответ отмечен'}}</span></template>
      <template v-else-if="interactive && answered"><Icon name="timer"/><span>Ответ принят. Ожидаем результатов.</span></template>
      <template v-else><span>{{interactive?'Выберите один вариант':'Игроки отвечают на смартфонах'}}</span></template>
    </div>
  </section>
</template>

<style scoped src="./styles.css"></style>
