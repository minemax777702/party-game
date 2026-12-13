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
      <small v-if="!administrator" class="room-scan-hint">Код уже включён в QR</small>
    </div>
    <div v-if="!administrator" class="qr"><img :src="'/qr?room='+state.roomId" alt="QR-код подключения" width="280" height="280"></div>
    <span v-else class="room-tv-icon"><Icon name="screen" size="28"/></span>
  </section>
</template>
