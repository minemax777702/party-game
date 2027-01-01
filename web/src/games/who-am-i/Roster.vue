<script setup>
import Avatar from '../../components/Avatar.vue'
import Icon from '../../components/Icon.vue'
import { playerStatus,roundPlace,voteStatus } from './presentation.js'
defineProps({players:Array,party:Object})
</script>
<template>
  <aside class="who-roster">
    <h2>Игроки</h2>
    <div class="who-roster-list">
      <article v-for="player in players" :key="player.id" class="who-roster-item" :class="'is-'+playerStatus(party,player).kind">
        <Avatar :value="player.avatar"/>
        <div class="who-roster-info"><strong :title="player.name">{{player.name}}</strong><span>{{voteStatus(party,player)||playerStatus(party,player).label}}</span></div>
        <span v-if="roundPlace(party,player.id)!==null" class="who-place" :class="{'first':roundPlace(party,player.id)===1}" :aria-label="playerStatus(party,player).label" :title="playerStatus(party,player).label"><Icon v-if="roundPlace(party,player.id)===1" name="trophy" size="20"/><template v-else>{{roundPlace(party,player.id)}}</template></span>
        <Icon v-else-if="playerStatus(party,player).kind==='ready'" name="check" size="22"/>
        <span v-else-if="playerStatus(party,player).kind==='active'" class="who-active-dot"></span>
      </article>
    </div>
  </aside>
</template>
<style scoped>
.who-roster{display:flex;flex-direction:column;min-width:0;min-height:0;padding:18px;border:1px solid #3b3b56;border-radius:22px;background:#1d2032}
.who-roster h2{font-size:25px;color:#efeffb;margin:0 0 12px;flex:none}
.who-roster-list{display:grid;grid-auto-rows:52px;align-content:start;gap:6px;min-height:0}
.who-roster-item{display:flex;align-items:center;gap:11px;min-width:0;min-height:0;border:1px solid transparent;border-radius:12px;padding:5px 10px;background:#282c42;color:#b9bbd2}
.who-roster-item :deep(.avatar){width:38px;height:38px;border-radius:12px}
.who-roster-item.is-active{background:#39335a;border-color:#a99af7;color:#e3ddff}
.who-roster-item.is-ready,.who-roster-item.is-solved{color:#91e8b5}
.who-roster-item.is-offline{border-style:dashed;border-color:#51516b;color:#b5b4c8}
.who-roster-info{flex:1;min-width:0}
.who-roster-info strong,.who-roster-info span{display:block;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.who-roster-info strong{font-size:20px;color:#f5f4ff;line-height:1.15}
.who-roster-info span{font-size:14px;margin-top:3px;line-height:1.1}
.who-place{width:30px;height:30px;flex:none;display:grid;place-items:center;border-radius:10px;background:#34453e;color:#a6eac0;font-weight:800}
.who-place.first{background:#4b3b2b;color:#ffd98b}
.who-active-dot{width:10px;height:10px;border-radius:50%;background:#c2b5ff;box-shadow:0 0 0 4px #a99af733}
</style>
