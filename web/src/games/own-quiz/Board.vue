<script setup>
import { computed, inject, ref, watch } from 'vue'
import { gameClockKey } from '../../useGame.js'
import UiButton from '../../components/UiButton.vue'
import Avatar from '../../components/Avatar.vue'
import Icon from '../../components/Icon.vue'
import QuizMediaPlayer from './QuizMediaPlayer.vue'
import { rank } from '../../state.js'
const props=defineProps({state:Object,me:Object,interactive:Boolean,disabled:Boolean})
const emit=defineEmits(['command'])
const party=computed(()=>props.state.party||{})
const step=computed(()=>party.value.step)
const players=computed(()=>props.state.players.filter(player=>player.participating))
const byId=computed(()=>Object.fromEntries(players.value.map(player=>[player.id,player])))
const myId=computed(()=>props.me?.id)
const chooser=computed(()=>Boolean(myId.value)&&party.value.chooser===myId.value)
const respondent=computed(()=>Boolean(myId.value)&&party.value.respondent===myId.value)
const participating=computed(()=>Boolean(byId.value[myId.value]))
const locked=computed(()=>props.disabled||props.state.paused||!participating.value)
const remaining=inject(gameClockKey,ref(0))
const seconds=computed(()=>Math.ceil(remaining.value/1000))
const rows=computed(()=>(party.value.themes||[]).map((theme,index)=>({theme,index,cells:(party.value.cells||[]).filter(cell=>cell.theme===index)})).filter(row=>row.cells.length))
const boardPage=computed(()=>party.value.boardPage??0)
const boardPages=computed(()=>party.value.boardPages??1)
const columns=computed(()=>Math.max(1,...rows.value.map(row=>row.cells.length)))
const names={auction:'Аукцион',cat:'Кот в мешке',allin:'Ва-банк',blitz:'Блиц',norisk:'Без риска',stakeall:'Ставки для всех',gift:'Подарок',normal:'Вопрос'}
const kind=computed(()=>names[party.value.kind]||'Вопрос')
const myScore=computed(()=>byId.value[myId.value]?.score??0)
const activeName=computed(()=>byId.value[party.value.respondent||party.value.chooser]?.name||'Игрок')
const usedCount=computed(()=>party.value.usedCount??(party.value.cells||[]).filter(cell=>cell.used).length)
const totalCount=computed(()=>party.value.totalCount??party.value.cells?.length??0)
const canBuzz=computed(()=>!locked.value&&!party.value.excluded?.includes(myId.value))
const progress=computed(()=>totalCount.value?usedCount.value/totalCount.value:0)
const scoreText=value=>new Intl.NumberFormat('ru-RU').format(value??0)
const questionLength=computed(()=>String(party.value.question||'').length)
const compactQuestion=computed(()=>questionLength.value>180)
const hasMedia=computed(()=>visibleMedia.value.length>0)
const hasPlayback=computed(()=>visibleMedia.value.some(item=>/^(audio|video)\//.test(item.mime)))
const badgeFor=id=>party.value.answerBadges?.[id]||''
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
    case 'media':return 'Смотрим и слушаем'
    case 'reading':return 'Внимание, вопрос'
    case 'buzz':return 'Кто знает ответ?'
    case 'answer':return respondent.value&&props.interactive?'Твой ответ':(byId.value[party.value.respondent]?.name||'Игрок')+' отвечает'
    case 'review':return 'Засчитать ответ?'
    case 'auction':return 'Аукцион'
    case 'cat':return party.value.kind==='gift'?'Подарок':'Кот в мешке'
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
watch([()=>props.state.gameId,()=>props.state.round,()=>party.value.revision],()=>{answer.value='';stake.value=0})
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
      <div class="quiz-brand"><span class="quiz-emblem"><Icon name="star" size="21"/></span><div><strong>Своя игра</strong><small>{{party.final?'Финал':'Раунд '+state.round+' / '+(party.rounds||state.total)}}</small></div></div>
      <div v-if="interactive" class="quiz-own-score"><small>Твой счёт</small><strong>{{scoreText(myScore)}}</strong></div>
      <span v-if="party.timed&&step!=='media'&&!(step==='reveal'&&hasPlayback)" class="quiz-timer" :class="{urgent:seconds<=5&&!state.paused}"><Icon :name="state.paused?'pause':'timer'" size="19"/>{{state.paused?'Пауза':seconds+' с'}}</span>
    </header>
    <div v-if="step==='finished'" class="quiz-stage quiz-results">
      <Icon name="trophy" size="52"/><h1>Игра завершена</h1>
      <div v-for="player in standings" :key="player.id" class="quiz-result"><strong>{{player.rank}}.</strong><Avatar :value="player.avatar"/><span>{{player.name}}</span><b>{{player.score}}</b></div>
    </div>
    <template v-else>
      <div v-if="step==='board'" class="quiz-field" :class="{'paged-field':boardPages>1}">
        <div class="quiz-field-heading"><div><small class="quiz-overline">Игровое поле</small><h1>{{title}}</h1></div><div class="quiz-progress"><span>{{totalCount-usedCount}} осталось</span><div class="quiz-progress-track"><i :style="{width:progress*100+'%'}"></i></div></div></div>
        <div v-if="boardPages>1" class="quiz-pages">
          <UiButton v-if="interactive" type="button" :disabled="locked||!chooser||boardPage===0" @click="send('quizPage',{value:boardPage-1})">Назад</UiButton>
          <span>Страница {{boardPage+1}} из {{boardPages}}</span>
          <UiButton v-if="interactive" type="button" :disabled="locked||!chooser||boardPage+1>=boardPages" @click="send('quizPage',{value:boardPage+1})">Далее</UiButton>
        </div>
        <div v-for="row in rows" :key="row.index" class="quiz-row" :style="{'--columns':columns}">
          <strong>{{row.theme}}</strong>
          <div class="quiz-cells">
            <button v-for="cell in row.cells" :key="cell.index" type="button" class="quiz-cell" :class="{used:cell.used}"
              :disabled="cell.used||!interactive||!chooser||locked" @click="send('quizSelect',{value:cell.index})"
              :aria-label="row.theme+', '+cell.cost+' очков'">{{cell.used?'—':cell.cost}}</button>
          </div>
        </div>
      </div>
      <div v-else class="quiz-stage" :class="{'has-media':hasMedia,'long-question':compactQuestion,'is-buzz':step==='buzz'}" aria-live="polite">
        <span v-if="party.selected>=0" class="quiz-tag">{{kind}} <span>·</span> {{scoreText(party.value)}} очков<span v-if="party.kind==='blitz'"> · {{party.part}} / 3</span></span>
        <h1>{{title}}</h1>
        <p v-if="party.finalTheme" class="quiz-tag">{{party.finalTheme}}</p>
        <p v-if="party.question" class="quiz-question">{{party.question}}</p>
        <div v-if="visibleMedia.length&&!interactive" :key="state.gameId+':'+state.round+':'+party.selected+':'+party.part+':'+(step==='reveal')" class="quiz-media">
          <QuizMediaPlayer :items="visibleMedia" :paused="state.paused" :active="step==='media'||step==='reveal'"/>
        </div>
        <p v-else-if="visibleMedia.length&&interactive" class="quiz-hint">Мультимедиа на телевизоре</p>
        <template v-if="step==='media'">
          <p class="quiz-hint">Время ответа начнётся после просмотра.</p>
          <UiButton v-if="interactive&&chooser" variant="primary" :disabled="locked" @click="send('quizMediaContinue')">Просмотр завершён</UiButton>
        </template>
        <template v-if="step==='finalThemes'">
          <p class="quiz-hint">{{byId[party.finalChooser]?.name}} исключает тему. Последняя останется в финале.</p>
          <div class="quiz-targets"><UiButton v-for="(theme,index) in party.finalThemes" :key="index" :disabled="!interactive||locked||party.finalChooser!==myId" @click="send('quizRemoveTheme',{value:index})">{{theme}}</UiButton></div>
        </template>
        <p v-if="step==='reading'" class="quiz-hint">Кнопка ответа скоро станет доступна.</p>
        <template v-if="step==='buzz'">
          <button v-if="interactive" type="button" class="quiz-buzzer" :disabled="!canBuzz" @click="send('quizBuzz')"><Icon name="bolt" size="34"/><strong>{{party.excluded?.includes(myId)?'Ты уже отвечал':'Хочу ответить'}}</strong><small v-if="canBuzz">Нажми первым</small></button>
          <p v-if="party.excluded?.length&&!interactive" class="quiz-hint">Другие игроки могут ответить</p>
        </template>
        <div v-if="party.options?.length&&step!=='media'" class="quiz-targets quiz-choices">
          <UiButton v-for="(option,index) in party.options" :key="option" :disabled="!interactive||locked||!((step==='answer'&&respondent)||(['finalAnswer','allAnswer'].includes(step)&&eligible&&!submitted))" @click="send(step==='answer'?'quizAnswer':'quizFinalAnswer',{text:option})"><span class="quiz-choice-index">{{String.fromCharCode(65+index)}}</span><span>{{option}}</span></UiButton>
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
          <p class="quiz-hint">{{chooser&&interactive?(party.kind==='gift'?'Подари очки любому сопернику.':'Передай вопрос любому сопернику.'):(byId[party.chooser]?.name||'Игрок')+' выбирает соперника.'}}</p>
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
          <p v-else-if="!interactive||!eligible||submitted" class="quiz-hint">{{interactive&&submitted?'Ответ принят.':'Ждём ответы участников.'}}</p>
        </template>
        <template v-if="step==='reveal'">
          <p class="quiz-correct">{{party.answer}}</p><p v-if="party.explanation" class="quiz-hint">{{party.explanation}}</p>
          <div v-if="party.final||party.kind==='stakeall'" class="quiz-final-scores">
            <div v-for="(points,id) in party.finalResults" :key="id"><span>{{byId[id]?.name}} · {{party.finalAnswers?.[id]||'Нет ответа'}}</span><strong>{{points>0?'+':''}}{{points}}</strong></div>
          </div>
          <UiButton v-if="interactive&&chooser" variant="primary" :disabled="locked" @click="send('quizContinue')">Дальше</UiButton>
        </template>
      </div>
      <div class="quiz-scores" :class="{'few-players':players.length<=4}">
        <div v-for="player in players" :key="player.id" class="quiz-player" :class="{active:player.id===(party.respondent||party.chooser),offline:!player.connected}">
          <Avatar :value="player.avatar"/><div><span>{{player.name}}</span><strong :class="{negative:player.score<0}">{{scoreText(player.score)}}</strong></div><span v-if="badgeFor(player.id)" :class="['quiz-answer-badge',badgeFor(player.id)]" :title="badgeFor(player.id)==='correct'?'Верно':'Неверно'"><Icon :name="badgeFor(player.id)==='correct'?'check':'close'" size="14"/><span>{{badgeFor(player.id)==='correct'?'Верно':'Неверно'}}</span></span><span v-else-if="player.id===(party.respondent||party.chooser)" class="active-dot"></span>
        </div>
      </div>
    </template>
  </section>
</template>
<style scoped>
.quiz-board{display:flex;flex-direction:column;gap:12px;min-width:0;min-height:0;width:100%;color:#f5f6ff;--quiz-gold:#ffda8b;--quiz-line:#39465f;--quiz-panel:#1c2333}
.quiz-header{display:flex;align-items:center;justify-content:space-between;gap:9px;min-width:0;flex:none}
.quiz-brand{display:flex;align-items:center;gap:8px;min-width:0}.quiz-brand>div{display:grid;gap:2px;min-width:0}.quiz-brand strong{font-size:16px;line-height:1.2;color:var(--quiz-gold)}.quiz-brand small,.quiz-own-score small{font-size:11px;color:#aab8cf;white-space:nowrap}
.quiz-emblem{display:grid;place-items:center;flex:none;width:36px;height:36px;border-radius:11px;background:#ffda8b16;color:var(--quiz-gold);border:1px solid #ffda8b35}
.quiz-own-score{display:grid;gap:1px;text-align:right;white-space:nowrap}.quiz-own-score strong{font-size:19px;color:var(--quiz-gold);font-variant-numeric:tabular-nums}
.quiz-timer{display:flex;align-items:center;gap:5px;border:1px solid var(--quiz-line);background:#222a3c;border-radius:12px;padding:8px;flex:none;white-space:nowrap;font-size:13px;font-weight:700;font-variant-numeric:tabular-nums}.quiz-timer.urgent{color:#ffb5a5;border-color:#805054}
.quiz-field,.quiz-stage{display:flex;flex-direction:column;gap:12px;min-height:0;min-width:0;padding:14px;border:1px solid var(--quiz-line);border-radius:18px;background:linear-gradient(145deg,#222c43,#191f2c 80%)}
.quiz-field-heading{display:flex;align-items:center;justify-content:space-between;gap:12px;min-width:0}.quiz-field-heading>div:first-child{min-width:0}
.quiz-overline{display:block;color:#aab8cf;font-size:11px;margin-bottom:3px;font-weight:650}
h1{font-size:22px;line-height:1.2;margin:0;overflow-wrap:anywhere;letter-spacing:-.02em}
.quiz-progress{flex:none;width:88px;display:grid;gap:5px;text-align:right;color:#c3cee2;font-size:11px}
.quiz-progress-track{height:4px;background:#3a465e;border-radius:8px;overflow:hidden}.quiz-progress-track i{height:100%;display:block;background:var(--quiz-gold);border-radius:8px}
.quiz-row{display:flex;flex-direction:column;gap:6px;min-width:0}.quiz-row>strong{font-size:13px;line-height:1.2;color:#d9e3f6;overflow-wrap:anywhere}
.quiz-cells{display:grid;grid-template-columns:repeat(var(--columns),minmax(0,1fr));gap:5px}
.quiz-cell{border:1px solid #536eaa;border-radius:10px;background:linear-gradient(160deg,#374f8c,#293b6a);color:var(--quiz-gold);min-height:44px;font-weight:800;font-size:clamp(12px,4vw,18px);padding:4px 2px;min-width:0;line-height:1;touch-action:manipulation;font-variant-numeric:tabular-nums}
.quiz-cell:disabled{opacity:.6}.quiz-cell.used{background:#242d3e;color:#8392b2;border-color:#354157;opacity:.6}.quiz-cell:not(:disabled):active{transform:scale(.97)}
.quiz-stage{align-items:center;justify-content:center;text-align:center;min-height:220px;padding:20px 14px;gap:12px}
.quiz-stage h1{max-width:100%}.quiz-tag{color:var(--quiz-gold);font-weight:750;font-size:13px;padding:6px 12px;border-radius:999px;background:#ffda8b12;border:1px solid #ffda8b30;max-width:100%;overflow-wrap:anywhere}
.quiz-question{font-size:clamp(19px,5vw,25px);line-height:1.35;font-weight:650;overflow-wrap:anywhere;max-width:100%;white-space:pre-line;margin:2px 0}
.quiz-correct{font-size:clamp(23px,6vw,32px);font-weight:800;color:#c5f477;overflow-wrap:anywhere;max-width:100%;margin:4px 0}
.quiz-hint{color:#c0cbe1;font-size:13px;line-height:1.45;overflow-wrap:anywhere;margin:0}
.quiz-answer{display:grid;gap:8px;width:100%;max-width:500px}.quiz-answer label{display:grid;gap:8px;text-align:left;color:#c3cee2;font-size:13px}
.quiz-answer input{width:100%;padding:12px;border:1px solid #52668c;border-radius:12px;background:#111a2b;color:white;min-height:48px;font-size:16px}
.quiz-buzzer{display:flex;flex-direction:column;align-items:center;justify-content:center;gap:4px;min-height:112px;width:100%;max-width:500px;background:linear-gradient(135deg,#d9f89b,#b3e65a);color:#18240e;border:1px solid #d5f79b;border-radius:18px;touch-action:manipulation}
.quiz-buzzer strong{font-size:22px}.quiz-buzzer small{font-size:12px}.quiz-buzzer:disabled{opacity:.5}.quiz-buzzer:not(:disabled):active{transform:scale(.98)}
.quiz-targets{display:grid;gap:7px;width:100%;min-width:0}.quiz-targets :deep(.ui-button){overflow-wrap:anywhere;min-width:0;white-space:normal}
.quiz-choices :deep(.ui-button){justify-content:flex-start;text-align:left}.quiz-choice-index{display:grid;place-items:center;flex:none;width:27px;height:27px;border-radius:7px;background:#ffda8b14;color:var(--quiz-gold);font-weight:750}
.quiz-scores{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:7px;flex:none}
.quiz-player{display:flex;align-items:center;gap:8px;min-width:0;padding:8px;border:1px solid var(--quiz-line);border-radius:12px;background:#212838}
.quiz-player.active{border-color:#b39153;background:#34303a}.quiz-player.offline{opacity:.65}.quiz-player :deep(.avatar){width:30px;height:30px;flex:none;border-radius:9px}
.quiz-player>div{display:grid;gap:2px;flex:1;min-width:0}.quiz-player span{font-size:11px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.quiz-player strong{font-size:19px;line-height:1.15;color:var(--quiz-gold);font-variant-numeric:tabular-nums}.quiz-player strong.negative{color:#ffb1ab}.active-dot{width:6px;height:6px;background:var(--quiz-gold);border-radius:50%;flex:none}
.quiz-result,.quiz-final-scores>div{display:flex;gap:10px;align-items:center;justify-content:space-between;width:100%;max-width:620px;text-align:left;min-width:0}.quiz-result span{flex:1;min-width:0;overflow-wrap:anywhere}.quiz-result b{color:var(--quiz-gold);white-space:nowrap}.quiz-final-scores{display:grid;gap:8px;width:100%;min-width:0}.quiz-final-scores>div{max-width:none;padding:7px 10px;background:#161e2c;border-radius:9px}.quiz-final-scores span{min-width:0;overflow-wrap:anywhere}.quiz-final-scores strong{flex:none}
.quiz-media{display:grid;grid-template-columns:repeat(auto-fit,minmax(0,1fr));align-items:center;justify-content:center;gap:8px;width:100%;min-width:0;min-height:0}.quiz-media img,.quiz-media video{display:block;width:100%;height:100%;max-height:230px;object-fit:contain;min-width:0;min-height:0}.quiz-media audio{width:100%;max-width:100%}
.quiz-tv{height:100%;gap:10px;overflow:hidden}
.quiz-tv .quiz-header{min-height:42px}.quiz-tv .quiz-brand strong{font-size:22px}.quiz-tv .quiz-brand small{font-size:13px}.quiz-tv .quiz-emblem{width:42px;height:42px}.quiz-tv .quiz-timer{font-size:19px;padding:8px 13px}
.quiz-tv .quiz-field{flex:1;display:grid;grid-auto-rows:minmax(0,1fr);grid-template-rows:auto;padding:14px 18px;gap:6px;overflow:hidden}
.quiz-pages{display:flex;align-items:center;justify-content:center;gap:8px;color:#c3cee2;font-size:12px;min-width:0;flex:none}.quiz-pages span{white-space:nowrap}.quiz-pages :deep(.ui-button){width:auto;min-width:0;flex:1;padding:8px;min-height:40px;font-size:12px}.quiz-tv .quiz-pages{justify-content:flex-end;font-size:15px}.quiz-tv .quiz-field.paged-field{grid-template-rows:auto auto}.quiz-tv .quiz-field-heading{padding-bottom:3px}.quiz-tv h1{font-size:28px}.quiz-tv .quiz-overline{font-size:13px}.quiz-tv .quiz-progress{width:150px;font-size:13px}
.quiz-tv .quiz-row{display:grid;grid-template-columns:minmax(0,210px) minmax(0,1fr);align-items:stretch;gap:12px;min-height:0}
.quiz-tv .quiz-row>strong{align-self:center;font-size:19px;line-height:1.15;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden}
.quiz-tv .quiz-cells{gap:8px;min-height:0}.quiz-tv .quiz-cell{font-size:25px;min-height:0;height:100%;opacity:1}.quiz-tv .quiz-cell.used{opacity:.5}
.quiz-tv .quiz-scores{grid-template-columns:repeat(4,minmax(0,1fr));gap:7px}.quiz-tv .quiz-scores.few-players{grid-template-columns:repeat(auto-fit,minmax(0,1fr))}.quiz-tv .quiz-player{padding:7px 9px}.quiz-tv .quiz-player :deep(.avatar){width:34px;height:34px}.quiz-tv .quiz-player span{font-size:13px}.quiz-tv .quiz-player strong{font-size:21px}
.quiz-tv .quiz-stage{flex:1;min-height:0;padding:15px 26px;gap:10px;overflow-y:auto;overflow-x:hidden;justify-content:safe center}.quiz-tv .quiz-stage>*{flex-shrink:0}.quiz-tv .quiz-stage h1{font-size:27px}.quiz-tv .quiz-question{font-size:36px;max-width:1050px;line-height:1.22}.quiz-tv .long-question .quiz-question{font-size:26px}.quiz-tv .has-media .quiz-question{font-size:22px}.quiz-tv .quiz-tag{font-size:15px}.quiz-tv .quiz-hint{font-size:16px}.quiz-tv .quiz-correct{font-size:40px}
.quiz-tv .quiz-targets{grid-template-columns:repeat(2,minmax(0,1fr));max-width:900px}.quiz-tv .quiz-targets :deep(.ui-button){font-size:17px;min-height:38px;opacity:1;padding:7px 11px}.quiz-tv .quiz-media{max-width:920px;flex:1 1 0;min-height:70px;max-height:230px}.quiz-tv .quiz-media img,.quiz-tv .quiz-media video{max-height:200px}.quiz-tv .quiz-final-scores{max-height:150px;overflow:auto;max-width:780px}.quiz-tv .quiz-results{justify-content:safe center}
@media(max-width:350px){.quiz-brand strong{font-size:14px}.quiz-emblem{width:30px;height:30px}.quiz-header{gap:5px}.quiz-timer{padding:6px;font-size:11px}.quiz-own-score strong{font-size:16px}.quiz-field,.quiz-stage{padding:11px}.quiz-player{padding:6px}.quiz-progress{width:74px}}

.quiz-mobile{flex:0 0 auto;min-height:max-content}
.quiz-mobile .quiz-field,.quiz-mobile .quiz-stage,.quiz-mobile .quiz-scores{flex:none;min-height:auto}
.quiz-mobile .quiz-row,.quiz-mobile .quiz-field-heading,.quiz-mobile .quiz-pages{flex:none}
.quiz-mobile .quiz-field{gap:9px;padding:12px}
.quiz-mobile .quiz-row{gap:4px}
.quiz-mobile .quiz-cell{font-size:clamp(11px,3.8vw,17px);min-height:44px}
.quiz-mobile .quiz-stage{min-height:220px}
.quiz-mobile .quiz-cells{gap:4px}
.quiz-answer-badge{display:inline-flex;align-items:center;gap:3px;flex:none;padding:4px;border-radius:6px;line-height:1;font-weight:700}
.quiz-player .quiz-answer-badge span{font-size:10px;overflow:visible}
.quiz-answer-badge.correct{color:#c5f477;background:#35492b}
.quiz-answer-badge.wrong{color:#ffb1ab;background:#503238}
.quiz-player:has(.quiz-answer-badge.wrong){border-color:#805054}
.quiz-tv .quiz-media{display:block;width:100%;max-width:900px;flex:0 0 auto;min-height:0;max-height:none}
.quiz-tv .has-media{justify-content:flex-start}
.quiz-tv .has-media .quiz-question{font-size:20px;margin:0}
.quiz-tv .quiz-stage.has-media{gap:7px;padding:10px 20px}
@media(max-width:380px){.quiz-mobile .quiz-answer-badge span{display:none}.quiz-mobile .quiz-field{padding:10px}.quiz-mobile .quiz-cells{gap:3px}}
</style>
