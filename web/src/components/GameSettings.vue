<script setup>
import { computed, reactive, watch } from 'vue'
const props = defineProps({ state: Object, disabled: Boolean })
const emit = defineEmits(['save'])
const form = reactive({ ...props.state.settings })
const difficulty = {mixed:'Смешанная',easy:'Лёгкая',medium:'Средняя',hard:'Сложная'}
const available = computed(() => props.state.counts[form.category]?.[form.difficulty] ?? 0)
const changed = computed(() => Object.keys(form).some(key => form[key] !== props.state.settings[key]))
watch(() => JSON.stringify(props.state.settings), () => Object.assign(form, props.state.settings))
</script>
<template>
  <form class="panel space-y-4" @submit.prevent="emit('save', {...form})">
    <div class="split"><h2>Настройки игры</h2><span class="tag">{{ available }} вопросов</span></div>
    <div class="grid grid-cols-2 gap-3">
      <label class="setting">Вопросы<select v-model.number="form.rounds"><option v-for="n in [5,10,15,20,30]" :key="n" :value="n" :disabled="n > available">{{ n }}</option></select></label>
      <label class="setting">Время<select v-model.number="form.seconds"><option v-for="n in [10,15,20,30,45,60]" :key="n" :value="n">{{ n }} с</option></select></label>
    </div>
    <label class="setting">Категория<select v-model="form.category"><option v-for="(label,key) in state.categories" :key="key" :value="key">{{ label }}</option></select></label>
    <label class="setting">Сложность<select v-model="form.difficulty"><option v-for="(label,key) in difficulty" :key="key" :value="key">{{ label }}</option></select></label>
    <label v-for="item in [{key:'speedBonus',label:'Бонус за скорость'},{key:'streakBonus',label:'Бонус за серию'},{key:'automatic',label:'Автоматические раунды'}]" :key="item.key" class="split py-2"><span>{{ item.label }}</span><input v-model="form[item.key]" type="checkbox" class="h-5 w-5 accent-accent"></label>
    <p v-if="form.rounds > available" class="error">Уменьшите число вопросов или измените фильтр.</p>
    <button class="primary" :disabled="disabled || !changed || form.rounds > available">Сохранить настройки</button>
  </form>
</template>
