<script setup>
import { computed } from 'vue'
import { rank } from '../../state.js'
import Avatar from '../../components/Avatar.vue'
import Icon from '../../components/Icon.vue'
import { roundPlace,turnLabel,pluralRu } from './presentation.js'
const props=defineProps({state:Object,players:Array,me:Object,interactive:Boolean})
const party=computed(()=>props.state.party||{})
const final=computed(()=>props.state.phase==='RESULTS')
const ranked=computed(()=>rank(props.players))
const rows=computed(()=>final.value?ranked.value:[...props.players].sort((a,b)=>(roundPlace(party.value,a.id)||99)-(roundPlace(party.value,b.id)||99)))
const leaders=computed(()=>final.value?ranked.value.filter(p=>p.rank===1&&(p.score??0)>0):rows.value.filter(p=>roundPlace(party.value,p.id)===1))
const winner=computed(()=>leaders.value[0])
function resultScore(player){return final.value?player.score??0:party.value.roundScores?.[player.id]??player.score??0}
</script>
<template>
  <section class="who-results" :class="{'is-tv':!interactive}">
    <div class="who-result-hero">
      <span class="who-result-medal"><Icon name="trophy" size="44"/></span>
      <span class="who-result-eyebrow">{{final?'Финал игры':'Раунд завершён'}}</span>
      <h2>{{leaders.length>1?'Победители!':winner?'Победа!':'Отличная игра!'}}</h2>
      <p v-if="leaders.length" class="who-winner">{{leaders.map(p=>p.name).join(' · ')}}</p>
      <p v-if="interactive&&me&&party.characters?.[me.id]" class="who-your-card">Твой персонаж — <strong>{{party.characters[me.id]}}</strong></p>
      <p v-else class="who-result-caption">{{final?'Все секреты раскрыты':'Пора раскрыть карточки'}}</p>
    </div>
    <div class="who-result-list">
      <h3>{{final?'Итоги игры':'Персонажи игроков'}}</h3>
      <article v-for="player in rows" :key="player.id" class="who-result-row">
        <span class="who-result-rank" :class="{first:(final?player.rank:roundPlace(party,player.id))===1}">{{(final?player.rank:roundPlace(party,player.id))||'—'}}</span>
        <Avatar :value="player.avatar"/>
        <div class="who-result-identity"><strong>{{player.name}}</strong><span>{{party.characters?.[player.id]}}<template v-if="party.turnCounts&&roundPlace(party,player.id)!==null"> · {{turnLabel(party.turnCounts[player.id]??1)}}</template></span></div>
        <div class="who-result-score"><strong>{{resultScore(player)}}</strong><small>{{pluralRu(resultScore(player),'очко','очка','очков')}}</small></div>
      </article>
    </div>
  </section>
</template>
<style scoped>
.who-results{display:grid;gap:16px;min-width:0}
.who-result-hero{display:flex;flex-direction:column;align-items:center;justify-content:center;text-align:center;gap:10px;padding:24px 12px;background:radial-gradient(ellipse at 50% 0%,#4a3c53,#25263e 65%);border:1px solid #514865;border-radius:22px;min-width:0}
.who-result-medal{display:grid;place-items:center;width:78px;height:78px;border:1px solid #876b46;border-radius:26px;background:#54422e;color:#ffdc91}
.who-result-eyebrow{font-size:13px;color:#d9c8ac;font-weight:700}
.who-result-hero h2{font-size:34px;letter-spacing:-.045em}
.who-winner{font-size:23px;font-weight:750;color:#ffe1a3;overflow-wrap:anywhere;max-width:100%}
.who-your-card,.who-result-caption{font-size:14px;color:#d4d0e7;overflow-wrap:anywhere;max-width:100%}
.who-your-card strong{color:#fff}
.who-result-list{display:flex;flex-direction:column;gap:7px;min-width:0}
.who-result-list h3{margin:0 0 4px;color:#d1cee5}
.who-result-row{display:flex;align-items:center;gap:8px;background:#292d44;border:1px solid #3b405a;border-radius:12px;padding:8px;min-width:0}
.who-result-rank{min-width:20px;text-align:center;color:#c6c3db;font-weight:800}
.who-result-rank.first{color:#ffdc91}
.who-result-identity{flex:1;min-width:0}
.who-result-identity strong,.who-result-identity span{display:block;overflow-wrap:anywhere;line-height:1.2}
.who-result-identity span{font-size:13px;color:#bcb9d3;margin-top:3px}
.who-result-score{display:flex;flex-direction:column;align-items:flex-end;flex:none;color:#e2d9ff}
.who-result-score small{font-size:11px;color:#bcb9d3}
.is-tv{grid-template-columns:minmax(0,.82fr) minmax(0,1.18fr);gap:18px;flex:1;min-height:0}
.is-tv .who-result-hero h2{font-size:54px}
.is-tv .who-result-medal{width:122px;height:122px;border-radius:35px}
.is-tv .who-result-medal :deep(svg){width:66px;height:66px}
.is-tv .who-winner{font-size:30px;display:-webkit-box;-webkit-line-clamp:4;-webkit-box-orient:vertical;overflow:hidden}
.is-tv .who-result-caption{font-size:20px}
.is-tv .who-result-list{display:grid;grid-template-rows:auto;grid-auto-rows:52px;align-content:start;gap:6px;min-height:0}
.is-tv .who-result-list h3{font-size:22px}
.is-tv .who-result-row{padding:5px 12px;min-height:0}
.is-tv .who-result-identity strong,.is-tv .who-result-identity span{white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.is-tv .who-result-identity strong{font-size:18px}
.is-tv .who-result-identity span{font-size:15px}
.is-tv .who-result-score strong{font-size:22px}
</style>
