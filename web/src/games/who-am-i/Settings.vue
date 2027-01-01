<script setup>
import { reactive } from 'vue'
import UiButton from '../../components/UiButton.vue'
const props=defineProps({state:Object,disabled:Boolean})
const emit=defineEmits(['save'])
const settings=reactive({variant:'classic',category:'all',difficulty:'normal',assignment:'automatic',turnSeconds:60,questions:0,finish:'full',rounds:1,...props.state.whoSettings})
const groups=[
  {key:'variant',title:'Режим игры',options:[
    {value:'classic',label:'Классический',description:'Угадывайте персонажей без монет и дуэлей.'},
    {value:'chaos',label:'Хаос',description:'Зарабатывайте монеты за ответы «Да» и бросайте вызов соперникам.'}
  ]},
  {key:'assignment',title:'Кто придумывает персонажей?',options:[
    {value:'automatic',label:'Игра',description:'Каждому достанется случайный персонаж.'},
    {value:'players',label:'Игроки',description:'Участники придумывают персонажей друг для друга.'}
  ]},
  {key:'difficulty',title:'Сложность',options:[
    {value:'easy',label:'Легко'},{value:'normal',label:'Обычно'},{value:'hard',label:'Сложно'}
  ]},
  {key:'turnSeconds',title:'Время на ход',options:[
    {value:30,label:'30 сек'},{value:60,label:'1 мин'},{value:90,label:'1,5 мин'},{value:0,label:'Без лимита'}
  ]},
  {key:'questions',title:'Когда передаём ход?',options:[
    {value:0,label:'После «Нет»',description:'Можно продолжать спрашивать, пока не ответят «Нет» или не закончится время.'},
    {value:1,label:'После 1 вопроса',description:'Ход передаётся после одного вопроса.'},
    {value:3,label:'До 3 вопросов',description:'Ход передаётся после третьего вопроса или первого ответа «Нет».'}
  ]},
  {key:'finish',title:'Когда заканчивается раунд?',options:[
    {value:'full',label:'Все угадают',description:'Игра продолжается, пока каждый не угадает своего персонажа.'},
    {value:'classic',label:'Останется один',description:'Раунд завершится, когда не угадает только один игрок.'},
    {value:'quick',label:'Первый угадает',description:'Раунд завершится сразу после первого правильного ответа.'}
  ]},
  {key:'rounds',title:'Сколько раундов?',options:[1,2,3,4,5].map(value=>({value,label:String(value)}))}
]
function description(group){
  return group.options.find(option=>option.value===settings[group.key])?.description
}
</script>
<template>
  <form class="settings-form who-settings" @submit.prevent="emit('save',{...settings})">
    <div class="rule-scroll">
      <p class="settings-intro">Настройте правила перед началом игры.</p>
      <template v-for="group in groups" :key="group.key">
      <fieldset class="rule-group" :disabled="disabled">
        <legend>{{group.title}}</legend>
        <div class="rule-options" :class="{'rule-options-stacked':group.key==='finish'||group.key==='questions'}">
          <label v-for="option in group.options" :key="option.value" class="rule-option" :class="{'is-active':settings[group.key]===option.value}">
            <input v-model="settings[group.key]" type="radio" :name="group.key" :value="option.value">
            <span>{{option.label}}</span>
          </label>
        </div>
        <p v-if="description(group)" class="rule-description">{{description(group)}}</p>
      </fieldset>
      <label v-if="group.key==='assignment'" class="field rule-category">
        Категория случайных персонажей
        <select v-model="settings.category" :disabled="disabled"><option value="all">Все категории</option><option value="people">Известные люди</option><option value="fiction">Персонажи кино, мультфильмов и игр</option><option value="fairy">Сказочные персонажи</option><option value="animals">Животные</option><option value="plants">Растения</option><option value="jobs">Профессии</option><option value="objects">Предметы</option></select>
        <small v-if="settings.assignment==='players'">Используется, если игрок не успеет придумать персонажа.</small>
      </label>
      </template>
    </div>
    <div class="rule-save"><UiButton variant="primary" icon="check" type="submit" :disabled="disabled">Сохранить настройки</UiButton></div>
  </form>
</template>
<style scoped>
.who-settings{display:flex;flex-direction:column;flex:1 1 auto;gap:0;min-width:0;min-height:0;overflow:hidden}
.rule-scroll{display:flex;flex-direction:column;gap:16px;flex:1 1 auto;min-height:0;min-width:0;overflow-y:auto;overflow-x:hidden;overscroll-behavior:contain;padding:16px;scroll-padding:8px}
.rule-scroll>*{flex:none}
.settings-intro,.rule-description,.rule-category small{font-size:13px;font-weight:400;line-height:1.45;color:var(--muted);margin:0}
.rule-group{display:grid;gap:8px;min-width:0;margin:0;padding:0;border:0}
.rule-group legend{padding:0 0 9px;font-size:15px;font-weight:700;color:#f4f5f7}
.rule-options{display:flex;flex-wrap:wrap;gap:6px;min-width:0}
.rule-option{position:relative;display:flex;flex:1 1 auto;min-width:0;min-height:44px;align-items:center;justify-content:center;text-align:center;padding:9px 10px;border:1px solid var(--stroke);border-radius:11px;background:#121620;color:#e5e8ef;font-size:13px;font-weight:650;cursor:pointer}
.rule-option input{position:absolute;width:1px;height:1px;opacity:0}
.rule-option:focus-within{outline:2px solid var(--accent);outline-offset:2px}
.rule-option.is-active{border-color:var(--accent);background:#c5f47718;color:var(--accent)}
.rule-options-stacked .rule-option{flex-basis:100%;justify-content:flex-start;text-align:left}
.rule-group:disabled .rule-option{opacity:.65;cursor:default}
.rule-save{flex:none;padding:10px 16px 14px;background:#1a1e29;border-top:1px solid var(--stroke)}
@media(max-height:420px){.rule-save{padding:6px 12px}.rule-scroll{padding:12px;gap:12px}}
.rule-save>*{width:100%}
</style>
