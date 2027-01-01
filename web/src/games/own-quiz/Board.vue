<script setup>
import { computed, inject, ref, watch } from 'vue'
import { gameClockKey } from '../../useGame.js'
import UiButton from '../../components/UiButton.vue'
import Avatar from '../../components/Avatar.vue'
import Icon from '../../components/Icon.vue'
import { rank } from '../../state.js'
const props=defineProps({state:Object,me:Object,interactive:Boolean,disabled:Boolean})
const emit=defineEmits(['command'])
const party=computed(()=>props.state.party||{})
const step=computed(()=>party.value.step)
const players=computed(()=>props.state.players.filter(player=>player.participating))
const byId=computed(()=>Object.fromEntries(players.value.map(player=>[player.id,player])))
const myId=computed(()=>props.me?.id)
const chooser=computed(()=>party.value.chooser===myId.value)
const respondent=computed(()=>party.value.respondent===myId.value)
const participating=computed(()=>Boolean(byId.value[myId.value]))
const locked=computed(()=>props.disabled||props.state.paused||!participating.value)
const remaining=inject(gameClockKey,ref(0))
const seconds=computed(()=>Math.ceil(remaining.value/1000))
const rows=computed(()=>(party.value.themes||[]).map((theme,index)=>({theme,cells:(party.value.cells||[]).filter(cell=>cell.theme===index)})))
const columns=computed(()=>Math.max(1,...rows.value.map(row=>row.cells.length)))
const names={auction:'Аукцион',cat:'Кот в мешке',allin:'Ва-банк',blitz:'Блиц',norisk:'Без риска',stakeall:'Ставки для всех',gift:'Подарок',normal:'Вопрос'}
const kind=computed(()=>names[party.value.kind]||'Вопрос')
const answer=ref(''),stake=ref(0)
const submitted=computed(()=>party.value.submitted?.includes(myId.value))
const eligible=computed(()=>party.value.eligible?.includes(myId.value))
const maxStake=computed(()=>party.value.maxStakes?.[myId.value]??0)
const minStake=computed(()=>step.value==='auction'?party.value.value:0)
const canStake=computed(()=>Number.isInteger(stake.value)&&(stake.value===0||(stake.value>=minStake.value&&stake.value<=maxStake.value)))
const standings=computed(()=>rank(players.value))
const title=computed(()=>{
  if(props.state.paused)return 'Пауза'
  switch(step.value){
    case 'board':return chooser.value&&props.interactive?'Выбери вопрос':(byId.value[party.value.chooser]?.name||'Игрок')+' выбирает вопрос'
    case 'reading':return 'Внимание, вопрос'
    case 'buzz':return 'Кто знает ответ?'
    case 'answer':return respondent.value&&props.interactive?'Твой ответ':(byId.value[party.value.respondent]?.name||'Игрок')+' отвечает'
    case 'review':return 'Засчитать ответ?'
    case 'auction':return 'Аукцион'
    case 'cat':return 'Кот в мешке'
    case 'finalThemes':return 'Финал: выберите тему'
    case 'allStake':return 'Все делают ставки'
    case 'allAnswer':return 'Каждый отвечает'
    case 'finalStake':return 'Финал: сделайте ставки'
    case 'finalAnswer':return 'Финальный вопрос'
    case 'reveal':return party.value.last||'Ответ'
    case 'finished':return 'Игра завершена'
    default:return 'Своя игра'
  }
})
watch(()=>[props.state.gameId,props.state.round,party.value.revision],()=>{answer.value='';stake.value=0})
function mediaUrl(media){return '/game-media/own-quiz/'+media.id}
const visibleMedia=computed(()=>step.value==='reveal'?party.value.answerMedia||[]:party.value.media||[])
function send(action,fields={}){
  if(locked.value)return
  emit('command',action,{gameId:props.state.gameId,round:props.state.round,revision:party.value.revision,...fields})
}
function submitAnswer(action){
  const text=answer.value.trim()
  if(text)send(action,{text})
}
</script>
<template>
  <section class="quiz-board" :class="interactive?'quiz-mobile':'quiz-tv'">
    <header class="quiz-header">
      <div class="quiz-brand"><Icon name="star" size="24"/><strong>Своя игра</strong></div>
      <span>{{party.final?'Финал':'Раунд '+state.round+' / '+(party.rounds||state.total)}}</span>
      <span v-if="party.timed" class="quiz-timer" :class="{urgent:seconds<=5&&!state.paused}"><Icon :name="state.paused?'pause':'timer'" size="19"/>{{state.paused?'Пауза':seconds+' с'}}</span>
    </header>
    <div v-if="step==='finished'" class="quiz-stage quiz-results">
      <Icon name="trophy" size="52"/><h1>Игра завершена</h1>
      <div v-for="player in standings" :key="player.id" class="quiz-result"><strong>{{player.rank}}.</strong><Avatar :value="player.avatar"/><span>{{player.name}}</span><b>{{player.score}}</b></div>
    </div>
    <template v-else>
      <div v-if="step==='board'" class="quiz-field">
        <h1>{{title}}</h1>
        <div v-for="row in rows" :key="row.theme" class="quiz-row" :style="{'--columns':columns}">
          <strong>{{row.theme}}</strong>
          <div class="quiz-cells">
            <button v-for="cell in row.cells" :key="cell.index" type="button" class="quiz-cell" :class="{used:cell.used}"
              :disabled="cell.used||!interactive||!chooser||locked" @click="send('quizSelect',{value:cell.index})"
              :aria-label="row.theme+', '+cell.cost+' очков'">{{cell.used?'—':cell.cost}}</button>
          </div>
        </div>
      </div>
      <div v-else class="quiz-stage" aria-live="polite">
        <span v-if="party.selected>=0" class="quiz-tag">{{kind}} · {{party.value}} очков<span v-if="party.kind==='blitz'"> · {{party.part}} / 3</span></span>
        <h1>{{title}}</h1>
        <p v-if="party.finalTheme" class="quiz-tag">{{party.finalTheme}}</p>
        <p v-if="party.question" class="quiz-question">{{party.question}}</p>
        <div v-if="visibleMedia.length&&!interactive" :key="state.gameId+':'+state.round+':'+party.selected+':'+party.part+':'+(step==='reveal')" class="quiz-media">
          <template v-for="media in visibleMedia" :key="media.id">
            <img v-if="media.mime.startsWith('image/')" :src="mediaUrl(media)" alt="Иллюстрация к вопросу">
            <audio v-else-if="media.mime.startsWith('audio/')" :src="mediaUrl(media)" controls autoplay preload="metadata"/>
            <video v-else :src="mediaUrl(media)" controls autoplay playsinline preload="metadata"/>
          </template>
        </div>
        <p v-else-if="visibleMedia.length&&interactive" class="quiz-hint">Мультимедиа на телевизоре</p>
        <template v-if="step==='finalThemes'">
          <p class="quiz-hint">{{byId[party.finalChooser]?.name}} исключает тему. Последняя останется в финале.</p>
          <div class="quiz-targets"><UiButton v-for="(theme,index) in party.finalThemes" :key="index" :disabled="!interactive||locked||party.finalChooser!==myId" @click="send('quizRemoveTheme',{value:index})">{{theme}}</UiButton></div>
        </template>
        <p v-if="step==='reading'" class="quiz-hint">Кнопка ответа скоро станет доступна.</p>
        <template v-if="step==='buzz'">
          <UiButton v-if="interactive" variant="primary" class="quiz-buzzer" :disabled="locked||party.excluded?.includes(myId)" @click="send('quizBuzz')"><Icon name="bolt" size="34"/> Хочу ответить</UiButton>
          <p v-if="party.last" class="quiz-hint">{{party.last}}. Можно перехватить вопрос.</p>
        </template>
        <div v-if="party.options?.length" class="quiz-targets">
          <UiButton v-for="option in party.options" :key="option" :disabled="!interactive||locked||!((step==='answer'&&respondent)||(['finalAnswer','allAnswer'].includes(step)&&eligible&&!submitted))" @click="send(step==='answer'?'quizAnswer':'quizFinalAnswer',{text:option})">{{option}}</UiButton>
        </div>
        <form v-if="interactive&&step==='answer'&&respondent&&!party.options?.length" class="quiz-answer" @submit.prevent="submitAnswer('quizAnswer')">
          <input v-model="answer" maxlength="200" placeholder="Напиши ответ" autocomplete="off" :disabled="locked" aria-label="Ответ">
          <UiButton type="submit" variant="primary" :disabled="locked||!answer.trim()">Ответить</UiButton>
          <UiButton type="button" :disabled="locked" @click="send('quizPass')">Не знаю</UiButton>
        </form>
        <template v-if="step==='review'">
          <p class="quiz-correct">{{party.reviewText}}</p>
          <p class="quiz-hint">Нестандартный ответ. Решают остальные участники.</p>
          <div v-if="interactive&&!respondent&&!submitted" class="quiz-targets">
            <UiButton variant="primary" :disabled="locked" @click="send('quizReview',{text:'yes'})">Засчитать</UiButton>
            <UiButton :disabled="locked" @click="send('quizReview',{text:'no'})">Не засчитывать</UiButton>
          </div>
          <p v-else class="quiz-hint">Ждём голосование.</p>
        </template>
        <template v-if="step==='cat'">
          <p class="quiz-hint">{{chooser&&interactive?'Передай вопрос любому сопернику.':(byId[party.chooser]?.name||'Игрок')+' выбирает соперника.'}}</p>
          <div v-if="interactive&&chooser" class="quiz-targets"><UiButton v-for="player in players.filter(p=>p.id!==myId)" :key="player.id" :disabled="locked" @click="send('quizTarget',{text:player.id})">{{player.name}}</UiButton></div>
        </template>
        <template v-if="step==='auction'||step==='finalStake'||step==='allStake'">
          <p class="quiz-hint">Ставки скрыты до окончания этапа. {{party.submitted?.length||0}} из {{party.eligible?.length||0}} готовы.</p>
          <form v-if="interactive&&eligible&&!submitted" class="quiz-answer" @submit.prevent="send('quizStake',{value:stake})">
            <label>Ставка: от {{minStake}} до {{maxStake}}<input v-model.number="stake" type="number" min="0" :max="maxStake" step="1" :disabled="locked"></label>
            <UiButton type="button" :disabled="locked" @click="stake=maxStake">Максимум</UiButton>
            <UiButton type="submit" variant="primary" :disabled="locked||!canStake">{{stake===0?'Без ставки':'Подтвердить'}}</UiButton>
          </form>
          <p v-else-if="interactive&&submitted" class="quiz-hint">Ставка принята.</p>
        </template>
        <template v-if="step==='finalAnswer'||step==='allAnswer'">
          <form v-if="interactive&&eligible&&!submitted&&!party.options?.length" class="quiz-answer" @submit.prevent="submitAnswer('quizFinalAnswer')">
            <input v-model="answer" maxlength="200" placeholder="Твой секретный ответ" autocomplete="off" :disabled="locked" aria-label="Ответ">
            <UiButton type="submit" variant="primary" :disabled="locked||!answer.trim()">Подтвердить</UiButton>
          </form>
          <p v-else class="quiz-hint">Ждём ответы участников.</p>
        </template>
        <template v-if="step==='reveal'">
          <p class="quiz-correct">{{party.answer}}</p><p v-if="party.explanation" class="quiz-hint">{{party.explanation}}</p>
          <div v-if="party.final||party.kind==='stakeall'" class="quiz-final-scores">
            <div v-for="(points,id) in party.finalResults" :key="id"><span>{{byId[id]?.name}} · {{party.finalAnswers?.[id]||'Нет ответа'}}</span><strong>{{points>0?'+':''}}{{points}}</strong></div>
          </div>
          <UiButton v-if="interactive&&chooser" variant="primary" :disabled="locked" @click="send('quizContinue')">Дальше</UiButton>
        </template>
      </div>
      <div class="quiz-scores">
        <div v-for="player in players" :key="player.id" class="quiz-player" :class="{active:player.id===(party.respondent||party.chooser)}">
          <Avatar :value="player.avatar"/><div><span>{{player.name}}</span><strong>{{player.score}}</strong></div>
        </div>
      </div>
    </template>
  </section>
