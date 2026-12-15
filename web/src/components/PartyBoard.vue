<script setup>
import { computed, inject, ref, watch } from 'vue'
import { gameInfo, privateKey } from '../games.js'
import { privateGameKey, reactionSignalKey } from '../useGame.js'
import Icon from './Icon.vue'
import UiButton from './UiButton.vue'
import RoundTimer from './RoundTimer.vue'
import AuctionAccounts from './AuctionAccounts.vue'

const props=defineProps({state:Object,me:Object,interactive:Boolean,disabled:Boolean})
const emit=defineEmits(['command'])
const personal=inject(privateGameKey)
const synchronizedSignal=inject(reactionSignalKey,null)
const signal=computed(()=>synchronizedSignal?synchronizedSignal.value:stage.value==='SIGNAL')
const stage=computed(()=>props.state.party.stage)
const mode=computed(()=>props.state.mode)
const info=computed(()=>gameInfo(mode.value))
const participating=computed(()=>props.interactive&&props.me?.participating)
const submitted=computed(()=>props.me?.answered)
const ready=computed(()=>participating.value&&!props.disabled&&!submitted.value&&!props.state.paused)
const privateData=computed(()=>personal?.value?.scope===privateKey(props.state,props.me?.id)?personal.value:null)
const secretReady=computed(()=>!!privateData.value)
const draft=ref(''), bidAmount=ref(0)
const players=computed(()=>props.state.players.filter(p=>p.participating))
const budget=computed(()=>props.state.party.budgets?.[props.me?.id]??0)
const wordList=computed(()=>privateData.value?.words||[])
const pendingWords=computed(()=>privateData.value?.pendingWords||[])
const reviewWords=computed(()=>privateData.value?.reviewWords||[])
const wordStatus={pending:'На проверке',accepted:'Подтверждено',rejected:'Исключено',expired:'Не проверено'}
const excludedWords=ref([])
function toggleExcluded(word){
  if(!ready.value)return
  excludedWords.value=excludedWords.value.includes(word)?excludedWords.value.filter(item=>item!==word):[...excludedWords.value,word]
}
watch([()=>props.state.gameId,()=>props.state.round],()=>{excludedWords.value=[]})
const reviewPoints=computed(()=>reviewWords.value.filter(item=>item.status!=='rejected'&&!excludedWords.value.includes(item.word)).reduce((sum,item)=>sum+item.word.length*10,0))
const wordPoints=computed(()=>wordList.value.reduce((sum,word)=>sum+word.length*10,0))
const wordInput=ref(null)
const lastSubmittedWord=ref('')
function submitWord(){
  const text=draft.value.trim()
  if(!ready.value||text.length<3)return
  lastSubmittedWord.value=text.toLowerCase().replace(/ё/g,'е')
  action('word',{text})
}
watch([wordList,pendingWords],([words,pending])=>{
  if(lastSubmittedWord.value&&(words.includes(lastSubmittedWord.value)||pending.some(item=>item.word===lastSubmittedWord.value))){
    if(draft.value.trim().toLowerCase().replace(/ё/g,'е')===lastSubmittedWord.value)draft.value=''
    lastSubmittedWord.value=''
    if(stage.value==='WORDS'&&!submitted.value)wordInput.value?.focus()
  }
})
const isDuel=computed(()=>['AUCTION','WORD_DUEL'].includes(mode.value))
watch([()=>props.state.gameId,()=>props.state.round],()=>{draft.value='';bidAmount.value=0;lastSubmittedWord.value=''})
const timed=computed(()=>props.state.party.timed)
const duration=computed(()=>({SIGNAL:5,BID:20,WORDS:props.state.wordSeconds||45,WORD_REVIEW:60})[stage.value]||1)
const labels={WAIT:'Ожидание сигнала',SIGNAL:'Сигнал',BID:'Ставки',WORDS:'Слова',WORD_REVIEW:'Проверка слов',REVEAL:'Результаты раунда'}
function action(name,fields={}) {emit('command',name,{gameId:props.state.gameId,round:props.state.round,...fields})}
</script>
<template>
  <section class="panel party-board" :class="'party-'+stage.toLowerCase()">
    <div class="question-meta">
      <div class="question-context"><span class="eyebrow">Раунд {{state.round}} / {{state.total}}</span><span class="category">{{info.title}}</span></div>
      <RoundTimer v-if="timed" :duration="duration" :paused="state.paused"/>
      <span v-else class="tag">{{labels[stage]}}</span>
    </div>
    <p v-if="state.paused" class="question-feedback">Игра на паузе</p>
    <template v-if="isDuel">
      <template v-if="mode==='AUCTION'">
        <h1 class="party-prompt">{{state.party.prompt}}</h1>
        <div class="auction-lot"><Icon name="star" size="40"/><p v-if="stage==='REVEAL'">{{state.party.summary}}</p><template v-else><span class="eyebrow">Ориентировочная стоимость</span><strong class="auction-estimate">{{state.party.estimate||'—'}}</strong><p class="muted">Сделайте тайную ставку</p></template></div>
        <AuctionAccounts :state="state" :self="me?.id" :details="interactive"/>
        <form v-if="stage==='BID'&&participating&&!submitted" class="party-form" @submit.prevent="action('bid',{amount:bidAmount})">
          <label class="field">Ваша ставка<input v-model.number="bidAmount" type="number" min="0" :max="budget" step="1" required></label>
          <div class="grid grid-cols-2 gap-2"><UiButton :disabled="!ready" @click="action('bid',{amount:0})">Пропустить</UiButton><UiButton variant="primary" icon="arrow" type="submit" :disabled="!ready||!Number.isInteger(bidAmount)||bidAmount<=0||bidAmount>budget">Ставка</UiButton></div>
        </form>
        <p v-else-if="stage==='BID'" class="question-feedback waiting">{{submitted?'Ставка принята':'Игроки делают ставки'}}</p>
      </template>
      <template v-else-if="mode==='WORD_DUEL'">
        <h1 class="party-prompt">{{stage==='WORD_REVIEW'?'Проверьте слова соперника':'Составьте слова'}}</h1>
        <div class="duel-letters long-letters" :style="{'--letter-count':state.party.letters?.length||10}"><span v-for="(letter,index) in state.party.letters" :key="index">{{letter}}</span></div>
        <form v-if="stage==='WORDS'&&participating&&!submitted" class="party-form" @submit.prevent="submitWord">
          <label class="field">Слово<input ref="wordInput" v-model="draft" :maxlength="state.party.letters?.length||20" placeholder="Введите слово" autocomplete="off" autocapitalize="off" spellcheck="false" enterkeyhint="done"></label>
          <UiButton variant="primary" icon="arrow" type="submit" :disabled="!ready||draft.trim().length<3">Добавить слово</UiButton>
          <UiButton :disabled="!ready" @click="action('doneWords')">Завершить ввод</UiButton>
        </form>
        <section v-if="participating&&['WORDS','WORD_REVIEW','REVEAL'].includes(stage)" class="my-words">
          <div class="panel-heading"><h2>Мои слова <span class="tag">{{wordList.length}}</span></h2><strong class="accent-text">{{wordPoints}} очков</strong></div>
          <div v-if="wordList.length" class="word-list"><span v-for="word in wordList" :key="word">{{word}} <small>+{{word.length*10}}</small></span></div>
          <p v-else class="muted text-sm">{{secretReady?'Пока нет принятых слов':'Загрузка слов…'}}</p>
          <div v-if="pendingWords.length" class="word-list"><span v-for="item in pendingWords.filter(w=>w.status!=='accepted')" :key="item.word" :class="'word-'+item.status">{{item.word}} <small>{{wordStatus[item.status]}}</small></span></div>
        </section>
        <p v-if="stage==='WORDS'" class="question-feedback waiting">{{submitted?'Ответы приняты':'От 3 букв · после раунда соперник проверит список'}}</p>
        <section v-if="stage==='WORD_REVIEW'&&participating" class="word-review">
          <div class="panel-heading"><h2>Слова соперника</h2><strong>{{reviewPoints}} очков</strong></div>
          <p v-if="!secretReady" class="muted">Загрузка слов…</p>
          <p v-else-if="!reviewWords.length" class="muted">Соперник не ввёл слов.</p>
          <p v-else class="muted text-sm">Исключите только неправильные слова. Остальные будут засчитаны.</p>
          <article v-for="item in reviewWords" :key="item.word" class="word-review-row" :class="{excluded:item.status==='rejected'||excludedWords.includes(item.word)}">
            <div class="word-review-label"><strong>{{item.word}}</strong><small v-if="item.known">Есть в словаре</small></div>
            <UiButton v-if="!submitted" variant="icon" :icon="excludedWords.includes(item.word)?'check':'close'" :label="(excludedWords.includes(item.word)?'Вернуть ':'Исключить ')+item.word" :disabled="!ready" @click="toggleExcluded(item.word)"/>
            <small v-else>{{wordStatus[item.status]}}</small>
          </article>
          <UiButton v-if="!submitted" variant="primary" icon="check" :disabled="!ready||!secretReady" @click="action('confirmWords',{excluded:excludedWords})">Подтвердить список</UiButton>
          <p v-else class="question-feedback waiting">Список подтверждён. Ожидаем соперника.</p>
        </section>
        <div v-else-if="stage==='WORD_REVIEW'" class="party-wait"><Icon name="users" size="48"/><p>Игроки проверяют слова на смартфонах</p></div>
        <p v-if="stage==='REVEAL'" class="party-summary">{{state.party.summary}}</p>
      </template>
      <p v-if="stage==='REVEAL'&&participating&&me.partyResult" class="question-feedback">{{me.partyResult.message}} · {{me.partyResult.points>0?'+':''}}{{me.partyResult.points}} очков</p>
    </template>
    <template v-else-if="mode==='REACTION'&&['WAIT','SIGNAL'].includes(stage)">
      <button v-if="participating" type="button" class="reaction-pad" :class="{signal,submitted}" :disabled="!ready" @click="action('tap')"><Icon :name="submitted?'check':'bolt'" size="56"/><strong>{{submitted?'Принято':signal?'ЖМИ!':'Ждите'}}</strong><span>{{submitted?'Ожидаем результаты':signal?'Нажмите сейчас':'Не нажимайте до сигнала'}}</span></button>
      <div v-else class="reaction-pad" :class="{signal}"><Icon name="bolt" size="64"/><strong>{{signal?'ЖМИ!':'Ждите сигнала'}}</strong><span>Нажимайте на смартфоне</span></div>
    </template>
    <template v-else>
      <h1 class="party-prompt">{{state.party.prompt}}</h1>
      <div v-if="state.party.summary" class="party-summary"><Icon name="info"/><strong>{{state.party.summary}}</strong></div>
      <p v-if="participating&&me.partyResult" class="question-feedback">{{me.partyResult.message}} · {{me.partyResult.points>0?'+':''}}{{me.partyResult.points}} очков</p>
    </template>
  </section>
</template>
