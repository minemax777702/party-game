<script setup>
import { reactive } from 'vue'
import UiButton from '../../components/UiButton.vue'
const props=defineProps({state:Object,disabled:Boolean})
const emit=defineEmits(['save'])
const settings=reactive({category:'all',difficulty:'normal',assignment:'automatic',turnSeconds:60,questions:0,finish:'full',rounds:1,...props.state.whoSettings})
</script>
<template>
  <form class="settings-form" @submit.prevent="emit('save',{...settings})">
    <label class="field">Категория<select v-model="settings.category"><option value="all">Все категории</option><option value="people">Известные люди</option><option value="fiction">Персонажи</option><option value="animals">Животные</option><option value="jobs">Профессии</option><option value="objects">Предметы</option></select></label>
    <label class="field">Сложность<select v-model="settings.difficulty"><option value="easy">Лёгкая</option><option value="normal">Обычная</option><option value="hard">Сложная</option></select></label>
    <label class="field">Персонажи<select v-model="settings.assignment"><option value="automatic">Случайные</option><option value="players">Придумывают игроки</option></select></label>
    <label class="field">Время хода<select v-model.number="settings.turnSeconds"><option :value="30">30 секунд</option><option :value="60">60 секунд</option><option :value="90">90 секунд</option><option :value="0">Без ограничений</option></select></label>
    <label class="field">Вопросов за ход<select v-model.number="settings.questions"><option :value="0">До ответа «Нет»</option><option :value="1">Один</option><option :value="3">Три</option></select></label>
    <label class="field">Завершение<select v-model="settings.finish"><option value="full">Все угадали</option><option value="classic">Все, кроме последнего</option><option value="quick">Первый угадавший</option></select></label>
    <label class="field">Количество раундов<select v-model.number="settings.rounds"><option v-for="round in 5" :key="round" :value="round">{{round}}</option></select></label>
    <UiButton variant="primary" icon="check" type="submit" :disabled="disabled">Сохранить</UiButton>
  </form>
</template>
