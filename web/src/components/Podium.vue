<script setup>
import { computed } from 'vue'
import { rank } from '../state.js'
import Avatar from './Avatar.vue'
import Icon from './Icon.vue'
const props=defineProps({players:{type:Array,default:()=>[]},unit:{type:String,default:'очков'}})
const ranked=computed(()=>rank(props.players.filter(p=>p.participating)))
const winners=computed(()=>{
  const top=ranked.value.slice(0,3)
  return [top[1],top[0],top[2]]
})
</script>
<template>
  <section class="panel podium-panel">
    <div class="podium-heading"><Icon name="trophy" size="26"/><div><span class="eyebrow">Финал игры</span><h1>Победители</h1></div></div>
    <div class="podium-grid">
      <div v-for="(player,index) in winners" :key="player?.id || 'empty-'+index" class="podium-slot">
        <template v-if="player">
          <Avatar :value="player.avatar" :name="player.name"/><strong class="podium-name">{{player.name}}</strong><span class="podium-score">{{player.score}} <small>{{unit}}</small></span>
          <div class="podium-step" :class="'rank-'+Math.min(3,player.rank)"><Icon v-if="player.rank===1" name="crown" size="25"/><span>{{player.rank}}</span></div>
        </template>
      </div>
    </div>
  </section>
</template>
