<script setup>
import { reactive, computed, ref, watch } from 'vue'
import UiButton from '../../components/UiButton.vue'
import { quizDefaults } from './definition.js'
const props=defineProps({state:Object,disabled:Boolean,importPackage:Function,gameRequest:Function})
const emit=defineEmits(['save'])
const settings=reactive({...quizDefaults,...props.state.quizSettings})
const pack=computed(()=>props.state.quizSettings?.package)
const importing=ref(false),message=ref('')
watch(()=>props.state.quizSettings,value=>{if(value)Object.assign(settings,value)})
async function upload(event){
  const file=event.target.files?.[0]
  event.target.value=''
  if(!file||importing.value||!props.importPackage)return
  message.value=''
  if(!file.name.toLowerCase().endsWith('.siq')||file.size<1||file.size>24*1024*1024){
    message.value='Выберите пакет SIQ размером до 24 МБ.'
    return
  }
  importing.value=true
  try {
    const result=await props.importPackage(file)
    message.value=result?.ok?'Пакет загружен.':'Не удалось импортировать пакет.'
  } finally {importing.value=false}
}
async function builtin(){
  if(!props.gameRequest)return
  const result=await props.gameRequest('quizBuiltin')
  if(result?.ok)message.value='Выбраны встроенные вопросы.'
}
function save(){
  const {package:ignored,...payload}=settings
  emit('save',payload)
}
const groups=[
  {key:'rounds',label:'Обычные раунды',options:[1,2,3]},
  {key:'categories',label:'Темы',options:[3,4,5,6]},
  {key:'questions',label:'Вопросов в теме',options:[3,4,5]},
  {key:'answerSeconds',label:'Время ответа (секунд)',options:[10,20,30,45,60]}
]
</script>
<template>
  <form class="quiz-settings" @submit.prevent="save">
    <div class="quiz-settings-content">
      <section class="quiz-package"><strong>Пакет вопросов</strong><p>{{pack?pack.name:'Встроенные вопросы'}}</p><p v-if="pack">{{pack.rounds}} раундов · {{pack.questions}} вопросов<span v-if="pack.skipped"> · пропущено {{pack.skipped}}</span></p><label class="quiz-file">Импортировать .siq<input type="file" accept=".siq" :disabled="disabled||importing" @change="upload"></label><UiButton v-if="pack" type="button" :disabled="disabled||importing" @click="builtin">Встроенные вопросы</UiButton><small v-if="importing">Загружаем пакет…</small><small v-else-if="message">{{message}}</small></section>
      <fieldset v-for="group in groups" :key="group.key" :disabled="disabled||importing||(Boolean(pack)&&group.key!=='answerSeconds')">
        <legend>{{group.label}}</legend>
        <div class="quiz-options">
          <label v-for="option in group.options" :key="option" :class="{active:settings[group.key]===option}">
            <input v-model="settings[group.key]" type="radio" :name="group.key" :value="option">{{option}}
          </label>
        </div>
      </fieldset>
      <label class="quiz-option"><input v-model="settings.review" type="checkbox" :disabled="disabled"> Голосование за нестандартные ответы</label>
      <label class="quiz-option"><input v-model="settings.negative" type="checkbox" :disabled="disabled"> Разрешить отрицательный счёт</label>
      <label class="quiz-option"><input v-model="settings.specials" type="checkbox" :disabled="disabled"> Аукцион, кот в мешке, ва-банк, блиц и без риска</label>
      <label class="quiz-option"><input v-model="settings.final" type="checkbox" :disabled="disabled||(Boolean(pack)&&!pack.finals)"> Финальный раунд со ставками</label>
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
.quiz-package{display:grid;gap:8px;padding:12px;border:1px solid var(--stroke);border-radius:12px}.quiz-package p{margin:0;color:var(--muted);overflow-wrap:anywhere}.quiz-file{display:grid;gap:6px;color:var(--accent);font-weight:600}.quiz-file input{max-width:100%;font-size:13px;color:#ddd}.quiz-settings-save{padding:12px 16px;border-top:1px solid var(--stroke)}.quiz-settings-save>*{width:100%}
</style>
