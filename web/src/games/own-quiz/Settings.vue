<script setup>
import { reactive } from 'vue'
import UiButton from '../../components/UiButton.vue'
import { quizDefaults } from './definition.js'
const props=defineProps({state:Object,disabled:Boolean})
const emit=defineEmits(['save'])
const settings=reactive({...quizDefaults,...props.state.quizSettings})
const groups=[
  {key:'rounds',label:'Обычные раунды',options:[1,2,3]},
  {key:'categories',label:'Темы',options:[3,4,5,6]},
  {key:'questions',label:'Вопросов в теме',options:[3,4,5]},
  {key:'answerSeconds',label:'Время ответа (секунд)',options:[10,20,30,45,60]}
]
</script>
<template>
  <form class="quiz-settings" @submit.prevent="emit('save',{...settings})">
    <div class="quiz-settings-content">
      <fieldset v-for="group in groups" :key="group.key" :disabled="disabled">
        <legend>{{group.label}}</legend>
        <div class="quiz-options">
          <label v-for="option in group.options" :key="option" :class="{active:settings[group.key]===option}">
            <input v-model="settings[group.key]" type="radio" :name="group.key" :value="option">{{option}}
          </label>
        </div>
      </fieldset>
      <label class="quiz-option"><input v-model="settings.negative" type="checkbox" :disabled="disabled"> Разрешить отрицательный счёт</label>
      <label class="quiz-option"><input v-model="settings.specials" type="checkbox" :disabled="disabled"> Аукцион, кот в мешке, ва-банк и блиц</label>
      <label class="quiz-option"><input v-model="settings.final" type="checkbox" :disabled="disabled"> Финальный раунд со ставками</label>
    </div>
    <div class="quiz-settings-save"><UiButton type="submit" variant="primary" :disabled="disabled">Сохранить настройки</UiButton></div>
  </form>
</template>
<style scoped>
.quiz-settings{display:flex;flex-direction:column;min-height:0;gap:0}
.quiz-settings-content{display:grid;gap:18px;padding:16px;overflow:auto;min-height:0}
fieldset{border:0;margin:0;padding:0;min-width:0}legend{font-weight:700;margin-bottom:8px}
.quiz-options{display:flex;gap:8px;flex-wrap:wrap}
.quiz-options label{position:relative;flex:1;min-width:42px;padding:12px 8px;text-align:center;border:1px solid var(--stroke);border-radius:10px;background:var(--panel)}
.quiz-options input{position:absolute;opacity:0}.quiz-options label.active{border-color:var(--accent);color:var(--accent)}
.quiz-options label:focus-within{outline:2px solid var(--accent)}
.quiz-option{display:flex;align-items:center;gap:10px;line-height:1.4}
.quiz-settings-save{padding:12px 16px;border-top:1px solid var(--stroke)}.quiz-settings-save>*{width:100%}
</style>
