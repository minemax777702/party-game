<script setup>
import { computed } from 'vue'
import Icon from './Icon.vue'
const props=defineProps({state:Object, self:String, details:Boolean})
const accounts=computed(()=>props.state.players.filter(p=>p.participating).map(player=>({player,account:props.state.party.accounts?.[player.id]})).filter(item=>item.account))
</script>
<template>
  <div class="auction-accounts">
    <article v-for="{player,account} in accounts" :key="player.id" class="auction-account" :class="{ 'auction-self':player.id===self }">
      <div class="panel-heading"><strong class="account-name">{{player.name}}</strong><span v-if="player.id===self" class="tag">Вы</span></div>
      <div class="auction-total"><small>Доступный баланс</small><strong>{{account.balance}}</strong></div>
      <div class="auction-values"><div><small>Прибыль</small><strong>{{account.balance-500>0?'+':''}}{{account.balance-500}}</strong></div><div><small>Выиграно</small><strong>{{account.assets}}</strong></div></div>
      <div v-if="details" class="auction-purchases">
        <h3>Выигранные лоты · {{account.purchases.length}}</h3>
        <p v-if="!account.purchases.length" class="muted text-sm">Нет купленных лотов</p>
        <div v-for="purchase in account.purchases" :key="purchase.round" class="auction-purchase">
          <div><strong>{{purchase.title}}</strong><small>Ставка {{purchase.price}} · начислено {{purchase.value}}</small></div>
          <span :class="purchase.value>=purchase.price?'accent-text':'auction-loss'">{{purchase.value-purchase.price>0?'+':''}}{{purchase.value-purchase.price}}</span>
        </div>
      </div>
      <p v-else class="muted text-sm">Куплено: {{account.purchases.length}}</p>
    </article>
  </div>
</template>
