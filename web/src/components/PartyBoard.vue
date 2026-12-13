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
const playerIndex=id=>players.value.findIndex(p=>p.id===id)
const activeName=computed(()=>players.value.find(p=>p.id===props.state.party.turn)?.name||'')
const budget=computed(()=>props.state.party.budgets?.[props.me?.id]??0)
const ownTurn=computed(()=>participating.value&&props.state.party.turn===props.me.id&&!props.disabled&&!props.state.paused)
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
const isDuel=computed(()=>['AUCTION','TERRITORY','WORD_DUEL','COLOR_TRAP'].includes(mode.value))
watch([()=>props.state.gameId,()=>props.state.round],()=>{draft.value='';bidAmount.value=0;lastSubmittedWord.value=''})
const timed=computed(()=>props.state.party.timed)
const duration=computed(()=>({SIGNAL:5,WRITE:35,DISCUSS:120,VOTE:25,BID:20,CLAIM:20,WORDS:props.state.wordSeconds||45,WORD_REVIEW:60,COLOR:8})[stage.value]||1)
const labels={WAIT:'Ожидание сигнала',SIGNAL:'Сигнал',WRITE:'Придумайте ответ',DISCUSS:'Обсуждение',VOTE:'Голосование',BID:'Ставки',CLAIM:'Захват клеток',WORDS:'Слова',WORD_REVIEW:'Проверка слов',COLOR:'Цвет',REVEAL:'Результаты раунда'}
function action(name,fields={}) {emit('command',name,{gameId:props.state.gameId,round:props.state.round,...fields})}
function vote(choice) {if(ready.value&&secretReady.value&&choice.id!==privateData.value?.ownChoice)action('vote',{choiceId:choice.id})}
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
      <template v-if="mode==='TERRITORY'">
        <h1 class="party-prompt">{{activeName?'Ход: '+activeName:'Поле захвата'}}</h1>
        <div class="territory-grid">
          <component :is="participating?'button':'div'" v-for="(owner,index) in state.party.board" :key="index" class="territory-cell"
            :class="{first:owner&&playerIndex(owner)===0,second:owner&&playerIndex(owner)===1,legal:!owner&&state.party.legalCells.includes(index)}"
            :disabled="participating&&(!ownTurn||!state.party.legalCells.includes(index))" :aria-label="'Клетка '+(index+1)" @click="ownTurn&&state.party.legalCells.includes(index)&&action('claim',{cell:index})">
            <Icon v-if="owner" name="flag" size="19"/><span v-else-if="state.party.legalCells.includes(index)" class="cell-dot"></span>
          </component>
        </div>
        <div class="territory-legend"><span v-for="(p,index) in players" :key="p.id" :class="index===0?'first':'second'">{{p.name}} · {{p.score}}</span></div>
      </template>
      <template v-else-if="mode==='AUCTION'">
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
      <template v-else-if="mode==='COLOR_TRAP'">
        <h1 class="party-prompt">Выберите цвет надписи</h1>
        <div class="color-word" :style="{color:state.party.ink}">{{state.party.colorWord}}</div>
        <div class="party-choices color-choices">
          <component :is="participating&&stage==='COLOR'?'button':'div'" v-for="choice in state.party.choices" :key="choice.id" class="party-choice" :class="{truth:stage==='REVEAL'&&choice.truth}" :disabled="participating&&stage==='COLOR'&&!ready" @click="ready&&stage==='COLOR'&&action('color',{choiceId:choice.id})"><strong>{{choice.text}}</strong><Icon v-if="stage==='REVEAL'&&choice.truth" name="check"/></component>
        </div>
        <p v-if="stage==='COLOR'&&submitted" class="question-feedback waiting">Ответ принят</p>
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
      <div v-if="mode==='SPY'&&participating&&['DISCUSS','VOTE'].includes(stage)" class="secret-card">
        <span class="eyebrow">Только для вас</span>
        <template v-if="secretReady"><strong>{{privateData.role==='spy'?'Вы — шпион':'Вы — мирный игрок'}}</strong><p>{{privateData.role==='spy'?'Попробуйте выяснить локацию, не выдавая себя.':'Локация: '+privateData.location}}</p></template>
        <p v-else>Загрузка секретной роли…</p>
      </div>
      <template v-if="stage==='WRITE'">
        <form v-if="participating&&!submitted" class="party-form" @submit.prevent="action('write',{text:draft.trim()})">
          <label class="field">Ваш вариант<input v-model="draft" maxlength="64" placeholder="Напишите ответ" autocomplete="off" required></label>
          <UiButton variant="primary" icon="arrow" type="submit" :disabled="!ready||!draft.trim()">Отправить</UiButton>
        </form>
        <div v-else class="party-wait"><Icon :name="submitted?'check':'timer'" size="40"/><p>{{submitted?'Ответ принят.':'Игроки придумывают ответы.'}}</p></div>
      </template>
      <div v-else-if="stage==='DISCUSS'" class="party-wait"><Icon name="users" size="48"/><p>Обсуждайте локацию, не называя её напрямую.</p></div>
      <template v-else-if="stage==='VOTE'||stage==='REVEAL'">
        <div v-if="stage==='REVEAL'&&state.party.summary" class="party-summary"><Icon name="info"/><strong>{{state.party.summary}}</strong></div>
        <div v-if="state.party.choices.length" class="party-choices">
          <component :is="participating&&stage==='VOTE'?'button':'div'" v-for="(choice,index) in state.party.choices" :key="choice.id" class="party-choice"
            :class="{truth:stage==='REVEAL'&&choice.truth,own:stage==='VOTE'&&privateData?.ownChoice===choice.id}" :disabled="participating&&stage==='VOTE'&&(!ready||!secretReady||privateData?.ownChoice===choice.id)" @click="stage==='VOTE'&&vote(choice)">
            <span class="letter">{{index+1}}</span><div class="party-choice-text"><strong>{{choice.text}}</strong><small v-if="stage==='REVEAL'&&choice.votes!=null">{{choice.author?choice.author+' · ':''}}Голосов: {{choice.votes}}</small><small v-else-if="stage==='VOTE'&&privateData?.ownChoice===choice.id">Ваш вариант</small></div>
            <Icon v-if="stage==='REVEAL'&&choice.truth" name="check" size="20"/>
          </component>
        </div>
        <p v-if="stage==='VOTE'&&participating&&submitted" class="question-feedback waiting">Голос принят. Ожидаем результатов.</p>
        <p v-if="stage==='REVEAL'&&participating&&me.partyResult" class="question-feedback">{{me.partyResult.message}} · {{me.partyResult.points>0?'+':''}}{{me.partyResult.points}} очков</p>
      </template>
    </template>
  </section>
</template>
