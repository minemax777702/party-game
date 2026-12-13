<script setup>
defineProps({ state: Object, administrator: Boolean })
</script>
<template>
  <section class="panel room-info">
    <div><span class="eyebrow">Код комнаты</span><div class="room-code">{{ state.code }}</div></div>
    <div class="qr"><img :src="'/qr'" alt="QR-код для подключения к игре" width="160" height="160"></div>
    <div class="room-address"><span class="muted">{{ administrator ? 'Адрес телевизора' : 'Подключение с телефона' }}</span><strong>{{ administrator ? state.joinUrl.replace(/\/play$/, '/tv') : state.joinUrl }}</strong><small v-if="administrator">Откройте адрес в браузере телевизора</small></div>
  </section>
</template>