</template>
<style scoped>
.quiz-board{display:flex;flex-direction:column;gap:14px;min-width:0;min-height:0;color:#f5f6ff;width:100%}
.quiz-header{display:flex;align-items:center;justify-content:space-between;gap:8px;color:#b9c9ec;font-size:13px}
.quiz-brand,.quiz-timer{display:flex;align-items:center;gap:6px;white-space:nowrap}.quiz-brand{color:#ffd77d;font-size:18px}.quiz-timer{font-variant-numeric:tabular-nums}.urgent{color:#ffb5a5}
.quiz-field,.quiz-stage{display:flex;flex-direction:column;gap:12px;min-height:0;padding:14px;border:1px solid #3a4b70;border-radius:20px;background:#1a2338}
h1{font-size:clamp(20px,4vw,36px);line-height:1.18;margin:0}
.quiz-row{display:flex;flex-direction:column;gap:6px;min-width:0}.quiz-row>strong{font-size:14px;color:#c7d7fa}
.quiz-cells{display:grid;grid-template-columns:repeat(var(--columns),minmax(0,1fr));gap:6px}
.quiz-cell{border:1px solid #45659d;border-radius:10px;background:#2c4380;color:#ffd77d;min-height:44px;font-weight:800;font-size:18px;padding:6px;min-width:0}
.quiz-cell:disabled{opacity:.7}.quiz-cell.used{background:#242d42;color:#8392b2;border-color:#2f3b55;opacity:.65}
.quiz-stage{align-items:center;justify-content:center;text-align:center;flex:1;padding:24px;min-height:220px}
.quiz-tag{color:#ffd77d;font-weight:700}.quiz-question{font-size:clamp(22px,4vw,42px);line-height:1.3;overflow-wrap:anywhere;max-width:100%;margin:12px 0}
.quiz-correct{font-size:clamp(24px,5vw,48px);font-weight:800;color:#c5f477;overflow-wrap:anywhere;margin:8px 0}
.quiz-media{display:flex;gap:8px;align-items:center;justify-content:center;flex-wrap:wrap;min-height:0;max-height:300px;max-width:100%}.quiz-media img,.quiz-media video{max-width:100%;max-height:250px;object-fit:contain;min-width:0}.quiz-media audio{max-width:100%}.quiz-hint{color:#c0cbe1;font-size:15px;margin:0}
.quiz-answer{display:grid;gap:9px;width:100%;max-width:460px}.quiz-answer label{display:grid;gap:8px}
.quiz-answer input{width:100%;padding:12px;border:1px solid #52668c;border-radius:12px;background:#111a2b;color:white;min-height:46px;font-size:16px}
.quiz-buzzer{min-height:86px;width:100%;max-width:460px;font-size:21px}.quiz-targets{display:grid;gap:8px;width:100%}
.quiz-scores{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px}
.quiz-player{display:flex;align-items:center;gap:8px;min-width:0;padding:9px;border:1px solid #344365;border-radius:12px;background:#202a40}
.quiz-player.active{border-color:#ffd77d}.quiz-player :deep(.avatar){width:32px;height:32px;flex:none}.quiz-player>div{display:grid;gap:2px;min-width:0}.quiz-player span{font-size:12px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.quiz-player strong{font-size:20px;color:#ffd77d}
.quiz-result,.quiz-final-scores>div{display:flex;gap:12px;align-items:center;justify-content:space-between;width:100%;max-width:520px;text-align:left}.quiz-result span{flex:1}.quiz-result b{color:#ffd77d}.quiz-final-scores{display:grid;gap:8px;width:100%;max-height:160px;overflow:auto}
.quiz-tv{height:100%;gap:16px}.quiz-tv .quiz-field{flex:1;justify-content:space-evenly;padding:16px 22px}.quiz-tv .quiz-row{display:grid;grid-template-columns:190px minmax(0,1fr);align-items:center;gap:12px}.quiz-tv .quiz-row>strong{font-size:20px}.quiz-tv .quiz-cell{font-size:25px;min-height:52px;opacity:1}.quiz-tv .quiz-cell.used{opacity:.45}.quiz-tv .quiz-scores{grid-template-columns:repeat(4,minmax(0,1fr));flex:none}.quiz-tv .quiz-header{font-size:20px}.quiz-tv .quiz-brand{font-size:23px}.quiz-tv .quiz-stage{min-height:0}.quiz-tv h1{font-size:32px}.quiz-tv .quiz-question{font-size:40px}.quiz-tv .quiz-results{overflow:auto}
@media(max-width:350px){.quiz-cell{font-size:15px;padding:4px}.quiz-header{font-size:11px}.quiz-brand{font-size:15px}}
</style>
