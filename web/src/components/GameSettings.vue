<script setup>
import { computed, reactive, watch } from 'vue'
import UiButton from './UiButton.vue'
const props = defineProps({ state: Object, disabled: Boolean })
const emit = defineEmits(['save'])
const form = reactive({ ...props.state.settings })
const difficulty = {mixed:'Смешанная',easy:'Лёгкая',medium:'Средняя',hard:'Сложная'}
const available = computed(() => props.state.counts[form.category]?.[form.difficulty] ?? 0)
const changed = computed(() => Object.keys(form).some(key => form[key] !== props.state.settings[key]))
watch(() => props.state.settings, settings => Object.assign(form, settings))
</script>
<template>
  <form class="settings-form" @submit.prevent="emit('save', {...form})">
    <div class="grid grid-cols-2 gap-3">
      <label class="field">Вопросы<select v-model.number="form.rounds"><option v-for="n in [5,10,15,20,30]" :key="n" :value="n" :disabled="n>available">{{n}}</option></select></label>
      <label class="field">Время ответа<select v-model.number="form.seconds"><option v-for="n in [10,15,20,30,45,60]" :key="n" :value="n">{{n}} с</option></select></label>
    </div>
    <label class="field">Категория<select v-model="form.category"><option v-for="(label,key) in state.categories" :key="key" :value="key">{{label}}</option></select></label>
    <label class="field">Сложность<select v-model="form.difficulty"><option v-for="(label,key) in difficulty" :key="key" :value="key">{{label}}</option></select></label>
    <div class="switch-list">
      <label v-for="item in [{key:'speedBonus',label:'Бонус за скорость'},{key:'streakBonus',label:'Бонус за серию'},{key:'automatic',label:'Автоматические раунды'}]" :key="item.key" class="switch-row"><span>{{item.label}}</span><input v-model="form[item.key]" type="checkbox" class="switch"/></label>
    </div>
    <p v-if="form.rounds>available" class="form-warning">Доступно {{available}} вопросов. Измените настройки.</p>
    <UiButton variant="primary" icon="check" type="submit" :disabled="disabled || !changed || form.rounds>available">Сохранить</UiButton>
  </form>
</template>
