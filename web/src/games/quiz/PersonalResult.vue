<script setup>
import Icon from '../../components/Icon.vue'
defineProps({player:Object,place:Number})
</script>
<template>
  <section class="panel personal-result">
    <div class="result-symbol" :class="{negative:!player.result?.correct}"><Icon :name="player.result?.correct?'check':'close'" size="25"/></div>
    <div class="result-text"><h2>{{player.result?.correct?'Правильный ответ':player.result?'Неверный ответ':'Время вышло'}}</h2><small>{{place}} место · {{player.score}} очков</small></div>
    <strong class="result-points">+{{player.result?.points||0}}</strong>
  </section>
</template>
