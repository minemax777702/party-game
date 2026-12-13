<script setup>
import Icon from './Icon.vue'
defineProps({ state: Object, administrator: Boolean })
</script>
<template>
  <section class="room-info">
    <div class="room-details">
      <span class="eyebrow">Код комнаты</span>
      <strong class="room-code">{{ state.code }}</strong>
      <div class="room-address"><span class="eyebrow">{{ administrator ? 'Экран телевизора' : 'Подключение с телефона' }}</span><strong>{{ administrator ? state.joinUrl.replace(/\/play$/, '/tv') : state.joinUrl }}</strong></div>
    </div>
    <div v-if="!administrator" class="qr"><img :src="'/qr'" alt="QR-код подключения" width="188" height="188"></div>
    <span v-else class="room-tv-icon"><Icon name="screen" size="28"/></span>
  </section>
</template>
