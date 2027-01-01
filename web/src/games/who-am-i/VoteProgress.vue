<script setup>
import Avatar from '../../components/Avatar.vue'
import Icon from '../../components/Icon.vue'
defineProps({players:{type:Array,default:()=>[]},completed:{type:Array,default:()=>[]}})
</script>
<template>
  <div class="who-progress" aria-label="Ответы участников">
    <div v-for="player in players" :key="player.id" class="who-progress-person" :class="{done:completed.includes(player.id),offline:!player.connected}" :title="player.name+(completed.includes(player.id)?' — готов':!player.connected?' — нет связи':' — ожидаем')">
      <Avatar :value="player.avatar"/>
      <span v-if="completed.includes(player.id)" class="who-progress-check"><Icon name="check" size="13"/></span>
    </div>
  </div>
</template>
<style scoped>
.who-progress{display:flex;flex-wrap:wrap;justify-content:center;align-items:center;gap:8px;min-height:44px}
.who-progress-person{position:relative;opacity:.5}
.who-progress-person.done{opacity:1}
.who-progress-person.offline:not(.done){opacity:.3}
.who-progress-person :deep(.avatar){width:40px;height:40px;border-radius:14px}
.who-progress-person.done :deep(.avatar){border-color:#86e6b1}
.who-progress-check{position:absolute;right:-4px;bottom:-3px;width:19px;height:19px;display:grid;place-items:center;border-radius:50%;background:#86e6b1;color:#173b2a;border:2px solid #22233c}
</style>
